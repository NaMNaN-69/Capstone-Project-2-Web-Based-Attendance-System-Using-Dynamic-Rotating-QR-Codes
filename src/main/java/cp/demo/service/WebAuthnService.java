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

        // Checks whether the user already has a registered passkey.
        private boolean hasCredential(String studentId) {
                return !credentials
                                .getCredentialIdsForUsername(studentId)
                                .isEmpty();
        }

        // Returns the passkey registration and reset-request status of the logged-in user.
        public Map<String, Object> getStatus(String authorization)
                        throws Exception {

                User user = authService.requireUser(authorization);

                return Map.of(
                                "registered", hasCredential(user.getId()),
                                "resetRequested", credentials.isResetRequested(user.getId()),
                                "role", user.getUserRole());
        }

        // Allows a student to request removal of their existing passkey by a lecturer.
        public Map<String, Object> requestPasskeyReset(String authorization)
                        throws Exception {

                User student = authService.requireDashboardStudent(authorization);

                // A reset request is unnecessary when the student has no registered passkey.
                if (!hasCredential(student.getId())) {
                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "You do not have a registered passkey to reset.");
                }

                // Avoid creating another request while the existing request is waiting for approval.
                if (credentials.isResetRequested(student.getId())) {
                        return Map.of("message",
                                        "Your request is already waiting for your lecturer to approve it.");
                }

                credentials.requestReset(student.getId());

                return Map.of("message",
                                "Reset requested. Your lecturer must approve it before you can register a new passkey.");
        }

        // Collects the student IDs enrolled in sections assigned to the specified lecturer.
        private Set<String> studentsOf(User lecturer) throws Exception {

                Set<String> studentIds = new LinkedHashSet<>();

                for (var section : sectionRepository.findByLecturerId(lecturer.getId())) {
                        // Combine students from all of the lecturer's sections into one set.
                        studentIds.addAll(
                                        enrollmentRepository.findStudentIdsBySectionId(
                                                        section.getSectionId()));
                }

                return studentIds;
        }

        // Retrieves pending passkey reset requests from students in the lecturer's own sections.
        public List<Map<String, Object>> getResetRequests(String authorization)
                        throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                Set<String> myStudents = studentsOf(lecturer);

                List<Map<String, Object>> requests = new ArrayList<>();

                for (Map.Entry<String, Date> request
                                : credentials.findResetRequests().entrySet()) {

                        // Do not show requests from students outside this lecturer's sections.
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

                // Show older reset requests first; requests without a date appear last.
                requests.sort(Comparator.comparing(
                                (Map<String, Object> item) -> (Date) item.get("requestedAt"),
                                Comparator.nullsLast(Comparator.<Date>naturalOrder())));

                return requests;
        }

        // Approves a student's reset request and removes the student's registered passkey.
        public Map<String, Object> approvePasskeyReset(
                        String authorization,
                        String studentId) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                if (studentId == null || studentId.isBlank()) {
                        throw new ApiException(
                                        HttpStatus.BAD_REQUEST, "Student ID is required.");
                }

                // A lecturer can only approve reset requests from students in their own sections.
                if (!studentsOf(lecturer).contains(studentId)) {
                        throw new ApiException(
                                        HttpStatus.FORBIDDEN,
                                        "You can only reset passkeys for students in your own classes.");
                }

                // Require an existing request before allowing the passkey to be removed.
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

        // Starts passkey registration and returns the options required by the browser.
        public String startRegistration(
                        String authorization,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                // Only one passkey is allowed per account. A lecturer-approved reset is required before registering another.
                if (hasCredential(user.getId())) {
                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This account already has a registered passkey. Contact your lecturer if you need a reset.");
                }

                // Retrieve or create the unique WebAuthn user handle associated with this account.
                String userHandle = users.getOrCreateUserHandle(user.getId());

                UserIdentity identity = UserIdentity.builder()
                                .name(user.getId())
                                .displayName(
                                                user.getFullName() == null
                                                                ? user.getId()
                                                                : user.getFullName())
                                .id(ByteArray.fromBase64Url(userHandle))
                                .build();

                // Require user verification and prefer a platform authenticator on the device.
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

                // Store the registration options and user ID in the browser session for the completion step.
                session.setAttribute(
                                "webauthn.registration.options",
                                options.toJson());

                session.setAttribute(
                                "webauthn.registration.user",
                                user.getId());

                return options.toCredentialsCreateJson();
        }

        // Verifies the browser's registration response and saves the new passkey credential.
        public void finishRegistration(
                        String authorization,
                        String credentialJson,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                String expectedUser = (String) session.getAttribute(
                                "webauthn.registration.user");

                String optionsJson = (String) session.getAttribute(
                                "webauthn.registration.options");

                // Ensure the registration request exists and belongs to the currently authenticated user.
                if (optionsJson == null ||
                                !user.getId().equals(expectedUser)) {

                        throw new ApiException(
                                        HttpStatus.BAD_REQUEST,
                                        "Registration expired. Please try again.");
                }

                // Check again during completion to prevent this endpoint from replacing an existing passkey.
                if (hasCredential(user.getId())) {
                        session.removeAttribute("webauthn.registration.options");
                        session.removeAttribute("webauthn.registration.user");

                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This account already has a registered passkey.");
                }

                // Rebuild the original registration request and parse the browser's credential response.
                PublicKeyCredentialCreationOptions options = PublicKeyCredentialCreationOptions.fromJson(optionsJson);

                PublicKeyCredential<AuthenticatorAttestationResponse, ClientRegistrationExtensionOutputs> response = PublicKeyCredential
                                .parseRegistrationResponseJson(
                                                credentialJson);

                // Verify the registration response using the original request options.
                RegistrationResult result = relyingParty.finishRegistration(
                                FinishRegistrationOptions.builder()
                                                .request(options)
                                                .response(response)
                                                .build());

                // Prevent the same passkey credential from being registered to another account.
                if (!credentials.lookupAll(
                                result.getKeyId().getId()).isEmpty()) {

                        throw new ApiException(
                                        HttpStatus.CONFLICT,
                                        "This passkey is already registered to another account.");
                }

                String userHandle = users.getOrCreateUserHandle(user.getId());

                // Store the verified credential against the authenticated user's account.
                credentials.saveCredential(
                                user.getId(),
                                ByteArray.fromBase64Url(userHandle),
                                result);

                // Remove the temporary registration data after successful registration.
                session.removeAttribute("webauthn.registration.options");
                session.removeAttribute("webauthn.registration.user");
        }

        // Starts passkey verification for a specific pending check-in.
        public String startVerification(
                        String authorization,
                        String pendingId,
                        HttpSession session) throws Exception {

                User user = authService.requireUser(authorization);

                if (pendingId == null || pendingId.isBlank()) {
                        throw new IllegalArgumentException(
                                        "Pending check-in ID is required.");
                }

                // Confirm ownership and expiry before asking the browser to verify the passkey.
                pendingService.requireOwnedPending(pendingId, user.getId());

                if (!hasCredential(user.getId())) {
                        throw new IllegalArgumentException(
                                        "Register a passkey before checking in.");
                }

                // Generate an assertion request for the authenticated user's registered credential.
                AssertionRequest request = relyingParty.startAssertion(
                                StartAssertionOptions.builder()
                                                .username(user.getId())
                                                .userVerification(
                                                                UserVerificationRequirement.REQUIRED)
                                                .build());

                // Store the request together with the user and pending ID to bind verification to this check-in.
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

        // Verifies the passkey assertion and records attendance after successful verification.
        public void finishVerification(
                        String authorization,
                        String credentialJson,
                        HttpSession session) throws Exception {

                // Synchronize this operation so simultaneous requests cannot reuse the same assertion request.
                synchronized (session) {

                        User user = authService.requireUser(authorization);

                        String expectedUser = (String) session.getAttribute(
                                        "webauthn.assertion.user");

                        String pendingId = (String) session.getAttribute(
                                        "webauthn.assertion.pendingId");

                        String requestJson = (String) session.getAttribute(
                                        "webauthn.assertion.request");

                        // Ensure the stored assertion request belongs to the authenticated user and pending check-in.
                        if (requestJson == null ||
                                        pendingId == null ||
                                        !user.getId().equals(expectedUser)) {

                                throw new IllegalArgumentException(
                                                "Verification expired. Please start again.");
                        }

                        // Check that the pending check-in still belongs to this student and has not expired.
                        pendingService.requireOwnedPending(pendingId, user.getId());

                        AssertionRequest request = AssertionRequest.fromJson(requestJson);

                        PublicKeyCredential<AuthenticatorAssertionResponse, ClientAssertionExtensionOutputs> response = PublicKeyCredential
                                        .parseAssertionResponseJson(
                                                        credentialJson);

                        AssertionResult result;

                        try {
                                // Verify the submitted passkey response against the stored assertion request.
                                result = relyingParty.finishAssertion(
                                                FinishAssertionOptions.builder()
                                                                .request(request)
                                                                .response(response)
                                                                .build());

                        } catch (AssertionFailedException | IllegalArgumentException e) {

                                // Count an unsuccessful signature verification; the pending record is removed after three failures.
                                pendingService.recordFailedAttempt(pendingId);

                                throw new ApiException(
                                                HttpStatus.UNAUTHORIZED,
                                                "Passkey verification failed.");
                        }

                        // Reject unsuccessful assertions and credentials associated with a different user.
                        if (!result.isSuccess() ||
                                        !user.getId().equals(result.getUsername())) {

                                pendingService.recordFailedAttempt(pendingId);

                                throw new ApiException(
                                                HttpStatus.UNAUTHORIZED,
                                                "Passkey verification failed.");
                        }

                        // Complete only the pending check-in linked to this assertion and authenticated student.
                        pendingService.completePendingCheckin(
                                        pendingId, user.getId());

                        // Update the stored authenticator counter after attendance has been recorded.
                        try {
                                credentials.updateSignatureCount(
                                                user.getId(),
                                                result.getSignatureCount());
                        } catch (Exception counterError) {
                                System.err.println(
                                                "Could not update passkey signature count: "
                                                                + counterError.getMessage());
                        }

                        // Remove the stored assertion data so the same request cannot be reused.
                        session.removeAttribute("webauthn.assertion.request");
                        session.removeAttribute("webauthn.assertion.user");
                        session.removeAttribute("webauthn.assertion.pendingId");
                }
        }
}