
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
 * Handles Firebase authentication and user role verification.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // Checks whether the Authorization header contains a Bearer token.
    private static boolean isBearer(String authorization) {
        return authorization != null
                && authorization.startsWith("Bearer ");
    }

    // Verifies the Firebase ID token and retrieves the account email.
    private static String emailFromToken(String authorization)
            throws FirebaseAuthException {

        return FirebaseAuth.getInstance()
                .verifyIdToken(authorization.substring(7))
                .getEmail();
    }

    // Retrieves the registered email associated with a Sunway ID.
    public String lookupEmailBySunwayId(String sunwayId)
            throws Exception {

        // Rejects an empty or missing Sunway ID.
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

        // Prevents login when the registered account has no email.
        if (email == null || email.isBlank()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid Sunway ID or password.");
        }

        return email;
    }

    // Verifies the login token and returns the user's account details.
    public Map<String, String> verifySession(String authorization)
            throws Exception {

        // Requires a valid Authorization header.
        if (!isBearer(authorization)) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "Missing login token.");
        }

        String email = emailFromToken(authorization);

        // Ensures the verified Firebase token contains an email.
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

        // Allows access only to registered student and lecturer roles.
        if (!"student".equals(role) && !"lecturer".equals(role)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "Invalid account role.");
        }

        return Map.of(
                "email", email,
                "role", role,
                "name", name == null ? "" : name);
    }

    // Retrieves the user associated with any authenticated account.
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

    // Verifies that the authenticated account belongs to a student checking in.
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

        // Prevents lecturer accounts from submitting student check-ins.
        if (user.getUserRole() == null
                || !user.getUserRole().equalsIgnoreCase("student")) {

            throw new SecurityException(
                    "Only student accounts can check in.");
        }

        return user;
    }

    // Verifies that the authenticated account has student access to attendance data.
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

        // Restricts the student attendance dashboard to student accounts.
        if (!"student".equalsIgnoreCase(student.getUserRole())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "Student access only.");
        }

        return student;
    }

    // Verifies that the authenticated account belongs to a lecturer.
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

        // Prevents student accounts from accessing lecturer functions.
        if (user.getUserRole() == null
                || !user.getUserRole().equalsIgnoreCase("lecturer")) {

            throw new SecurityException("Lecturer access is required.");
        }

        return user;
    }
}
