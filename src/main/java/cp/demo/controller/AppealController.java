package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.AppealService;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * Handles student appeal submissions and lecturer appeal reviews.
 */
@RestController
@RequestMapping("/api/appeals")
public class AppealController {

    private final AppealService appealService;

    public AppealController(AppealService appealService) {
        this.appealService = appealService;
    }

    // Student submits an appeal with an optional supporting document.
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> submitAppeal(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,

            @RequestParam String attendanceRecordId,
            @RequestParam String appealReason,

            @RequestParam(value = "supportingDocument", required = false)
            MultipartFile supportingDocument) {

        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(
                    appealService.submitAppeal(
                            authorization,
                            attendanceRecordId,
                            appealReason,
                            supportingDocument));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to submit appeal.");
        }
    }

    // Only the student who submitted the appeal and the assigned lecturer may access its document.
    @GetMapping("/{appealId}/document")
    public ResponseEntity<?> getDocument(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,
            @PathVariable String appealId) {

        try {
            Map<String, Object> document =
                    appealService.getDocument(authorization, appealId);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE,
                            (String) document.get("contentType"))
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"" + document.get("fileName") + "\"")
                    .header("X-Content-Type-Options", "nosniff")
                    .body((byte[]) document.get("bytes"));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (IllegalArgumentException e) {
            return error(HttpStatus.UNAUTHORIZED, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to open the supporting document.");
        }
    }

    // Student views their submitted appeals.
    @GetMapping("/my")
    public ResponseEntity<?> getMyAppeals(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    appealService.getMyAppeals(authorization));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to retrieve appeals.");
        }
    }

    // Lecturer views appeals belonging to their assigned sections.
    @GetMapping("/lecturer")
    public ResponseEntity<?> getLecturerAppeals(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        try {
            return ResponseEntity.ok(
                    appealService.getLecturerAppeals(authorization));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to retrieve lecturer appeals.");
        }
    }

    // Lecturer approves or rejects a submitted appeal.
    @PostMapping("/{appealId}/decision")
    public ResponseEntity<?> reviewAppeal(
            @RequestHeader(value = "Authorization", required = false)
            String authorization,

            @PathVariable String appealId,
            @RequestBody Map<String, String> request) {

        try {
            appealService.reviewAppeal(
                    authorization,
                    appealId,
                    request == null ? null : request.get("decision"));

            return ResponseEntity.ok(
                    Map.of("message", "Appeal reviewed successfully."));

        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());

        } catch (SecurityException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());

        } catch (Exception e) {
            e.printStackTrace();
            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to review appeal.");
        }
    }

    // Creates a consistent JSON response for controller errors.
    private ResponseEntity<Map<String, String>> error(
            HttpStatus status,
            String message) {

        return ResponseEntity.status(status)
                .body(Map.of("message", message));
    }
}