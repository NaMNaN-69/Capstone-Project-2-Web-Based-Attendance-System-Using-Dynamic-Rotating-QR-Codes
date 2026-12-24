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

    // Holds the attendance totals for one section and the student's latest attendance record.
    private static class SectionAttendance {
        int presentSessions;
        int totalSessions;
        AttendanceRecord latestRecord;
    }

    // Builds the student's dashboard using their enrolled sections and stored attendance records.
    public Map<String, Object> getMyClassAttendance(String authorization)
            throws Exception {

        User student = authService.requireDashboardStudent(authorization);

        String studentId = student.getId();

        Set<String> sectionIds =
                enrollmentRepository.findSectionIdsByStudentId(studentId);

        List<AttendanceRecord> attendanceRecords =
                attendanceRecordRepository.findByStudentId(studentId);

        // Index the records by session ID so they can be retrieved without repeatedly searching the list.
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

            // Skip section IDs that no longer have a corresponding section document.
            if (optionalSection.isEmpty()) {
                continue;
            }

            Section section = optionalSection.get();

            SectionAttendance attendance = countSectionAttendance(
                    sectionId, recordsBySession);

            // Add this section's totals to its course so lecture and tutorial sections can be combined.
            addToCourseTotals(courseTotals, section.getCourseId(), attendance);

            classResults.add(
                    buildClassSummary(sectionId, section, attendance));

            overallPresent += attendance.presentSessions;
            overallSessions += attendance.totalSessions;
        }

        // Attach the combined course percentage to each relevant class summary.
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

    // Creates a lookup using session IDs so each attendance record can be found directly.
    private Map<String, AttendanceRecord> indexBySession(
            List<AttendanceRecord> records) {

        Map<String, AttendanceRecord> recordsBySession =
                new LinkedHashMap<>();

        for (AttendanceRecord record : records) {

            // Ignore records without a session ID because they cannot be matched to a session.
            if (record.getSessionId() == null
                    || record.getSessionId().isBlank()) {
                continue;
            }

            recordsBySession.put(record.getSessionId(), record);
        }

        return recordsBySession;
    }

    // Counts the sessions for one section and identifies the student's latest attendance record.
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

            // Keep the record associated with the latest session date.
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

    // Checks whether a session is still running and has no final attendance result for the student.
    // The initial Absent record is only a starting value while the session remains open.
    private boolean isUndecided(AttendanceRecord record, Session session) {

        boolean running = "open".equalsIgnoreCase(session.getSessionStatus());

        boolean notAttended = record == null || !countsAsAttended(record);

        return running && notAttended;
    }

    // Determines whether an attendance status should count towards attended sessions.
    private boolean countsAsAttended(AttendanceRecord record) {
        String status = record.getAttendanceStatus();

        return "Present".equalsIgnoreCase(status)
                || "Excused".equalsIgnoreCase(status);
    }

    // Adds a section's attendance totals to the totals for its course.
    private void addToCourseTotals(
            Map<String, int[]> courseTotals,
            String courseId,
            SectionAttendance attendance) {

        if (courseId == null || courseId.isBlank()) {
            return;
        }

        // Each course stores two totals: attended sessions and total counted sessions.
        int[] totals = courseTotals.computeIfAbsent(
                courseId,
                key -> new int[2]);

        totals[0] += attendance.presentSessions;
        totals[1] += attendance.totalSessions;
    }

    // Builds the attendance information displayed for an individual section.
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

        // Attendance totals and percentage for this individual section.
        classData.put("presentSessions", attendance.presentSessions);
        classData.put("totalSessions", attendance.totalSessions);
        classData.put(
                "percentage",
                calculatePercentage(
                        attendance.presentSessions,
                        attendance.totalSessions));

        // Include the latest record details when an attendance record is available.
        classData.put(
                "latestStatus",
                latest != null ? latest.getAttendanceStatus() : null);
        classData.put(
                "latestAttendanceRecordId",
                latest != null ? latest.getAttendanceRecordId() : null);

        return classData;
    }

    // Adds the combined course attendance totals and percentage to each class summary.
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
                // Return null values when no course totals are available.
                classData.put("coursePresentSessions", null);
                classData.put("courseTotalSessions", null);
                classData.put("coursePercentage", null);
            }
        }
    }

    // Retrieves the course name, using the course ID as a fallback when no name is found.
    private String resolveCourseName(String courseId) throws Exception {

        if (courseId == null || courseId.isBlank()) {
            return courseId;
        }

        return courseRepository.findCourseNameById(courseId)
                .orElse(courseId);
    }

    // Builds the student's recent attendance list, ordered by session date.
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

            // Skip records whose session document can no longer be found.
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

            // A record without a matching section cannot provide its course details.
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

        // Limit the dashboard list to the configured number of recent records.
        if (recent.size() > RECENT_RECORD_LIMIT) {
            return new ArrayList<>(recent.subList(0, RECENT_RECORD_LIMIT));
        }

        return recent;
    }

    // Calculates the attendance percentage to two decimal places.
    // Returns null when there are no sessions to calculate.
    private Double calculatePercentage(int present, int total) {
        return total == 0
                ? null
                : Math.round((present * 10000.0) / total) / 100.0;
    }
}