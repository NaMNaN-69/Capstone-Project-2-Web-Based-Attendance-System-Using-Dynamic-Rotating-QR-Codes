package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.AuthService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REFACTOR NOTE
 *
 * Before: this controller talked to Firestore and Firebase directly and
 * decided who may log in.
 * After: it only receives the request, calls AuthService, and turns the
 * result (or the ApiException) into an HTTP response. The rules, status
 * codes and messages are unchanged.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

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

    private ResponseEntity<Map<String, String>> error(
            HttpStatus status,
            String message) {

        return ResponseEntity.status(status)
                .body(Map.of("message", message));
    }
}