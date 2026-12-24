package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.WebAuthnService;

import jakarta.servlet.http.HttpSession;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Handles passkey registration, verification and reset requests.
 */
@RestController
@RequestMapping("/api/webauthn")
public class WebAuthnController {

    private final WebAuthnService webAuthnService;

    public WebAuthnController(WebAuthnService webAuthnService) {
        this.webAuthnService = webAuthnService;
    }

    // Retrieves the passkey registration status of the logged-in user.
    @GetMapping("/status")
    public ResponseEntity<?> status(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    webAuthnService.getStatus(authorization));

        } catch (Exception e) {
            return ResponseEntity.status(401)
                    .body(Map.of(
                            "message",
                            "Unable to check passkey status."
                    ));
        }
    }

    // Student requests lecturer approval to reset their passkey.
    @PostMapping("/reset-request")
    public ResponseEntity<?> requestPasskeyReset(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    webAuthnService.requestPasskeyReset(authorization));

        } catch (ApiException e) {
            return error(e);

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "message",
                            "Unable to send the reset request."
                    ));
        }
    }

    // Lecturer retrieves outstanding passkey reset requests from their students.
    @GetMapping("/reset-requests")
    public ResponseEntity<?> getResetRequests(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    webAuthnService.getResetRequests(authorization));

        } catch (SecurityException e) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "message",
                            "Unable to load reset requests."
                    ));
        }
    }

    // Lecturer approves a reset request and removes the student's existing passkey.
    @PostMapping("/reset-requests/{studentId}/approve")
    public ResponseEntity<?> approvePasskeyReset(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            @PathVariable String studentId) {

        try {
            return ResponseEntity.ok(
                    webAuthnService.approvePasskeyReset(
                            authorization, studentId));

        } catch (ApiException e) {
            return error(e);

        } catch (SecurityException e) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "message",
                            "Unable to reset the passkey."
                    ));
        }
    }

    // Generates the challenge and options required for passkey registration.
    @PostMapping(
            value = "/register/options",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> registrationOptions(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            HttpSession session) {

        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(webAuthnService.startRegistration(
                            authorization, session));

        } catch (ApiException e) {
            return error(e);

        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            "Unable to start passkey registration."
                    ));
        }
    }

    // Completes registration using the credential returned by the browser.
    @PostMapping("/register/finish")
    public ResponseEntity<?> finishRegistration(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            @RequestBody String credentialJson,
            HttpSession session) {

        try {
            webAuthnService.finishRegistration(
                    authorization, credentialJson, session);

            return ResponseEntity.ok(Map.of(
                    "message",
                    "Passkey registered successfully."
            ));

        } catch (ApiException e) {
            return error(e);

        } catch (IllegalStateException e) {
            return ResponseEntity.status(409)
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            "Passkey registration failed. Please try again."
                    ));
        }
    }

    // Generates the challenge and options for verifying a specific pending check-in.
    @PostMapping(
            value = "/verify/options",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> verificationOptions(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            @RequestBody Map<String, String> body,
            HttpSession session) {

        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(webAuthnService.startVerification(
                            authorization,
                            body.get("pendingId"),
                            session));

        } catch (SecurityException e) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            e.getMessage() == null
                                    ? "Unable to start passkey verification."
                                    : e.getMessage()
                    ));
        }
    }

    // Completes passkey verification and records attendance after successful verification.
    @PostMapping("/verify/finish")
    public ResponseEntity<?> finishVerification(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            @RequestBody String credentialJson,
            HttpSession session) {

        try {
            webAuthnService.finishVerification(
                    authorization, credentialJson, session);

            return ResponseEntity.ok(Map.of(
                    "verified", true,
                    "attendance", "Present",
                    "message",
                    "Passkey verified. Attendance recorded successfully."
            ));

        } catch (ApiException e) {
            return error(e);

        } catch (SecurityException e) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            e.getMessage() == null
                                    ? "Passkey verification failed."
                                    : e.getMessage()
                    ));
        }
    }

    // Converts an ApiException into its corresponding JSON error response.
    private ResponseEntity<?> error(ApiException e) {
        return ResponseEntity.status(e.getStatus())
                .body(Map.of("message", e.getMessage()));
    }
}