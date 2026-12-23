
package cp.demo.repository;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import cp.demo.model.AttendanceRecord;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AttendanceRecordRepository {

        private final Firestore db;

        public AttendanceRecordRepository(Firestore db) {
                this.db = db;
        }

        public void create(AttendanceRecord record) throws Exception {

                if (record.getAttendanceRecordId() == null
                                || record.getAttendanceRecordId().isBlank()) {

                        record.setAttendanceRecordId(UUID.randomUUID().toString());
                }

                db.collection("attendanceRecord")
                                .document(record.getAttendanceRecordId())
                                .set(record)
                                .get();
        }

        public boolean existsForStudentAndSession(
                        String studentId,
                        String sessionId) throws Exception {

                var result = db.collection("attendanceRecord")
                                .whereEqualTo("student_id", studentId)
                                .whereEqualTo("session_id", sessionId)
                                .limit(1)
                                .get()
                                .get();

                return !result.isEmpty();
        }

        public Optional<String> findStatusForStudentAndSession(
                        String studentId,
                        String sessionId) throws Exception {

                var result = db.collection("attendanceRecord")
                                .whereEqualTo("student_id", studentId)
                                .whereEqualTo("session_id", sessionId)
                                .get()
                                .get();

                List<QueryDocumentSnapshot> documents = result.getDocuments();

                if (documents.size() > 1) {
                        throw new IllegalStateException(
                                        "Multiple attendance records exist for this student and session.");
                }

                if (documents.isEmpty()) {
                        return Optional.empty();
                }

                return Optional.ofNullable(
                                documents.get(0).getString("attendance_status"));
        }

        public boolean isPresentForStudentAndSession(
                        String studentId,
                        String sessionId) throws Exception {

                Optional<String> status = findStatusForStudentAndSession(studentId, sessionId);

                return status.isPresent()
                                && "Present".equalsIgnoreCase(status.get());
        }

        public boolean isCountedAsPresentForStudentAndSession(
                        String studentId,
                        String sessionId) throws Exception {

                Optional<String> status = findStatusForStudentAndSession(studentId, sessionId);

                return status.isPresent()
                                && ("Present".equalsIgnoreCase(status.get())
                                                || "Excused".equalsIgnoreCase(status.get()));
        }

        // Shared update method for live sessions and recent sessions.
        public void updateStatus(
                        String studentId,
                        String sessionId,
                        String status) throws Exception {

                String normalisedStatus = normaliseStatus(status);

                var result = db.collection("attendanceRecord")
                                .whereEqualTo("student_id", studentId)
                                .whereEqualTo("session_id", sessionId)
                                .get()
                                .get();

                List<QueryDocumentSnapshot> documents = result.getDocuments();

                if (documents.size() > 1) {
                        throw new IllegalStateException(
                                        "Multiple attendance records exist for this student and session.");
                }

                Date checkInTime = "Present".equals(normalisedStatus)
                                ? new Date()
                                : null;

                // Create a record if the initial Absent record does not exist.
                if (documents.isEmpty()) {

                        AttendanceRecord record = new AttendanceRecord();

                        record.setStudentId(studentId);
                        record.setSessionId(sessionId);
                        record.setAttendanceStatus(normalisedStatus);
                        record.setCheckInTime(checkInTime);

                        create(record);
                        return;
                }

                // Update the existing record.
                documents.get(0).getReference()
                                .update(
                                                "attendance_status", normalisedStatus,
                                                "check_in_time", checkInTime)
                                .get();
        }

        // Keeps status validation in one place.
        private String normaliseStatus(String status) {

                if (status == null) {
                        throw new IllegalArgumentException(
                                        "Attendance status is required.");
                }

                if ("Present".equalsIgnoreCase(status)) {
                        return "Present";
                }

                if ("Absent".equalsIgnoreCase(status)) {
                        return "Absent";
                }

                if ("Excused".equalsIgnoreCase(status)) {
                        return "Excused";
                }

                throw new IllegalArgumentException(
                                "Attendance status must be Present, Absent or Excused.");
        }

        public List<AttendanceRecord> findByStudentId(
                        String studentId) throws Exception {

                var result = db.collection("attendanceRecord")
                                .whereEqualTo("student_id", studentId)
                                .get()
                                .get();

                List<AttendanceRecord> records = new ArrayList<>();

                for (QueryDocumentSnapshot document : result.getDocuments()) {

                        AttendanceRecord record = document.toObject(AttendanceRecord.class);

                        if (record != null) {

                                if (record.getAttendanceRecordId() == null
                                                || record.getAttendanceRecordId().isBlank()) {

                                        record.setAttendanceRecordId(document.getId());
                                }

                                records.add(record);
                        }
                }

                return records;
        }

}
