package cp.demo.service;


import cp.demo.exception.ApiException;
import cp.demo.model.Appeal;
import cp.demo.model.AttendanceRecord;
import cp.demo.model.Section;
import cp.demo.model.Session;
import cp.demo.model.User;

import cp.demo.repository.AppealRepository;
import cp.demo.repository.AttendanceRecordRepository;
import cp.demo.repository.CourseRepository;
import cp.demo.repository.SectionRepository;
import cp.demo.repository.SessionRepository;
import cp.demo.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@Service
public class AppealService {

    private final AuthService authService;
    private final AppealRepository appealRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final SessionRepository sessionRepository;
    private final SectionRepository sectionRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;

    // Folder on the server's disk where supporting documents are saved.
    // Free to use: no Firebase Storage and no billing are needed.
    @Value("${app.appeals.upload-dir:uploads/appeals}")
    private String uploadDir;

    public AppealService(
            AuthService authService,
            AppealRepository appealRepository,
            AttendanceRecordRepository attendanceRepository,
            SessionRepository sessionRepository,
            SectionRepository sectionRepository,
            CourseRepository courseRepository,
            UserRepository userRepository) {

        this.authService = authService;
        this.appealRepository = appealRepository;
        this.attendanceRepository = attendanceRepository;
        this.sessionRepository = sessionRepository;
        this.sectionRepository = sectionRepository;
        this.courseRepository = courseRepository;
        this.userRepository = userRepository;
    }

    // Student submits an appeal.
    public Map<String, Object> submitAppeal(
            String authorization,
            String attendanceRecordId,
            String appealReason,
            MultipartFile supportingDocument) throws Exception {

        User student = authService.requireDashboardStudent(authorization);

        if (attendanceRecordId == null
                || attendanceRecordId.isBlank()
                || appealReason == null
                || appealReason.isBlank()) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Attendance record and appeal reason are required.");
        }

