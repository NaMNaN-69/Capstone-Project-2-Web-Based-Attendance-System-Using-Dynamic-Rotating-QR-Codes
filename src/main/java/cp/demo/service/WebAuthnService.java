package cp.demo.service;

import cp.demo.exception.ApiException;
import cp.demo.model.User;
import cp.demo.repository.EnrollmentRepository;
import cp.demo.repository.FirebaseCredentialRepository;
import cp.demo.repository.SectionRepository;
import cp.demo.repository.UserRepository;

import com.yubico.webauthn.*;
import com.yubico.webauthn.data.*;
import com.yubico.webauthn.exception.AssertionFailedException;

import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;


@Service
public class WebAuthnService {

        private final RelyingParty relyingParty;
        private final UserRepository users;
        private final FirebaseCredentialRepository credentials;
        private final PendingCheckinService pendingService;
        private final AuthService authService;
        private final SectionRepository sectionRepository;
        private final EnrollmentRepository enrollmentRepository;

        public WebAuthnService(
                        RelyingParty relyingParty,
                        UserRepository users,
                        FirebaseCredentialRepository credentials,
                        PendingCheckinService pendingService,
                        AuthService authService,
                        SectionRepository sectionRepository,
                        EnrollmentRepository enrollmentRepository) {

                this.relyingParty = relyingParty;
                this.users = users;
                this.credentials = credentials;
                this.pendingService = pendingService;
                this.authService = authService;
                this.sectionRepository = sectionRepository;
                this.enrollmentRepository = enrollmentRepository;
        }

        private boolean hasCredential(String studentId) {
                return !credentials
                                .getCredentialIdsForUsername(studentId)
                                .isEmpty();
        }

        // --------------------------------------------------
        // PASSKEY STATUS
        // --------------------------------------------------

        public Map<String, Object> getStatus(String authorization)
                        throws Exception {

                User user = authService.requireUser(authorization);

                return Map.of(
                                "registered", hasCredential(user.getId()),
                                "resetRequested", credentials.isResetRequested(user.getId()),
                                "role", user.getUserRole());
        }

        // --------------------------------------------------
        // PASSKEY RESET (student asks, lecturer approves)
        // --------------------------------------------------

        // Student asks the lecturer to remove their passkey.
        public Map<String, Object> requestPasskeyReset(String authorization)
                        throws Exception {

                User student = authService.requireDashboardStudent(authorization);

                if (!hasCredential(student.getId())) {
                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "You do not have a registered passkey to reset.");
                }

                if (credentials.isResetRequested(student.getId())) {
                        return Map.of("message",
                                        "Your request is already waiting for your lecturer to approve it.");
                }

                credentials.requestReset(student.getId());

