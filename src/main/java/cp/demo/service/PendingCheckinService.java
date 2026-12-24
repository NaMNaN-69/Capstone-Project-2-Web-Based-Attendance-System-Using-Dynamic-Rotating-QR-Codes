package cp.demo.service;

import cp.demo.model.PendingCheckin;
import cp.demo.model.Session;
import cp.demo.repository.AttendanceRecordRepository;
import cp.demo.repository.EnrollmentRepository;
import cp.demo.repository.PendingCheckinRepository;
import cp.demo.repository.SessionRepository;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class PendingCheckinService {

        private static final long PENDING_DURATION_MS = 30_000L;

        private final QrTokenService qrTokenService;
        private final EnrollmentRepository enrollmentRepository;
        private final PendingCheckinRepository pendingRepository;
        private final SessionRepository sessionRepository;
        private final AttendanceRecordRepository attendanceRecordRepository;

        private final SecureRandom secureRandom = new SecureRandom();

        public PendingCheckinService(
                        QrTokenService qrTokenService,
                        EnrollmentRepository enrollmentRepository,
                        PendingCheckinRepository pendingRepository,
                        SessionRepository sessionRepository,
                        AttendanceRecordRepository attendanceRecordRepository) {

                this.qrTokenService = qrTokenService;
                this.enrollmentRepository = enrollmentRepository;
                this.pendingRepository = pendingRepository;
                this.sessionRepository = sessionRepository;
                this.attendanceRecordRepository = attendanceRecordRepository;
        }

        // Generates a random token to identify a pending check-in securely.
        private String generateUniqueToken() {

                byte[] bytes = new byte[32];
                secureRandom.nextBytes(bytes);

                return Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(bytes);
        }

        // Validates the scanned QR code and creates a pending check-in for the enrolled student.
        public String createPendingCheckin(
                        String sessionId,
                        String submittedToken,
                        String studentId) throws Exception {

                // Reject the request if the submitted QR token is no longer the current valid token.
                if (!qrTokenService.validateQrToken(
                                sessionId,
                                submittedToken)) {

                        throw new SecurityException(
                                        "QR code is invalid or has expired. Please scan again.");
                }

                Session session = sessionRepository.findById(sessionId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Attendance session does not exist."));

                // A valid QR token cannot be used to check in after the lecturer closes the session.
                if (!"open".equalsIgnoreCase(session.getSessionStatus())) {
                        throw new IllegalArgumentException(
                                        "This attendance session is no longer open.");
                }

                String sectionId = session.getSectionId();

                if (sectionId == null || sectionId.isBlank()) {
                        throw new IllegalStateException(
                                        "Session section information is missing.");
                }

                // Confirm that the student belongs to the section linked to this session.
                if (!enrollmentRepository.isEnrolled(studentId, sectionId)) {
                        throw new SecurityException(
                                        "You are not enrolled in this class.");
                }

                // Check the student's existing attendance status before creating another pending request.
                Optional<String> existingStatus = attendanceRecordRepository.findStatusForStudentAndSession(
                                studentId,
                                sessionId);

                if (existingStatus.isPresent()) {

                        String status = existingStatus.get();

                        if ("Present".equalsIgnoreCase(status)) {
                                throw new IllegalStateException(
                                                "Attendance has already been recorded.");
                        }

                        if ("Excused".equalsIgnoreCase(status)) {
                                throw new IllegalStateException(
                                                "Your attendance is already marked as excused.");
                        }

                        if (!"Absent".equalsIgnoreCase(status)) {
                                throw new IllegalStateException(
                                                "Your attendance record has an invalid status.");
                        }
                }

                // An existing Absent record is allowed.
                // Remove an older pending request before creating a new one.
                pendingRepository.deleteByStudentAndSession(
                                studentId,
                                sessionId);

                PendingCheckin pending = new PendingCheckin(
                                new Date(),
                                sessionId,
                                studentId,
                                generateUniqueToken());

                return pendingRepository.save(pending);
        }

        // Retrieves a pending check-in only when it belongs to the student and has not expired.
        public PendingCheckin requireOwnedPending(
                        String pendingId,
                        String studentId) throws Exception {

                PendingCheckin pending = pendingRepository
                                .findById(pendingId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Pending check-in does not exist."));

                // Prevent one student from using another student's pending check-in ID.
                if (!studentId.equals(pending.getStudentId())) {
                        throw new SecurityException(
                                        "This pending check-in belongs to another student.");
                }

                Date createdAt = pending.getCreatedAt();

                // Compare the creation time with the current time to enforce the 30-second validity period.
                if (createdAt == null ||
                                System.currentTimeMillis() - createdAt.getTime() >= PENDING_DURATION_MS) {

                        // Delete the expired record so it cannot be used again.
                        pendingRepository.deleteById(pendingId);

                        throw new IllegalStateException(
                                        "Pending check-in has expired. Please scan again.");
                }

                return pending;
        }

        // Returns the pending check-in information and the remaining time available to complete verification.
        public Map<String, Object> getPendingDetails(
                        String pendingId,
                        String studentId) throws Exception {

                PendingCheckin pending = requireOwnedPending(pendingId, studentId);

                Session session = sessionRepository
                                .findById(pending.getSessionId())
                                .orElseThrow(() -> new IllegalStateException(
                                                "The attendance session no longer exists."));

                // A pending check-in is no longer usable once its attendance session has closed.
                if (!"open".equalsIgnoreCase(session.getSessionStatus())) {
                        pendingRepository.deleteById(pendingId);

                        throw new IllegalStateException(
                                        "The attendance session has closed.");
                }

                long elapsed = System.currentTimeMillis()
                                - pending.getCreatedAt().getTime();

                // Round the remaining milliseconds up to seconds for the countdown shown to the student.
                long remaining = Math.max(
                                0,
                                (PENDING_DURATION_MS - elapsed + 999) / 1000);

                Map<String, Object> result = new HashMap<>();

                result.put("pendingId", pendingId);
                result.put("sessionId", pending.getSessionId());
                result.put("expiresIn", remaining);

                return result;
        }

        // Completes the pending check-in after the student's WebAuthn verification succeeds.
        public void completePendingCheckin(
                        String pendingId,
                        String studentId) throws Exception {

                PendingCheckin pending = requireOwnedPending(pendingId, studentId);

                Session session = sessionRepository
                                .findById(pending.getSessionId())
                                .orElseThrow(() -> new IllegalStateException(
                                                "The attendance session no longer exists."));

                // Do not record attendance if the lecturer has already closed the session.
                if (!"open".equalsIgnoreCase(session.getSessionStatus())) {
                        pendingRepository.deleteById(pendingId);

                        throw new IllegalStateException(
                                        "The attendance session has closed.");
                }

                // Only called after successful WebAuthn verification.
                // Updates the existing Absent record to Present.
                attendanceRecordRepository.updateStatus(
                                studentId,
                                pending.getSessionId(),
                                "Present");

                // Remove the pending record after attendance has been successfully recorded.
                pendingRepository.deleteById(pendingId);
        }

        // Periodically removes pending check-ins that have passed their 30-second validity period.
        @Scheduled(fixedRate = 30000)
        public void cleanExpiredPendingCheckins() {

                try {
                        long expiryTime = System.currentTimeMillis() - PENDING_DURATION_MS;

                        // The repository deletes records created before the calculated expiry time.
                        pendingRepository.deleteExpired(
                                        new Date(expiryTime));

                } catch (Exception e) {
                        System.err.println(
                                        "Pending check-in cleanup failed.");
                        e.printStackTrace();
                }
        }

        // Records a failed passkey verification and removes the pending check-in after three failures.
        public void recordFailedAttempt(String pendingId) throws Exception {

                long attempts = pendingRepository.incrementFailedAttempts(pendingId);

                if (attempts >= 3) {

                        pendingRepository.deleteById(pendingId);

                        throw new IllegalStateException(
                                        "Too many failed attempts. Please scan the QR code again.");
                }
        }
}