        if (appealReason.trim().length() > 2000) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Appeal reason cannot exceed 2000 characters.");
        }

        AttendanceRecord attendance = findAttendance(
                student.getId(), attendanceRecordId);

        if (attendance == null
                || !"Absent".equalsIgnoreCase(
                        attendance.getAttendanceStatus())) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "You can only appeal your own Absent attendance record.");
        }

        Session session = sessionRepository
                .findById(attendance.getSessionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Session was not found."));

        sectionRepository.findById(session.getSectionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Section was not found."));

        if (appealRepository.hasAppealForStudentAndSession(
                student.getId(), attendance.getSessionId())) {

            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "You have already submitted an appeal for this session.");
        }

        Appeal appeal = new Appeal();
        appeal.setAppealId(UUID.randomUUID().toString());
        appeal.setAttendanceRecordId(attendanceRecordId);
        appeal.setStudentId(student.getId());
        appeal.setAppealReason(appealReason.trim());
        appeal.setAppealStatus("Pending");
        appeal.setSubmittedAt(new Date());

        String uploadedPath = null;

        if (supportingDocument != null
                && !supportingDocument.isEmpty()) {

            uploadedPath = uploadDocument(
                    student.getId(),
                    appeal.getAppealId(),
                    supportingDocument);

            // Firestore keeps only this reference. The file itself is opened
            // through getDocument, which checks who is asking.
            appeal.setDocumentUrl(
                    "/api/appeals/" + appeal.getAppealId() + "/document");
        }

        try {
            appealRepository.create(appeal);
        } catch (Exception e) {
            if (uploadedPath != null) {
                deleteDocument(uploadedPath);
            }
            throw e;
        }

        return buildResponse(appeal);
    }

    // Student views their own appeals.
    public List<Map<String, Object>> getMyAppeals(
            String authorization) throws Exception {

        User student = authService.requireDashboardStudent(authorization);

        return buildResponses(
                appealRepository.findByStudentId(student.getId()));
    }

    // Lecturer views appeals belonging to their assigned sections.
    public List<Map<String, Object>> getLecturerAppeals(
            String authorization) throws Exception {

        User lecturer = authService.requireLecturer(authorization);

        List<Appeal> result = new ArrayList<>();

        for (Appeal appeal : appealRepository.findAll()) {

            if (lecturerTeachesAppeal(lecturer, appeal)) {
                result.add(appeal);
            }
        }

        return buildResponses(result);
    }

    // Lecturer approves or rejects an appeal.
    public void reviewAppeal(
            String authorization,
            String appealId,
            String decision) throws Exception {

        User lecturer = authService.requireLecturer(authorization);

        if (!"Approved".equalsIgnoreCase(decision)
                && !"Rejected".equalsIgnoreCase(decision)) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Decision must be Approved or Rejected.");
        }

        Appeal appeal = appealRepository.findById(appealId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Appeal was not found."));

        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        if (attendance == null) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Attendance record was not found.");
        }

        Session session = sessionRepository
                .findById(attendance.getSessionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Session was not found."));

        Section section = sectionRepository
                .findById(session.getSectionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Section was not found."));

        if (!lecturer.getId().equals(section.getLecturerId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not assigned to this class.");
        }

        appealRepository.review(
                appealId,
                decision.equalsIgnoreCase("Approved")
                        ? "Approved"
                        : "Rejected",
                lecturer.getId());
    }

    // Find an attendance record and confirm its student ownership.
    private AttendanceRecord findAttendance(
            String studentId,
            String attendanceRecordId) throws Exception {

        return attendanceRepository.findByStudentId(studentId)
                .stream()
                .filter(record -> attendanceRecordId.equals(
                        record.getAttendanceRecordId()))
                .findFirst()
                .orElse(null);
    }

    // Build the response fields expected by dashboard.js.
    private List<Map<String, Object>> buildResponses(
            List<Appeal> appeals) throws Exception {

        List<Map<String, Object>> responses = new ArrayList<>();

        for (Appeal appeal : appeals) {
            responses.add(buildResponse(appeal));
        }

        responses.sort((a, b) -> {
            Date first = (Date) a.get("submittedAt");
            Date second = (Date) b.get("submittedAt");

            if (first == null)
                return second == null ? 0 : 1;
            if (second == null)
                return -1;

            return second.compareTo(first);
        });

        return responses;
    }

    private Map<String, Object> buildResponse(
            Appeal appeal) throws Exception {

        Map<String, Object> response = new HashMap<>();

        User student = userRepository.findById(appeal.getStudentId())
                .orElse(null);

        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        String sectionName = "Section";

        if (attendance != null) {
            Optional<Session> session = sessionRepository.findById(attendance.getSessionId());

            if (session.isPresent()) {
                Optional<Section> section = sectionRepository.findById(
                        session.get().getSectionId());

                if (section.isPresent()) {
                    Section sectionData = section.get();

                    sectionName = (sectionData.getCourseId() == null
                            ? "Course"
                            : sectionData.getCourseId())
                            + " - "
                            + (sectionData.getGroupNumber() == null
                                    ? "Section"
                                    : sectionData.getGroupNumber());
                }
            }
        }

        response.put("appealId", appeal.getAppealId());
        response.put("attendanceRecordId", appeal.getAttendanceRecordId());
        response.put("studentId", appeal.getStudentId());
        response.put("studentName",
                student == null ? "Student" : student.getFullName());
        response.put("sectionName", sectionName);
        response.put("appealReason", appeal.getAppealReason());
        response.put("appealStatus", appeal.getAppealStatus());
        response.put("submittedAt", appeal.getSubmittedAt());
        response.put("reviewedAt", appeal.getReviewedAt());
        response.put("reviewedBy", appeal.getReviewedBy());
        response.put("supportingDocument", appeal.getDocumentUrl());

        return response;
    }

    // True when the appealed class is taught by this lecturer.
    private boolean lecturerTeachesAppeal(
            User lecturer,
            Appeal appeal) throws Exception {

        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        if (attendance == null) {
            return false;
        }

        Optional<Session> session = sessionRepository.findById(attendance.getSessionId());

        if (session.isEmpty()) {
            return false;
        }

        Optional<Section> section = sectionRepository.findById(
                session.get().getSectionId());

        return section.isPresent()
                && lecturer.getId().equals(section.get().getLecturerId());
    }

    // ------------------------------------------------------------------
    // Supporting documents (saved on the server's disk)
    // ------------------------------------------------------------------

    // PDF, JPG or PNG only. Returns the content type, or null if not allowed.
    private String contentTypeFor(String extension) {
        return switch (extension.toLowerCase()) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> null;
        };
    }

    // Folder name for a student, with any unusual characters removed.
    private Path studentFolder(String studentId) {
        return Paths.get(uploadDir, studentId.replaceAll("[^A-Za-z0-9_-]", "_"));
    }

    // Save the supporting document as uploads/appeals/<student>/<appeal>.<ext>.
    // Returns the saved path (used to delete it again if the appeal fails).
    private String uploadDocument(
            String studentId,
            String appealId,
            MultipartFile file) throws Exception {

        if (file.getSize() > 5 * 1024 * 1024) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Supporting document cannot exceed 5 MB.");
        }

        String filename = file.getOriginalFilename();

        if (filename == null || !filename.contains(".")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Only PDF, JPG and PNG documents are allowed.");
        }

        String extension = filename.substring(
                filename.lastIndexOf('.') + 1).toLowerCase();

        if (contentTypeFor(extension) == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Only PDF, JPG and PNG documents are allowed.");
        }

        Path folder = studentFolder(studentId);

        Files.createDirectories(folder);

        Path target = folder.resolve(appealId + "." + extension);

        Files.write(target, file.getBytes());

        return target.toString();
    }

    private void deleteDocument(String path) {
        try {
            Files.deleteIfExists(Paths.get(path));
        } catch (IOException ignored) {
        }
    }

    // Finds the saved file of an appeal, or null if there is none.
    private Path findDocumentFile(Appeal appeal) throws IOException {

        Path folder = studentFolder(appeal.getStudentId());

        if (!Files.isDirectory(folder)) {
            return null;
        }

        try (DirectoryStream<Path> files = Files.newDirectoryStream(
                folder, appeal.getAppealId() + ".*")) {

            for (Path file : files) {
                return file;
            }
        }

        return null;
    }

    // Returns the supporting document of an appeal (file bytes, content type
    // and a file name). Only the student who sent the appeal and the lecturer
    // of that class may open it.
    public Map<String, Object> getDocument(
            String authorization,
            String appealId) throws Exception {

        User user = authService.requireUser(authorization);

        Appeal appeal = appealRepository.findById(appealId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Appeal was not found."));

        boolean isOwner = user.getId().equals(appeal.getStudentId());

        boolean isLecturerOfClass =
                "lecturer".equalsIgnoreCase(user.getUserRole())
                        && lecturerTeachesAppeal(user, appeal);

        if (!isOwner && !isLecturerOfClass) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not allowed to open this document.");
        }

        Path file = findDocumentFile(appeal);

        if (file == null) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Supporting document was not found.");
        }

        String name = file.getFileName().toString();
        String extension = name.substring(name.lastIndexOf('.') + 1);

        Map<String, Object> result = new HashMap<>();

        result.put("bytes", Files.readAllBytes(file));
        result.put("contentType", contentTypeFor(extension));
        result.put("fileName", "supporting-document." + extension.toLowerCase());

        return result;
    }
}