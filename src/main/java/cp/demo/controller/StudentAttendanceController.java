package cp.demo.controller;

import cp.demo.exception.ApiException;
import cp.demo.service.StudentAttendanceService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Handles student attendance summaries and dashboard information.
 */
@RestController
@RequestMapping("/api/attendance")
public class StudentAttendanceController {

    private final StudentAttendanceService studentAttendanceService;

    public StudentAttendanceController(
            StudentAttendanceService studentAttendanceService) {

        this.studentAttendanceService = studentAttendanceService;
    }

    // Retrieves attendance information for the logged-in student.
    @GetMapping("/my-classes")
    public ResponseEntity<?> getMyClassAttendance(
            @RequestHeader("Authorization") String authorization) {

        try {
            return ResponseEntity.ok(
                    studentAttendanceService.getMyClassAttendance(
                            authorization));

        } catch (ApiException e) {
            return ResponseEntity.status(e.getStatus())
                    .body(Map.of("message", e.getMessage()));

        } catch (Exception e) {
            e.printStackTrace();

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "message",
                            "Unable to load attendance records."
                    ));
        }
    }
}