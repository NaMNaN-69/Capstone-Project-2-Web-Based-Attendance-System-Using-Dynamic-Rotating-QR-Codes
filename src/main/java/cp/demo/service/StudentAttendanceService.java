package cp.demo.service;

import cp.demo.model.AttendanceRecord;
import cp.demo.model.Section;
import cp.demo.model.Session;
import cp.demo.model.User;

import cp.demo.repository.AttendanceRecordRepository;
import cp.demo.repository.CourseRepository;
import cp.demo.repository.EnrollmentRepository;
import cp.demo.repository.SectionRepository;
import cp.demo.repository.SessionRepository;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds everything the student attendance dashboard shows: one summary per
 * enrolled class, the combined percentage per course, and the latest
 * attendance records.
 *
 * Only classes that have already happened are counted. The system has no
 * timetable, so it never guesses how many classes a semester will have.
 */
@Service
public class StudentAttendanceService {

    // How many recent attendance records the dashboard shows.
    private static final int RECENT_RECORD_LIMIT = 10;

    private final AuthService authService;
    private final EnrollmentRepository enrollmentRepository;
    private final SectionRepository sectionRepository;
    private final CourseRepository courseRepository;
    private final SessionRepository sessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;

    public StudentAttendanceService(
            AuthService authService,
            EnrollmentRepository enrollmentRepository,
            SectionRepository sectionRepository,
            CourseRepository courseRepository,
            SessionRepository sessionRepository,
            AttendanceRecordRepository attendanceRecordRepository) {

        this.authService = authService;
        this.enrollmentRepository = enrollmentRepository;
        this.sectionRepository = sectionRepository;
        this.courseRepository = courseRepository;
        this.sessionRepository = sessionRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
    }

    // Present and total sessions of one class, plus the student's most
    // recent attendance record in it.
    private static class SectionAttendance {
        int presentSessions;
        int totalSessions;
        AttendanceRecord latestRecord;
    }

    public Map<String, Object> getMyClassAttendance(String authorization)
            throws Exception {

        User student = authService.requireDashboardStudent(authorization);

        String studentId = student.getId();

        Set<String> sectionIds =
                enrollmentRepository.findSectionIdsByStudentId(studentId);

        List<AttendanceRecord> attendanceRecords =
                attendanceRecordRepository.findByStudentId(studentId);

        Map<String, AttendanceRecord> recordsBySession =
                indexBySession(attendanceRecords);

        List<Map<String, Object>> classResults = new ArrayList<>();

        // Combined attendance for each course_id.
        // Index 0 = Present + Excused, index 1 = total sessions.
        Map<String, int[]> courseTotals = new LinkedHashMap<>();

        int overallPresent = 0;
        int overallSessions = 0;

        for (String sectionId : sectionIds) {

            Optional<Section> optionalSection =
                    sectionRepository.findById(sectionId);

            if (optionalSection.isEmpty()) {
                continue;
            }

            Section section = optionalSection.get();

            SectionAttendance attendance = countSectionAttendance(
                    sectionId, recordsBySession);

            addToCourseTotals(courseTotals, section.getCourseId(), attendance);

            classResults.add(
                    buildClassSummary(sectionId, section, attendance));

            overallPresent += attendance.presentSessions;
            overallSessions += attendance.totalSessions;
        }

        addCoursePercentages(classResults, courseTotals);

        Map<String, Object> response = new LinkedHashMap<>();

        response.put(
                "overallPercentage",
                calculatePercentage(overallPresent, overallSessions));
        response.put("presentSessions", overallPresent);
        response.put("totalSessions", overallSessions);
        response.put("classes", classResults);
        response.put(
                "recentCheckins",
                buildRecentAttendance(attendanceRecords));

        return response;
    }

    // Looks up a student's attendance record by session id.
    private Map<String, AttendanceRecord> indexBySession(
            List<AttendanceRecord> records) {

        Map<String, AttendanceRecord> recordsBySession =
                new LinkedHashMap<>();

        for (AttendanceRecord record : records) {

            if (record.getSessionId() == null
                    || record.getSessionId().isBlank()) {
                continue;
            }

            recordsBySession.put(record.getSessionId(), record);
        }

        return recordsBySession;
    }

    // Counts the classes of one section for this student and finds the
    // student's latest record.
    //
    // A class counts once its result is decided: it has finished, or the
    // student is already Present or Excused. A class that is still running
    // does not count against a student who has not checked in yet, so the
    // percentage only covers classes that have really happened.
    private SectionAttendance countSectionAttendance(
            String sectionId,
            Map<String, AttendanceRecord> recordsBySession)
            throws Exception {

        List<String> sessionIds =
                sessionRepository.findSessionIdsBySectionId(sectionId);

        SectionAttendance result = new SectionAttendance();

        Date latestSessionDate = null;

        for (String sessionId : sessionIds) {

            AttendanceRecord record = recordsBySession.get(sessionId);

            Session session =
                    sessionRepository.findById(sessionId).orElse(null);

            // Skip a running class that is not decided for this student yet.
            if (session != null && isUndecided(record, session)) {
                continue;
            }

            result.totalSessions++;

            // Both Present and Excused count towards attendance.
            if (record != null && countsAsAttended(record)) {
                result.presentSessions++;
            }

            // Without a session document there is no date to compare.
            if (session == null) {
                continue;
            }

            Date sessionDate = session.getStartTime();

            if (record != null
                    && (result.latestRecord == null
                    || (sessionDate != null
                    && (latestSessionDate == null
                    || sessionDate.after(latestSessionDate))))) {

                result.latestRecord = record;
                latestSessionDate = sessionDate;
            }
        }

        return result;
    }

