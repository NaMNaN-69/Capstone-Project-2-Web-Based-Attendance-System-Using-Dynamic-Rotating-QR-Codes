package cp.demo.service;

import cp.demo.model.AttendanceRecord;
import cp.demo.model.Section;
import cp.demo.model.Session;
import cp.demo.model.User;

import cp.demo.repository.AttendanceRecordRepository;
import cp.demo.repository.EnrollmentRepository;
import cp.demo.repository.SectionRepository;
import cp.demo.repository.SessionRepository;
import cp.demo.repository.UserRepository;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * All attendance rules for students and lecturers.
 *
 * Student side: scanning the QR code and viewing the pending check-in. The
 * rules about the pending record itself are in PendingCheckinService, and the
 * passkey step is in WebAuthnService.
 *
 * Lecturer side: the initial Absent records when a session starts, the live
 * roster, manual Present / Absent / Excused changes, and section reports.
 *
 * A student's own attendance dashboard is in StudentAttendanceService.
 */
@Service
public class AttendanceService {

        private final AuthService authService;
        private final PendingCheckinService pendingService;
        private final EnrollmentRepository enrollmentRepository;
        private final AttendanceRecordRepository attendanceRecordRepository;
        private final SessionRepository sessionRepository;
        private final UserRepository userRepository;
        private final SectionRepository sectionRepository;

        public AttendanceService(
                        AuthService authService,
                        PendingCheckinService pendingService,
                        EnrollmentRepository enrollmentRepository,
                        AttendanceRecordRepository attendanceRecordRepository,
                        SessionRepository sessionRepository,
                        UserRepository userRepository,
                        SectionRepository sectionRepository) {

                this.authService = authService;
                this.pendingService = pendingService;
                this.enrollmentRepository = enrollmentRepository;
                this.attendanceRecordRepository = attendanceRecordRepository;
                this.sessionRepository = sessionRepository;
                this.userRepository = userRepository;
                this.sectionRepository = sectionRepository;
        }

        // Authenticates the student and creates a pending check-in after the QR token is validated.
        public Map<String, Object> scanQrCode(
                        String authorization,
                        String sessionId,
                        String token) throws Exception {

                User student = authService.requireCheckInStudent(authorization);

                if (sessionId == null || sessionId.isBlank()
                                || token == null || token.isBlank()) {

                        throw new IllegalArgumentException(
                                        "Session ID and QR token are required.");
                }

                // The pending service performs the session, QR token and enrolment checks.
                String pendingId = pendingService.createPendingCheckin(
                                sessionId,
                                token,
                                student.getId());

                // The browser uses this ID to continue with the passkey verification step.
                return Map.of(
                                "pendingId", pendingId,
                                "redirectUrl", "/pending-checkin.html?id=" + pendingId,
                                "expiresIn", 30);
        }

        // Returns pending check-in details after confirming that the pending record belongs to the student.
        public Map<String, Object> getPendingCheckin(
                        String authorization,
                        String pendingId) throws Exception {

                User student = authService.requireCheckInStudent(authorization);

                return pendingService.getPendingDetails(
                                pendingId,
                                student.getId());
        }

        // Finds a session and confirms that it belongs to the lecturer making the request.
        // The supplied message is used when the session belongs to another lecturer.
        private Session requireOwnedSession(
                        User lecturer,
                        String sessionId,
                        String deniedMessage) throws Exception {

                Session session = sessionRepository.findById(sessionId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Session not found."));

                if (!lecturer.getId().equals(session.getLecturerId())) {
                        throw new SecurityException(deniedMessage);
                }

                return session;
        }

        // Finds a section and confirms that it is assigned to the lecturer making the request.
        // The supplied message is used when the section belongs to another lecturer.
        private Section requireOwnedSection(
                        User lecturer,
                        String sectionId,
                        String deniedMessage) throws Exception {

                Section section = sectionRepository.findById(sectionId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Section not found."));

                if (!lecturer.getId().equals(section.getLecturerId())) {
                        throw new SecurityException(deniedMessage);
                }

                return section;
        }

        // Creates an initial Absent attendance record for every student enrolled in the section.
        public void initializeSessionAttendance(
                        String sessionId,
                        String sectionId) throws Exception {

                Set<String> studentIds = enrollmentRepository.findStudentIdsBySectionId(sectionId);

                for (String studentId : studentIds) {

                        // Avoid creating a second record if one already exists for this student and session.
                        if (attendanceRecordRepository.existsForStudentAndSession(
                                        studentId, sessionId)) {
                                continue;
                        }

                        AttendanceRecord record = new AttendanceRecord();

                        record.setAttendanceStatus("Absent");
                        record.setCheckInTime(null);
                        record.setSessionId(sessionId);
                        record.setStudentId(studentId);

                        attendanceRecordRepository.create(record);
                }
        }

        // Allows a lecturer to mark a student Present during an open session.
        public void markStudentPresent(
                        String authorization,
                        String sessionId,
                        String studentId) throws Exception {

                updateAttendance(authorization, sessionId, studentId, "Present", true);
        }

        // Allows a lecturer to mark a student Absent during an open session.
        public void markStudentAbsent(
                        String authorization,
                        String sessionId,
                        String studentId) throws Exception {

                updateAttendance(authorization, sessionId, studentId, "Absent", true);
        }

        // Allows a lecturer to manually set Present, Absent or Excused for a recent session.
        // Unlike the live-session actions, this method also supports sessions that have closed.
        public void updateManualAttendance(
                        String authorization,
                        String sessionId,
                        String studentId,
                        String status) throws Exception {

                updateAttendance(authorization, sessionId, studentId, status, false);
        }

        /*
         * Handles the shared checks and update for all lecturer attendance changes.
         *
         * When requireOpenSession is true, the session must still be open.
         * When it is false, the lecturer can update attendance after the session has closed.
         */
        private void updateAttendance(
                        String authorization,
                        String sessionId,
                        String studentId,
                        String status,
                        boolean requireOpenSession) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                Session session = requireOwnedSession(
                                lecturer,
                                sessionId,
                                "You are not authorised to manage this session.");

                // Live-session attendance changes are not allowed after the session closes.
                if (requireOpenSession
                                && !"open".equalsIgnoreCase(session.getSessionStatus())) {

                        throw new IllegalStateException(
                                        "This session is already closed.");
                }

                // Check enrolment before changing the attendance record.
                Set<String> enrolledStudents = enrollmentRepository.findStudentIdsBySectionId(
                                session.getSectionId());

                if (!enrolledStudents.contains(studentId)) {
                        throw new IllegalArgumentException(
                                        "Student is not enrolled in this section.");
                }

                attendanceRecordRepository.updateStatus(
                                studentId,
                                sessionId,
                                status);
        }

        // Retrieves the enrolled students and their attendance statuses for a lecturer's session.
        public Map<String, Object> getSessionAttendance(
                        String authorization,
                        String sessionId) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                Session session = requireOwnedSession(
                                lecturer,
                                sessionId,
                                "You are not authorised to view this session.");

                Set<String> studentIds = enrollmentRepository.findStudentIdsBySectionId(
                                session.getSectionId());

                List<Map<String, Object>> students = new ArrayList<>();

                for (String studentId : studentIds) {

                        User student = userRepository.findById(studentId).orElse(null);

                        // Skip missing user records rather than returning incomplete student details.
                        if (student == null) {
                                continue;
                        }

                        // If no attendance record is found, display the default status as Absent.
                        String attendanceStatus = attendanceRecordRepository
                                        .findStatusForStudentAndSession(studentId, sessionId)
                                        .orElse("Absent");

                        Map<String, Object> studentData = new HashMap<>();

                        studentData.put("studentId", studentId);
                        studentData.put("studentName", student.getFullName());
                        studentData.put("attendanceStatus", attendanceStatus);

                        students.add(studentData);
                }

                Map<String, Object> result = new HashMap<>();

                result.put("sessionId", sessionId);
                result.put("sectionId", session.getSectionId());
                result.put("sessionStatus", session.getSessionStatus());
                result.put("students", students);

                return result;
        }

