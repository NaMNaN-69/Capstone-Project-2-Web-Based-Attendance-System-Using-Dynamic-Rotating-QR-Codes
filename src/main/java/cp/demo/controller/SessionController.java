package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.SessionService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Handles lecturer session creation, retrieval and closure.
 */
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    // Retrieves sections assigned to the logged-in lecturer.
    @GetMapping("/my-sections")
    public ResponseEntity<?> getMySections(
            @RequestHeader("Authorization") String authorization) {

        try {
            return ResponseEntity.ok(
                    sessionService.getMySections(authorization));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to load your sections."
            );
        }
    }

    // Creates an attendance session for one of the lecturer's assigned sections.
    @PostMapping
    public ResponseEntity<?> createSession(
            @RequestHeader("Authorization") String authorization,
            @RequestBody Map<String, String> request) {

        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(
                    sessionService.createSession(
                            authorization,
                            request.get("sectionId")));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to create attendance session."
            );
        }
    }

    // Closes an attendance session belonging to the logged-in lecturer.
    @PostMapping("/{sessionId}/close")
    public ResponseEntity<?> closeSession(
            @RequestHeader("Authorization") String authorization,
            @PathVariable String sessionId) {

        try {
            return ResponseEntity.ok(
                    sessionService.closeSession(
                            authorization,
                            sessionId));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to close attendance session."
            );
        }
    }

    // Creates a consistent JSON response for session errors.
    private ResponseEntity<Map<String, String>> error(
            HttpStatus status,
            String message) {

        return ResponseEntity.status(status)
                .body(Map.of("message", message));
    }
}