    // True while a session is still running and the student has not been
    // marked Present or Excused in it. Every student starts a session with an
    // Absent record, so that record is only a starting value, not a result.
    // The record can be null for a student who has no record in the session.
    private boolean isUndecided(AttendanceRecord record, Session session) {

        boolean running = "open".equalsIgnoreCase(session.getSessionStatus());

        boolean notAttended = record == null || !countsAsAttended(record);

        return running && notAttended;
    }

    private boolean countsAsAttended(AttendanceRecord record) {
        String status = record.getAttendanceStatus();

        return "Present".equalsIgnoreCase(status)
                || "Excused".equalsIgnoreCase(status);
    }

    // Adds one class to the running total of its course.
    private void addToCourseTotals(
            Map<String, int[]> courseTotals,
            String courseId,
            SectionAttendance attendance) {

        if (courseId == null || courseId.isBlank()) {
            return;
        }

        int[] totals = courseTotals.computeIfAbsent(
                courseId,
                key -> new int[2]);

        totals[0] += attendance.presentSessions;
        totals[1] += attendance.totalSessions;
    }

    private Map<String, Object> buildClassSummary(
            String sectionId,
            Section section,
            SectionAttendance attendance) throws Exception {

        String courseId = section.getCourseId();
        String courseName = resolveCourseName(courseId);
        AttendanceRecord latest = attendance.latestRecord;

        Map<String, Object> classData = new LinkedHashMap<>();

        classData.put("sectionId", sectionId);
        classData.put("courseId", courseId);
        classData.put(
                "courseName",
                courseName != null ? courseName : "Unknown Course");
        classData.put(
                "classType",
                section.getClassType() != null ? section.getClassType() : "");
        classData.put(
                "groupNumber",
                section.getGroupNumber() != null ? section.getGroupNumber() : "");
        classData.put(
                "semester",
                section.getSemester() != null ? section.getSemester() : "");

        // Attendance of this individual class.
        classData.put("presentSessions", attendance.presentSessions);
        classData.put("totalSessions", attendance.totalSessions);
        classData.put(
                "percentage",
                calculatePercentage(
                        attendance.presentSessions,
                        attendance.totalSessions));

        classData.put(
                "latestStatus",
                latest != null ? latest.getAttendanceStatus() : null);
        classData.put(
                "latestAttendanceRecordId",
                latest != null ? latest.getAttendanceRecordId() : null);

        return classData;
    }

    // Adds the combined course percentage to each class.
    private void addCoursePercentages(
            List<Map<String, Object>> classResults,
            Map<String, int[]> courseTotals) {

        for (Map<String, Object> classData : classResults) {

            String courseId = (String) classData.get("courseId");

            int[] totals = courseId == null
                    ? null
                    : courseTotals.get(courseId);

            if (totals != null) {
                classData.put("coursePresentSessions", totals[0]);
                classData.put("courseTotalSessions", totals[1]);
                classData.put(
                        "coursePercentage",
                        calculatePercentage(totals[0], totals[1]));

            } else {
                classData.put("coursePresentSessions", null);
                classData.put("courseTotalSessions", null);
                classData.put("coursePercentage", null);
            }
        }
    }

    // The course name when it exists, otherwise the course id.
    private String resolveCourseName(String courseId) throws Exception {

        if (courseId == null || courseId.isBlank()) {
            return courseId;
        }

        return courseRepository.findCourseNameById(courseId)
                .orElse(courseId);
    }

    // The student's latest attendance records, newest session first.
    private List<Map<String, Object>> buildRecentAttendance(
            List<AttendanceRecord> records) throws Exception {

        List<Map<String, Object>> recent = new ArrayList<>();

        for (AttendanceRecord record : records) {

            if (record.getSessionId() == null
                    || record.getSessionId().isBlank()) {
                continue;
            }

            Optional<Session> optionalSession =
                    sessionRepository.findById(record.getSessionId());

            if (optionalSession.isEmpty()) {
                continue;
            }

            Session session = optionalSession.get();

            // Do not show the starting Absent record of a running session.
            if (isUndecided(record, session)) {
                continue;
            }

            Optional<Section> optionalSection =
                    sectionRepository.findById(session.getSectionId());

            if (optionalSection.isEmpty()) {
                continue;
            }

            String courseId = optionalSection.get().getCourseId();
            String courseName = resolveCourseName(courseId);

            Map<String, Object> item = new LinkedHashMap<>();

            item.put("attendanceRecordId", record.getAttendanceRecordId());
            item.put("attendanceStatus", record.getAttendanceStatus());
            item.put("checkInTime", record.getCheckInTime());
            item.put("sessionDate", session.getStartTime());
            item.put("sessionEndTime", session.getEndTime());
            item.put("courseId", courseId);
            item.put(
                    "courseName",
                    courseName != null ? courseName : "Unknown Course");

            recent.add(item);
        }

        // Newest session first. Records without a session date go last.
        recent.sort(Comparator.comparing(
                (Map<String, Object> item) -> (Date) item.get("sessionDate"),
                Comparator.nullsLast(Comparator.<Date>reverseOrder())));

        if (recent.size() > RECENT_RECORD_LIMIT) {
            return new ArrayList<>(recent.subList(0, RECENT_RECORD_LIMIT));
        }

        return recent;
    }

    // Percentage rounded to 2 decimals, or null when there are no sessions.
    private Double calculatePercentage(int present, int total) {
        return total == 0
                ? null
                : Math.round((present * 10000.0) / total) / 100.0;
    }
}