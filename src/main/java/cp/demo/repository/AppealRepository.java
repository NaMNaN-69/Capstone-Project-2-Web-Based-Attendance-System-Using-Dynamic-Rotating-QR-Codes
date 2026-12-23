
package cp.demo.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;

import cp.demo.model.Appeal;

import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

@Repository
public class AppealRepository {

    private final Firestore db;

    public AppealRepository(Firestore db) {
        this.db = db;
    }

    public void create(Appeal appeal) throws Exception {
        db.collection("appeals")
                .document(appeal.getAppealId())
                .set(appeal)
                .get();
    }

    public Optional<Appeal> findById(String appealId)
            throws Exception {

        var document = db.collection("appeals")
                .document(appealId)
                .get()
                .get();

        if (!document.exists()) {
            return Optional.empty();
        }

        Appeal appeal = document.toObject(Appeal.class);

        if (appeal != null) {
            appeal.setAppealId(document.getId());
        }

        return Optional.ofNullable(appeal);
    }

    public List<Appeal> findByStudentId(String studentId)
            throws Exception {

        var documents = db.collection("appeals")
                .whereEqualTo("student_id", studentId)
                .get()
                .get()
                .getDocuments();

        List<Appeal> appeals = new ArrayList<>();

        for (QueryDocumentSnapshot document : documents) {
            Appeal appeal = document.toObject(Appeal.class);

            if (appeal != null) {
                appeal.setAppealId(document.getId());
                appeals.add(appeal);
            }
        }

        return appeals;
    }

    public List<Appeal> findAll() throws Exception {

        var documents = db.collection("appeals")
                .get()
                .get()
                .getDocuments();

        List<Appeal> appeals = new ArrayList<>();

        for (QueryDocumentSnapshot document : documents) {
            Appeal appeal = document.toObject(Appeal.class);

            if (appeal != null) {
                appeal.setAppealId(document.getId());
                appeals.add(appeal);
            }
        }

        return appeals;
    }

    public boolean hasPendingAppeal(String attendanceRecordId)
            throws Exception {

        var result = db.collection("appeals")
                .whereEqualTo("attendance_record_id", attendanceRecordId)
                .whereEqualTo("appeal_status", "Pending")
                .limit(1)
                .get()
                .get();

        return !result.isEmpty();
    }

    // Update the appeal and attendance record together.
    public void review(
            String appealId,
            String decision,
            String lecturerId) throws Exception {

        try {
            db.runTransaction(transaction -> {

                var appealRef = db.collection("appeals")
                        .document(appealId);

                DocumentSnapshot appealDoc =
                        transaction.get(appealRef).get();

                if (!appealDoc.exists()) {
                    throw new IllegalStateException(
                            "Appeal was not found.");
                }

                String status = appealDoc.getString("appeal_status");
                String attendanceId =
                        appealDoc.getString("attendance_record_id");

                if (!"Pending".equalsIgnoreCase(status)) {
                    throw new IllegalStateException(
                            "This appeal has already been reviewed.");
                }

                if (attendanceId == null || attendanceId.isBlank()) {
                    throw new IllegalStateException(
                            "Attendance record was not found.");
                }

                var attendanceRef = db.collection("attendanceRecord")
                        .document(attendanceId);

                DocumentSnapshot attendanceDoc =
                        transaction.get(attendanceRef).get();

                if (!attendanceDoc.exists()) {
                    throw new IllegalStateException(
                            "Attendance record was not found.");
                }

                // Check the attendance belongs to the appeal's student.
                if (!appealDoc.getString("student_id").equals(
                        attendanceDoc.getString("student_id"))) {

                    throw new IllegalStateException(
                            "Attendance record does not match this appeal.");
                }

                // All reads happen before writes.
                if ("Approved".equals(decision)
                        && !"Absent".equalsIgnoreCase(
                                attendanceDoc.getString("attendance_status"))) {

                    throw new IllegalStateException(
                            "Only Absent attendance can be approved.");
                }

                transaction.update(
                        appealRef,
                        "appeal_status", decision,
                        "reviewed_at", new Date(),
                        "reviewed_by", lecturerId);

                if ("Approved".equals(decision)) {
                    transaction.update(
                            attendanceRef,
                            "attendance_status", "Excused",
                            "check_in_time", null);
                }

                return null;

            }).get();

        } catch (ExecutionException e) {

            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }

            throw e;
        }
    }

public boolean hasAppealForStudentAndSession(
        String studentId,
        String sessionId) throws Exception {

    var appeals = db.collection("appeals")
            .whereEqualTo("student_id", studentId)
            .get()
            .get();

    for (var appeal : appeals.getDocuments()) {

        String attendanceRecordId =
                appeal.getString("attendance_record_id");

        if (attendanceRecordId == null) {
            continue;
        }

        var record = db.collection("attendanceRecord")
                .document(attendanceRecordId)
                .get()
                .get();

        if (record.exists()
                && sessionId.equals(record.getString("session_id"))) {
            return true;
        }
    }

    return false;
}

}
