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

    // Dependencies used to authenticate users and retrieve or update
    // appeal, attendance, session, section and user records.
    private final AuthService authService;
    private final AppealRepository appealRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final SessionRepository sessionRepository;
    private final SectionRepository sectionRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;

    // Folder on the server's disk where supporting documents are saved.
    // This avoids requiring Firebase Storage for uploaded appeal documents.
    @Value("${app.appeals.upload-dir:uploads/appeals}")
    private String uploadDir;

    // Initialise the service dependencies through constructor injection.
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

        // Authenticate the requester and ensure the account has the student role.
        User student = authService.requireDashboardStudent(authorization);

        // Reject requests with a missing attendance record ID or appeal reason.
        if (attendanceRecordId == null
                || attendanceRecordId.isBlank()
                || appealReason == null
                || appealReason.isBlank()) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Attendance record and appeal reason are required.");
        }

        // Limit the appeal reason to prevent excessively long submissions.
        if (appealReason.trim().length() > 2000) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Appeal reason cannot exceed 2000 characters.");
        }

        // Retrieve the attendance record using the authenticated student's ID.
        // This ensures that a student cannot submit an appeal for another student's record.
        AttendanceRecord attendance = findAttendance(
                student.getId(), attendanceRecordId);

        // Only records belonging to the student with an Absent status can be appealed.
        if (attendance == null
                || !"Absent".equalsIgnoreCase(
                        attendance.getAttendanceStatus())) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "You can only appeal your own Absent attendance record.");
        }

        // Retrieve the session and section linked to the attendance record.
        // These checks also ensure the related records exist before creating the appeal.
        Session session = sessionRepository
                .findById(attendance.getSessionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Session was not found."));

        sectionRepository.findById(session.getSectionId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Section was not found."));

        // Prevent duplicate appeals by checking whether this student
        // has already submitted an appeal for the same attendance session.
        if (appealRepository.hasAppealForStudentAndSession(
                student.getId(), attendance.getSessionId())) {

            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "You have already submitted an appeal for this session.");
        }

        // Create a new appeal with a unique ID and an initial Pending status.
        Appeal appeal = new Appeal();
        appeal.setAppealId(UUID.randomUUID().toString());
        appeal.setAttendanceRecordId(attendanceRecordId);
        appeal.setStudentId(student.getId());
        appeal.setAppealReason(appealReason.trim());
        appeal.setAppealStatus("Pending");
        appeal.setSubmittedAt(new Date());

        String uploadedPath = null;

        // Supporting documents are optional.
        // Upload the file only when the student has attached a document.
        if (supportingDocument != null
                && !supportingDocument.isEmpty()) {

            uploadedPath = uploadDocument(
                    student.getId(),
                    appeal.getAppealId(),
                    supportingDocument);

            // Firestore stores the document endpoint rather than the file itself.
            // The actual file is retrieved through getDocument(), which checks
            // whether the requester is authorised to access it.
            appeal.setDocumentUrl(
                    "/api/appeals/" + appeal.getAppealId() + "/document");
        }

        try {
            // Save the appeal details after the supporting document is uploaded.
            appealRepository.create(appeal);
        } catch (Exception e) {
            // If saving the appeal fails, delete the uploaded file
            // to avoid leaving an unlinked document on the server.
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

        // Authenticate the student and retrieve only appeals associated with their ID.
        User student = authService.requireDashboardStudent(authorization);

        return buildResponses(
                appealRepository.findByStudentId(student.getId()));
    }

    // Lecturer views appeals belonging to their assigned sections.
    public List<Map<String, Object>> getLecturerAppeals(
            String authorization) throws Exception {

        // Only authenticated lecturers can access the lecturer appeal list.
        User lecturer = authService.requireLecturer(authorization);

        List<Appeal> result = new ArrayList<>();

        // Check each appeal to include only those belonging to sections
        // taught by the currently authenticated lecturer.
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

        // Verify that the requester is an authenticated lecturer.
        User lecturer = authService.requireLecturer(authorization);

        // Accept only the two supported review decisions.
        if (!"Approved".equalsIgnoreCase(decision)
                && !"Rejected".equalsIgnoreCase(decision)) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Decision must be Approved or Rejected.");
        }

        // Retrieve the appeal being reviewed.
        Appeal appeal = appealRepository.findById(appealId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Appeal was not found."));

        // Retrieve the attendance record linked to the appeal.
        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        if (attendance == null) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Attendance record was not found.");
        }

        // Follow the attendance record to its session and section
        // to identify which lecturer is responsible for the class.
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

        // Compare the lecturer's ID with the section's assigned lecturer ID.
        // This prevents lecturers from reviewing appeals outside their assigned sections.
        if (!lecturer.getId().equals(section.getLecturerId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not assigned to this class.");
        }

        // Store the review decision and the ID of the lecturer who reviewed it.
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

        // Retrieve the student's attendance records, then locate the record
        // with the requested ID. Returning null means no matching record exists.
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

        // Convert each appeal into a map containing the fields
        // required by the frontend.
        for (Appeal appeal : appeals) {
            responses.add(buildResponse(appeal));
        }

        // Sort appeals by submission date, with the newest appeal first.
        responses.sort((a, b) -> {
            Date first = (Date) a.get("submittedAt");
            Date second = (Date) b.get("submittedAt");

            // Place records with missing dates after records with valid dates.
            if (first == null)
                return second == null ? 0 : 1;
            if (second == null)
                return -1;

            return second.compareTo(first);
        });

        return responses;
    }

    // Convert an individual appeal into the response data used by the frontend.
    private Map<String, Object> buildResponse(
            Appeal appeal) throws Exception {

        Map<String, Object> response = new HashMap<>();

        // Retrieve the student's name for display alongside the appeal.
        User student = userRepository.findById(appeal.getStudentId())
                .orElse(null);

        // Retrieve the related attendance record to identify its class section.
        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        // Use a default value if the related section information is unavailable.
        String sectionName = "Section";

        if (attendance != null) {
            Optional<Session> session = sessionRepository.findById(attendance.getSessionId());

            if (session.isPresent()) {
                Optional<Section> section = sectionRepository.findById(
                        session.get().getSectionId());

                if (section.isPresent()) {
                    Section sectionData = section.get();

                    // Combine the course ID and group number to form
                    // the section label displayed in the appeal list.
                    // Default values are used when either field is missing.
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

        // Add the appeal, student, class and review information to the response.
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

        // Find the attendance record associated with the appeal.
        AttendanceRecord attendance = findAttendance(
                appeal.getStudentId(),
                appeal.getAttendanceRecordId());

        if (attendance == null) {
            return false;
        }

        // Use the attendance record's session ID to find the class session.
        Optional<Session> session = sessionRepository.findById(attendance.getSessionId());

        if (session.isEmpty()) {
            return false;
        }

        // Retrieve the section linked to the session.
        Optional<Section> section = sectionRepository.findById(
                session.get().getSectionId());

        // Return true only if the section exists and its assigned lecturer
        // matches the lecturer requesting access.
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

    // Create a separate folder for each student.
    // Unusual characters are replaced to prevent unsafe folder names.
    private Path studentFolder(String studentId) {
        return Paths.get(uploadDir, studentId.replaceAll("[^A-Za-z0-9_-]", "_"));
    }

    // Save the supporting document as uploads/appeals/<student>/<appeal>.<ext>.
    // Returns the saved path so the file can be deleted if the appeal fails.
    private String uploadDocument(
            String studentId,
            String appealId,
            MultipartFile file) throws Exception {

        // Reject files larger than 5 MB.
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Supporting document cannot exceed 5 MB.");
        }

        String filename = file.getOriginalFilename();

        // Require a filename with an extension before checking its file type.
        if (filename == null || !filename.contains(".")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Only PDF, JPG and PNG documents are allowed.");
        }

        // Extract the file extension and convert it to lowercase
        // so that uppercase extensions are also recognised.
        String extension = filename.substring(
                filename.lastIndexOf('.') + 1).toLowerCase();

        // Allow only PDF, JPG and PNG file extensions.
        if (contentTypeFor(extension) == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Only PDF, JPG and PNG documents are allowed.");
        }

        // Create the student's upload folder if it does not already exist.
        Path folder = studentFolder(studentId);

        Files.createDirectories(folder);

        // Use the appeal ID as the saved filename to avoid relying
        // on the original filename supplied by the user.
        Path target = folder.resolve(appealId + "." + extension);

        // Write the uploaded file to the server's local storage.
        Files.write(target, file.getBytes());

        return target.toString();
    }

    // Delete an uploaded document if saving the appeal fails.
    private void deleteDocument(String path) {
        try {
            Files.deleteIfExists(Paths.get(path));
        } catch (IOException ignored) {
        }
    }

    // Finds the saved file of an appeal, or null if there is none.
    private Path findDocumentFile(Appeal appeal) throws IOException {

        // Locate the folder belonging to the student who submitted the appeal.
        Path folder = studentFolder(appeal.getStudentId());

        if (!Files.isDirectory(folder)) {
            return null;
        }

        // Search for a file beginning with the appeal ID.
        // The extension may differ depending on the uploaded file type.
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

        // Authenticate the requester before checking document permissions.
        User user = authService.requireUser(authorization);

        // Retrieve the appeal to identify its owner and related class.
        Appeal appeal = appealRepository.findById(appealId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Appeal was not found."));

        // Check whether the requester is the student who submitted the appeal.
        boolean isOwner = user.getId().equals(appeal.getStudentId());

        // Alternatively, allow access if the requester is a lecturer
        // assigned to the section associated with this appeal.
        boolean isLecturerOfClass =
                "lecturer".equalsIgnoreCase(user.getUserRole())
                        && lecturerTeachesAppeal(user, appeal);

        // Deny access if the requester is neither the appeal owner
        // nor the lecturer responsible for the class.
        if (!isOwner && !isLecturerOfClass) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You are not allowed to open this document.");
        }

        // Locate the actual file on the server after authorisation succeeds.
        Path file = findDocumentFile(appeal);

        if (file == null) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Supporting document was not found.");
        }

        // Determine the file extension to identify its content type.
        String name = file.getFileName().toString();
        String extension = name.substring(name.lastIndexOf('.') + 1);

        Map<String, Object> result = new HashMap<>();

        // Return the file bytes and metadata for the controller
        // to send to the authorised requester.
        result.put("bytes", Files.readAllBytes(file));
        result.put("contentType", contentTypeFor(extension));
        result.put("fileName", "supporting-document." + extension.toLowerCase());

        return result;
    }
}