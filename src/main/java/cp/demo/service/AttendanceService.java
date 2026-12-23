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

        // ------------------------------------------------------------------
        // Student check-in
        // ------------------------------------------------------------------

        // Student scans the QR code.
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

                String pendingId = pendingService.createPendingCheckin(
                                sessionId,
                                token,
                                student.getId());

                return Map.of(
                                "pendingId", pendingId,
                                "redirectUrl", "/pending-checkin.html?id=" + pendingId,
                                "expiresIn", 30);
        }

        // Return pending check-in details.
        public Map<String, Object> getPendingCheckin(
                        String authorization,
                        String pendingId) throws Exception {

                User student = authService.requireCheckInStudent(authorization);

                return pendingService.getPendingDetails(
                                pendingId,
                                student.getId());
        }

        // ------------------------------------------------------------------
        // Ownership checks (shared by every lecturer method below)
        // ------------------------------------------------------------------

        // Returns the session, or throws if it does not exist or belongs to a
        // different lecturer. deniedMessage is shown in the second case.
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

        // Returns the section, or throws if it does not exist or is taught by a
        // different lecturer. deniedMessage is shown in the second case.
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

        // ------------------------------------------------------------------
        // Session attendance
        // ------------------------------------------------------------------

        // Create initial Absent records for enrolled students.
        public void initializeSessionAttendance(
                        String sessionId,
                        String sectionId) throws Exception {

                Set<String> studentIds = enrollmentRepository.findStudentIdsBySectionId(sectionId);

                for (String studentId : studentIds) {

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

        // Live session: mark Present.
        public void markStudentPresent(
                        String authorization,
                        String sessionId,
                        String studentId) throws Exception {

                updateAttendance(authorization, sessionId, studentId, "Present", true);
        }

        // Live session: mark Absent.
        public void markStudentAbsent(
                        String authorization,
                        String sessionId,
                        String studentId) throws Exception {

                updateAttendance(authorization, sessionId, studentId, "Absent", true);
        }

        // Recent session: manually update Present, Absent or Excused.
        // This also works after the session has closed.
        public void updateManualAttendance(
                        String authorization,
                        String sessionId,
                        String studentId,
                        String status) throws Exception {

                updateAttendance(authorization, sessionId, studentId, status, false);
        }

        /*
         * Shared attendance update logic.
         *
         * requireOpenSession = true:
         * Used by the live-session Present and Absent actions.
         *
         * requireOpenSession = false:
         * Used by Recent Sessions, including sessions that are closed.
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

                if (requireOpenSession
                                && !"open".equalsIgnoreCase(session.getSessionStatus())) {

                        throw new IllegalStateException(
                                        "This session is already closed.");
                }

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

        // Retrieve the attendance roster for a session.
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

                        if (student == null) {
                                continue;
                        }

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

        // ------------------------------------------------------------------
        // Section reports
        // ------------------------------------------------------------------

        // Retrieve attendance summaries for all students in a section.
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

        // Retrieve sessions belonging to a section assigned to this lecturer,
        // newest first.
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

                // Newest first. Sessions without a date go last.
                sessions.sort(Comparator.comparing(
                                (Map<String, Object> item) -> (Date) item.get("sessionDate"),
                                Comparator.nullsLast(Comparator.<Date>reverseOrder())));

                return sessions;
        }

        // Percentage rounded to 2 decimals, or null when there are no sessions.
        private Double calculatePercentage(int present, int total) {
                return total == 0
                                ? null
                                : Math.round((present * 10000.0) / total) / 100.0;
        }
}