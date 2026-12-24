package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.AuthService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Handles student login lookup and authentication session verification.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    // Retrieves the student's email using their Sunway ID.
    @PostMapping("/lookup")
    public ResponseEntity<Map<String, String>> lookupUser(
            @RequestBody Map<String, String> request) {

        try {
            String email = authService.lookupEmailBySunwayId(
                    request.get("sunwayId"));

            return ResponseEntity.ok(Map.of("email", email));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (Exception e) {
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to process login.");
        }
    }

    // Verifies the Firebase authentication token supplied by the user.
    @PostMapping("/session")
    public ResponseEntity<Map<String, String>> verifySession(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    authService.verifySession(authorization));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (Exception e) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Unable to verify login.");
        }
    }

    // Creates a consistent JSON response for authentication errors.
    private ResponseEntity<Map<String, String>> error(
            HttpStatus status,
            String message) {

        return ResponseEntity.status(status)
                .body(Map.of("message", message));
    }
}