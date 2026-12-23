package cp.demo.service;

import cp.demo.exception.ApiException;
import cp.demo.model.Section;
import cp.demo.model.Session;
import cp.demo.model.User;
import cp.demo.repository.SectionRepository;
import cp.demo.repository.SessionRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SessionService {

    private final AuthService authService;
    private final SectionRepository sectionRepository;
    private final SessionRepository sessionRepository;
    private final QrTokenService qrTokenService;
    private final AttendanceService attendanceService;

    public SessionService(
            AuthService authService,
            SectionRepository sectionRepository,
            SessionRepository sessionRepository,
            QrTokenService qrTokenService,
            AttendanceService attendanceService) {

        this.authService = authService;
        this.sectionRepository = sectionRepository;
        this.sessionRepository = sessionRepository;
        this.qrTokenService = qrTokenService;
        this.attendanceService = attendanceService;
    }

    // Get sections assigned to the logged-in lecturer.
    public List<Map<String, Object>> getMySections(
            String authorization) throws Exception {

        User lecturer = authService.requireLecturer(authorization);

        List<Section> sections = sectionRepository.findByLecturerId(lecturer.getId());

        List<Map<String, Object>> result = new ArrayList<>();

        for (Section section : sections) {

            Map<String, Object> item = new HashMap<>();

            item.put("sectionId", section.getSectionId());
            item.put("courseId", section.getCourseId());
            item.put("classType", section.getClassType());
            item.put("groupNumber", section.getGroupNumber());
            item.put("semester", section.getSemester());

            item.put(
                    "activeSessionId",
                    sessionRepository
                            .findActiveSessionId(section.getSectionId())
                            .orElse(null));

            result.add(item);
        }

        return result;
    }

    // Create a session for one of the lecturer's assigned sections.
    public Map<String, Object> createSession(
            String authorization,
            String sectionId) throws Exception {

        User lecturer = authService.requireLecturer(authorization);

        if (sectionId == null || sectionId.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Section ID is required.");
        }

        Section section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Section not found."));

        if (!lecturer.getId().equals(section.getLecturerId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not assigned to this section.");
        }

        if (sessionRepository.findActiveSessionId(sectionId).isPresent()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "This section already has an active session.");
        }

        // Create the session first, then its first QR token.
        String sessionId = UUID.randomUUID().toString();

        sessionRepository.createOpenSession(
                sessionId,
                sectionId,
                lecturer.getId(),
                new Date());

        qrTokenService.rotateToken(sessionId);

        // Initialize Absent attendance records for enrolled students.
        try {

            attendanceService.initializeSessionAttendance(
                    sessionId,
                    sectionId);

        } catch (Exception e) {

            // Prevent an incomplete session from remaining active.
            try {
                qrTokenService.closeSession(sessionId);
            } catch (Exception closeException) {
                e.addSuppressed(closeException);
            }

            throw e;
        }

        Map<String, Object> result = new HashMap<>();

        result.put(
                "message",
                "Attendance session created successfully.");

        result.put("sessionId", sessionId);

        return result;
    }

    // Close a session belonging to the logged-in lecturer.
    public Map<String, Object> closeSession(
            String authorization,
            String sessionId) throws Exception {

        User lecturer = authService.requireLecturer(authorization);

        Optional<Session> optionalSession = sessionRepository.findById(sessionId);

        if (optionalSession.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Session not found.");
        }

        Session session = optionalSession.get();

        if (!lecturer.getId().equals(session.getLecturerId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not allowed to close this session.");
        }

        qrTokenService.closeSession(sessionId);

        Map<String, Object> result = new HashMap<>();

        result.put(
                "message",
                "Attendance session closed successfully.");

        return result;
    }
}