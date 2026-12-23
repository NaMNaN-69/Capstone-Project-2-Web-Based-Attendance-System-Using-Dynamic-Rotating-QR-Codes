package cp.demo.service;

import cp.demo.exception.ApiException;
import cp.demo.model.User;
import cp.demo.repository.UserRepository;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * REFACTOR NOTE (new class)
 *
 * Every controller used to contain its own copy of "read the Bearer token,
 * verify it with Firebase, find the user, check the role". That is business
 * logic, so it now lives here.
 *
 * There are several require...() methods on purpose. Each controller used to
 * throw different exceptions and messages, and the front end may show those
 * messages, so each method keeps the original wording and exception type
 * of the controller it came from. Behaviour is unchanged.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------
    // Small helpers shared by all methods below.
    // ------------------------------------------------------------------

    private static boolean isBearer(String authorization) {
        return authorization != null
                && authorization.startsWith("Bearer ");
    }

    // Verify the Firebase ID token and return the email stored inside it.
    private static String emailFromToken(String authorization)
            throws FirebaseAuthException {

        return FirebaseAuth.getInstance()
                .verifyIdToken(authorization.substring(7))
                .getEmail();
    }

    // ------------------------------------------------------------------
    // Moved from AuthController
    // ------------------------------------------------------------------

    // Used by the login page: turn a Sunway ID into the account email.
    public String lookupEmailBySunwayId(String sunwayId)
            throws Exception {

        if (sunwayId == null || sunwayId.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Enter your Sunway ID.");
        }

        User user = userRepository.findById(sunwayId.trim())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid Sunway ID or password."));

        String email = user.getEmail();

        if (email == null || email.isBlank()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid Sunway ID or password.");
        }

        return email;
    }

    // Used after login: confirm the token and return email, role and name.
    public Map<String, String> verifySession(String authorization)
            throws Exception {

        if (!isBearer(authorization)) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "Missing login token.");
        }

        String email = emailFromToken(authorization);

        if (email == null || email.isBlank()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "Account email is missing.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.FORBIDDEN,
                        "Account is not registered."));

        String role = user.getUserRole();
        String name = user.getFullName();

        if (!"student".equals(role) && !"lecturer".equals(role)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "Invalid account role.");
        }

        return Map.of(
                "email", email,
                "role", role,
                "name", name == null ? "" : name);
    }

    // ------------------------------------------------------------------
    // Moved from WebAuthnController (any logged-in user)
    // ------------------------------------------------------------------

    public User requireUser(String authorization) throws Exception {

        if (!isBearer(authorization)) {
            throw new IllegalArgumentException("Missing login token.");
        }

        String email = emailFromToken(authorization);

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Account email is missing.");
        }

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(
                        "User account was not found."));
    }

    // ------------------------------------------------------------------
    // Moved from AttendanceController (student who scans the QR code)
    // ------------------------------------------------------------------

    public User requireCheckInStudent(String authorization)
            throws Exception {

        if (!isBearer(authorization)) {
            throw new SecurityException(
                    "Please log in before checking in.");
        }

        String email = emailFromToken(authorization);

        if (email == null || email.isBlank()) {
            throw new SecurityException(
                    "Your account email could not be verified.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new SecurityException(
                        "Student account was not found."));

        if (user.getUserRole() == null
                || !user.getUserRole().equalsIgnoreCase("student")) {

            throw new SecurityException(
                    "Only student accounts can check in.");
        }

        return user;
    }

    // ------------------------------------------------------------------
    // Moved from StudentAttendanceController (student attendance page)
    // ------------------------------------------------------------------

    public User requireDashboardStudent(String authorization)
            throws Exception {

        if (!isBearer(authorization)) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "Missing authentication token.");
        }

        String email = emailFromToken(authorization);

        User student = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "User account not found."));

        if (!"student".equalsIgnoreCase(student.getUserRole())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "Student access only.");
        }

        return student;
    }

    // ------------------------------------------------------------------
    // Moved from SessionController (lecturer)
    // ------------------------------------------------------------------

    public User requireLecturer(String authorization) throws Exception {

        if (!isBearer(authorization)) {
            throw new SecurityException("Authentication is required.");
        }

        String email = emailFromToken(authorization);

        if (email == null || email.isBlank()) {
            throw new SecurityException("Invalid user account.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new SecurityException(
                        "User account not found."));

        if (user.getUserRole() == null
                || !user.getUserRole().equalsIgnoreCase("lecturer")) {

            throw new SecurityException("Lecturer access is required.");
        }

        return user;
    }
}