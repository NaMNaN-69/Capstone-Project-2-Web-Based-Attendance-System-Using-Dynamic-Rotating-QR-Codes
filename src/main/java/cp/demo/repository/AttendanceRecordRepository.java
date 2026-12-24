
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

    // Creates an attendance record with a generated ID when one is not provided.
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

    // Checks whether an attendance record exists for a student and session.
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

    // Retrieves the attendance status for a student in a particular session.
    public Optional<String> findStatusForStudentAndSession(
            String studentId,
            String sessionId) throws Exception {

        var result = db.collection("attendanceRecord")
                .whereEqualTo("student_id", studentId)
                .whereEqualTo("session_id", sessionId)
                .get()
                .get();

        List<QueryDocumentSnapshot> documents = result.getDocuments();

        // A student should have only one attendance record per session.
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

    // Checks whether the student's attendance status is Present.
    public boolean isPresentForStudentAndSession(
            String studentId,
            String sessionId) throws Exception {

        Optional<String> status = findStatusForStudentAndSession(studentId, sessionId);

        return status.isPresent()
                && "Present".equalsIgnoreCase(status.get());
    }

    // Checks whether attendance should count towards the student's attendance percentage.
    // Both Present and Excused statuses are counted.
    public boolean isCountedAsPresentForStudentAndSession(
            String studentId,
            String sessionId) throws Exception {

        Optional<String> status = findStatusForStudentAndSession(studentId, sessionId);

        return status.isPresent()
                && ("Present".equalsIgnoreCase(status.get())
                || "Excused".equalsIgnoreCase(status.get()));
    }

    // Updates an existing attendance record or creates one if it does not exist.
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

        // Prevent multiple records from being updated for the same student and session.
        if (documents.size() > 1) {
            throw new IllegalStateException(
                    "Multiple attendance records exist for this student and session.");
        }

        // Only Present records receive a check-in time.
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

    // Ensures that only the three supported attendance statuses are accepted.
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

    // Retrieves all attendance records belonging to a student.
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

                // Use the Firestore document ID when the model does not contain an ID.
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