                return Map.of("message",
                                "Reset requested. Your lecturer must approve it before you can register a new passkey.");
        }

        // The students who teach in this lecturer's sections.
        private Set<String> studentsOf(User lecturer) throws Exception {

                Set<String> studentIds = new LinkedHashSet<>();

                for (var section : sectionRepository.findByLecturerId(lecturer.getId())) {
                        studentIds.addAll(
                                        enrollmentRepository.findStudentIdsBySectionId(
                                                        section.getSectionId()));
                }

                return studentIds;
        }

        // Lecturer: open reset requests from students in their own sections,
        // oldest first.
        public List<Map<String, Object>> getResetRequests(String authorization)
                        throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                Set<String> myStudents = studentsOf(lecturer);

                List<Map<String, Object>> requests = new ArrayList<>();

                for (Map.Entry<String, Date> request
                                : credentials.findResetRequests().entrySet()) {

                        if (!myStudents.contains(request.getKey())) {
                                continue;
                        }

                        User student = users.findById(request.getKey()).orElse(null);

                        Map<String, Object> item = new LinkedHashMap<>();

                        item.put("studentId", request.getKey());
                        item.put("studentName",
                                        student == null || student.getFullName() == null
                                                        ? request.getKey()
                                                        : student.getFullName());
                        item.put("requestedAt", request.getValue());

                        requests.add(item);
                }

                requests.sort(Comparator.comparing(
                                (Map<String, Object> item) -> (Date) item.get("requestedAt"),
                                Comparator.nullsLast(Comparator.<Date>naturalOrder())));

                return requests;
        }

        // Lecturer approves: the student's passkey is deleted and the student
        // can register a new one at the next login.
        public Map<String, Object> approvePasskeyReset(
                        String authorization,
                        String studentId) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                if (studentId == null || studentId.isBlank()) {
                        throw new ApiException(
                                        HttpStatus.BAD_REQUEST, "Student ID is required.");
                }

                if (!studentsOf(lecturer).contains(studentId)) {
                        throw new ApiException(
                                        HttpStatus.FORBIDDEN,
                                        "You can only reset passkeys for students in your own classes.");
                }

                if (!credentials.isResetRequested(studentId)) {
                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This student has not requested a passkey reset.");
                }

                credentials.resetCredential(studentId);

                System.out.println("Passkey reset approved by " + lecturer.getId()
                                + " for student " + studentId);

                return Map.of("message",
                                "Passkey removed. The student can register a new passkey the next time they log in.");
        }

        // --------------------------------------------------
        // PASSKEY REGISTRATION
        // --------------------------------------------------

        // Returns the JSON the browser needs to create a passkey.
        public String startRegistration(
                        String authorization,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                // One passkey per account. Only a lecturer reset removes it.
                if (hasCredential(user.getId())) {
                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This account already has a registered passkey. Contact your lecturer if you need a reset.");
                }

                String userHandle = users.getOrCreateUserHandle(user.getId());

                UserIdentity identity = UserIdentity.builder()
                                .name(user.getId())
                                .displayName(
                                                user.getFullName() == null
                                                                ? user.getId()
                                                                : user.getFullName())
                                .id(ByteArray.fromBase64Url(userHandle))
                                .build();

                PublicKeyCredentialCreationOptions options = relyingParty.startRegistration(
                                StartRegistrationOptions.builder()
                                                .user(identity)
                                                .authenticatorSelection(
                                                                AuthenticatorSelectionCriteria.builder()
                                                                                .authenticatorAttachment(
                                                                                                AuthenticatorAttachment.PLATFORM)
                                                                                .residentKey(
                                                                                                ResidentKeyRequirement.PREFERRED)
                                                                                .userVerification(
                                                                                                UserVerificationRequirement.REQUIRED)
                                                                                .build())
                                                .build());

                session.setAttribute(
                                "webauthn.registration.options",
                                options.toJson());

                session.setAttribute(
                                "webauthn.registration.user",
                                user.getId());

                return options.toCredentialsCreateJson();
        }

        // Checks the new passkey and saves it to the student's account.
        public void finishRegistration(
                        String authorization,
                        String credentialJson,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                String expectedUser = (String) session.getAttribute(
                                "webauthn.registration.user");

                String optionsJson = (String) session.getAttribute(
                                "webauthn.registration.options");

                if (optionsJson == null ||
                                !user.getId().equals(expectedUser)) {

                        throw new ApiException(
                                        HttpStatus.BAD_REQUEST,
                                        "Registration expired. Please try again.");
                }

                // Checked again here so the second endpoint cannot be used to
                // replace an existing passkey.
                if (hasCredential(user.getId())) {
                        session.removeAttribute("webauthn.registration.options");
                        session.removeAttribute("webauthn.registration.user");

                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This account already has a registered passkey.");
                }

                PublicKeyCredentialCreationOptions options = PublicKeyCredentialCreationOptions.fromJson(optionsJson);

                PublicKeyCredential<AuthenticatorAttestationResponse, ClientRegistrationExtensionOutputs> response = PublicKeyCredential
                                .parseRegistrationResponseJson(
                                                credentialJson);

                RegistrationResult result = relyingParty.finishRegistration(
                                FinishRegistrationOptions.builder()
                                                .request(options)
                                                .response(response)
                                                .build());

                // A passkey cannot be linked to two different accounts.
                if (!credentials.lookupAll(
                                result.getKeyId().getId()).isEmpty()) {

                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This passkey is already registered to another account.");
                }

                String userHandle = users.getOrCreateUserHandle(user.getId());

                credentials.saveCredential(
                                user.getId(),
                                ByteArray.fromBase64Url(userHandle),
                                result);

                session.removeAttribute("webauthn.registration.options");
                session.removeAttribute("webauthn.registration.user");
        }

        // --------------------------------------------------
        // PASSKEY VERIFICATION FOR A SPECIFIC PENDING CHECK-IN
        // --------------------------------------------------

        // Returns the JSON the browser needs to ask for the passkey.
        public String startVerification(
                        String authorization,
                        String pendingId,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                if (pendingId == null || pendingId.isBlank()) {
                        throw new IllegalArgumentException(
                                        "Pending check-in ID is required.");
                }

                // Verify ownership and expiry before starting WebAuthn.
                pendingService.requireOwnedPending(pendingId, user.getId());

                if (!hasCredential(user.getId())) {
                        throw new IllegalArgumentException(
                                        "Register a passkey before checking in.");
                }

                AssertionRequest request = relyingParty.startAssertion(
                                StartAssertionOptions.builder()
                                                .username(user.getId())
                                                .userVerification(
                                                                UserVerificationRequirement.REQUIRED)
                                                .build());

                // Bind the WebAuthn request to this student and pending ID.
                session.setAttribute(
                                "webauthn.assertion.request",
                                request.toJson());

                session.setAttribute(
                                "webauthn.assertion.user",
                                user.getId());

                session.setAttribute(
                                "webauthn.assertion.pendingId",
                                pendingId);

                return request.toCredentialsGetJson();
        }

        // Checks the passkey signature, then records the attendance.
                // Checks the passkey signature, then records the attendance.
        public void finishVerification(
                        String authorization,
                        String credentialJson,
                        HttpSession session) throws Exception {

                // Prevent two simultaneous finish requests from using
                // the same WebAuthn request in this browser session.
                synchronized (session) {

                        User user = authService.requireUser(authorization);

                        String expectedUser = (String) session.getAttribute(
                                        "webauthn.assertion.user");

                        String pendingId = (String) session.getAttribute(
                                        "webauthn.assertion.pendingId");

                        String requestJson = (String) session.getAttribute(
                                        "webauthn.assertion.request");

                        if (requestJson == null ||
                                        pendingId == null ||
                                        !user.getId().equals(expectedUser)) {

                                throw new IllegalArgumentException(
                                                "Verification expired. Please start again.");
                        }

                        // Check the pending record still belongs to this student
                        // and has not expired.
                        pendingService.requireOwnedPending(pendingId, user.getId());

                        AssertionRequest request = AssertionRequest.fromJson(requestJson);

                        PublicKeyCredential<AuthenticatorAssertionResponse, ClientAssertionExtensionOutputs> response = PublicKeyCredential
                                        .parseAssertionResponseJson(
                                                        credentialJson);

                        AssertionResult result;

                        try {
                                result = relyingParty.finishAssertion(
                                                FinishAssertionOptions.builder()
                                                                .request(request)
                                                                .response(response)
                                                                .build());

                        } catch (AssertionFailedException e) {

                                // Wrong passkey or bad signature: count the failure.
                                // After 3 failures the pending check-in is deleted.
                                pendingService.recordFailedAttempt(pendingId);

                                throw new ApiException(
                                                HttpStatus.UNAUTHORIZED,
                                                "Passkey verification failed.");
                        }

                        if (!result.isSuccess() ||
                                        !user.getId().equals(result.getUsername())) {

                                pendingService.recordFailedAttempt(pendingId);

                                throw new ApiException(
                                                HttpStatus.UNAUTHORIZED,
                                                "Passkey verification failed.");
                        }

                        // Complete only the pending check-in bound to this
                        // WebAuthn request and authenticated student.
                        pendingService.completePendingCheckin(
                                        pendingId, user.getId());

                        // Attendance has been recorded. Update the stored
                        // authenticator counter as well.
                        try {
                                credentials.updateSignatureCount(
                                                user.getId(),
                                                result.getSignatureCount());
                        } catch (Exception counterError) {
                                System.err.println(
                                                "Could not update passkey signature count: "
                                                                + counterError.getMessage());
                        }

                        // Make this WebAuthn request one-time use.
                        session.removeAttribute("webauthn.assertion.request");
                        session.removeAttribute("webauthn.assertion.user");
                        session.removeAttribute("webauthn.assertion.pendingId");
                }
        }
}