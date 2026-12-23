package cp.demo.controller;

import cp.demo.service.AttendanceService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Attendance endpoints. Students scan the QR code here, and lecturers view
 * and change attendance. All the rules are in AttendanceService, so each
 * method only passes the request on and returns the result.
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

        // A service call that returns the response body.
        private interface Action {
                Object run() throws Exception;
        }

        private final AttendanceService attendanceService;

        public AttendanceController(AttendanceService attendanceService) {
                this.attendanceService = attendanceService;
        }

        /*
         * Turns the result or the exception of a service call into the JSON
         * response used by every endpoint below:
         *
         * SecurityException -> 403
         * IllegalArgument / IllegalState -> 400
         * anything else -> 500 with failureMessage
         */
        private ResponseEntity<?> handle(Action action, String failureMessage) {

                try {
                        return ResponseEntity.ok(action.run());

                } catch (SecurityException e) {
                        return ResponseEntity.status(403)
                                        .body(Map.of("message", e.getMessage()));

                } catch (IllegalArgumentException | IllegalStateException e) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("message", e.getMessage()));

                } catch (Exception e) {
                        e.printStackTrace();

                        return ResponseEntity.internalServerError()
                                        .body(Map.of("message", failureMessage));
                }
        }

        // ------------------------------------------------------------------
        // Student check-in
        // ------------------------------------------------------------------

        @PostMapping("/scan")
        public ResponseEntity<?> scanQrCode(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @RequestBody Map<String, String> body) {

                return handle(
                                () -> attendanceService.scanQrCode(
                                                authorization,
                                                body.get("sessionId"),
                                                body.get("token")),
                                "Unable to process attendance scan.");
        }

        @GetMapping("/pending/{pendingId}")
        public ResponseEntity<?> getPendingCheckin(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String pendingId) {

                return handle(
                                () -> attendanceService.getPendingCheckin(
                                                authorization,
                                                pendingId),
                                "Unable to retrieve pending check-in.");
        }

        // ------------------------------------------------------------------
        // Session attendance
        // ------------------------------------------------------------------

        // Retrieve the attendance roster of a session.
        @GetMapping("/sessions/{sessionId}")
        public ResponseEntity<?> getSessionAttendance(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sessionId) {

                return handle(
                                () -> attendanceService.getSessionAttendance(
                                                authorization,
                                                sessionId),
                                "Unable to retrieve session attendance.");
        }

        // Live session: mark a student Present.
        @PostMapping("/sessions/{sessionId}/students/{studentId}/present")
        public ResponseEntity<?> markStudentPresent(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sessionId,
                        @PathVariable String studentId) {

                return handle(
                                () -> {
                                        attendanceService.markStudentPresent(
                                                        authorization,
                                                        sessionId,
                                                        studentId);

                                        return Map.of("message", "Student marked present.");
                                },
                                "Unable to update attendance.");
        }

        // Live session: mark a student Absent.
        @PostMapping("/sessions/{sessionId}/students/{studentId}/absent")
        public ResponseEntity<?> markStudentAbsent(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sessionId,
                        @PathVariable String studentId) {

                return handle(
                                () -> {
                                        attendanceService.markStudentAbsent(
                                                        authorization,
                                                        sessionId,
                                                        studentId);

                                        return Map.of("message", "Student marked absent.");
                                },
                                "Unable to update attendance.");
        }

        // Recent session: manually set Present, Absent or Excused.
        @PostMapping("/sessions/{sessionId}/students/{studentId}/status")
        public ResponseEntity<?> updateManualAttendance(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sessionId,
                        @PathVariable String studentId,
                        @RequestBody Map<String, String> body) {

                return handle(
                                () -> {
                                        attendanceService.updateManualAttendance(
                                                        authorization,
                                                        sessionId,
                                                        studentId,
                                                        body.get("status"));

                                        return Map.of("message", "Attendance updated successfully.");
                                },
                                "Unable to update attendance.");
        }

        // ------------------------------------------------------------------
        // Section reports
        // ------------------------------------------------------------------

        // Retrieve attendance summaries for a section.
        @GetMapping("/section/{sectionId}/students")
        public ResponseEntity<?> getSectionStudentRecords(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sectionId) {

                return handle(
                                () -> attendanceService.getSectionStudentRecords(
                                                authorization,
                                                sectionId),
                                "Unable to retrieve section attendance records.");
        }

        // Retrieve all sessions of a section.
        @GetMapping("/section/{sectionId}/sessions")
        public ResponseEntity<?> getSectionSessions(
                        @RequestHeader(value = "Authorization", required = false) String authorization,
                        @PathVariable String sectionId) {

                return handle(
                                () -> attendanceService.getSectionSessions(
                                                authorization,
                                                sectionId),
                                "Unable to retrieve section sessions.");
        }
}