        // Retrieves attendance summaries for all enrolled students in a section.
        public Map<String, Object> getSectionStudentRecords(
                        String authorization,
                        String sectionId) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                requireOwnedSection(
                                lecturer,
                                sectionId,
                                "You are not authorised to view this section.");

                Set<String> studentIds = enrollmentRepository.findStudentIdsBySectionId(sectionId);

                List<String> sessionIds = sessionRepository.findSessionIdsBySectionId(sectionId);

                List<Map<String, Object>> students = new ArrayList<>();

                for (String studentId : studentIds) {

                        User student = userRepository.findById(studentId).orElse(null);

                        if (student == null) {
                                continue;
                        }

                        int presentSessions = 0;

                        // Count the sessions whose attendance status qualifies as attended.
                        for (String sessionId : sessionIds) {

                                if (attendanceRecordRepository
                                                .isCountedAsPresentForStudentAndSession(
                                                                studentId, sessionId)) {

                                        presentSessions++;
                                }
                        }

                        int totalSessions = sessionIds.size();

                        Map<String, Object> studentData = new LinkedHashMap<>();

                        studentData.put("studentId", studentId);
                        studentData.put("studentName", student.getFullName());
                        studentData.put("presentSessions", presentSessions);
                        studentData.put("totalSessions", totalSessions);
                        studentData.put(
                                        "percentage",
                                        calculatePercentage(presentSessions, totalSessions));

                        students.add(studentData);
                }

                Map<String, Object> result = new LinkedHashMap<>();

                result.put("sectionId", sectionId);
                result.put("students", students);

                return result;
        }

        // Retrieves the sessions for a section assigned to the lecturer, with the newest session first.
        public List<Map<String, Object>> getSectionSessions(
                        String authorization,
                        String sectionId) throws Exception {

                User lecturer = authService.requireLecturer(authorization);

                requireOwnedSection(
                                lecturer,
                                sectionId,
                                "You are not authorised to view this section.");

                List<String> sessionIds = sessionRepository.findSessionIdsBySectionId(sectionId);

                List<Map<String, Object>> sessions = new ArrayList<>();

                for (String sessionId : sessionIds) {

                        Optional<Session> optionalSession = sessionRepository.findById(sessionId);

                        // Ignore session IDs that no longer have a corresponding session document.
                        if (optionalSession.isEmpty()) {
                                continue;
                        }

                        Session session = optionalSession.get();

                        Map<String, Object> item = new LinkedHashMap<>();

                        item.put("sessionId", sessionId);
                        item.put("sectionId", sectionId);
                        item.put("sessionDate", session.getStartTime());
                        item.put("sessionStatus", session.getSessionStatus());

                        sessions.add(item);
                }

                // Sort by date in descending order; sessions without a date are placed at the end.
                sessions.sort(Comparator.comparing(
                                (Map<String, Object> item) -> (Date) item.get("sessionDate"),
                                Comparator.nullsLast(Comparator.<Date>reverseOrder())));

                return sessions;
        }

        // Calculates the attendance percentage to two decimal places.
        // Returns null when there are no sessions to calculate.
        private Double calculatePercentage(int present, int total) {
                return total == 0
                                ? null
                                : Math.round((present * 10000.0) / total) / 100.0;
        }
}