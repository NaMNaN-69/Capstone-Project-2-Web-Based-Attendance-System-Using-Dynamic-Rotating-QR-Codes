
package cp.demo.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import cp.demo.model.PendingCheckin;

import org.springframework.stereotype.Repository;
import com.google.cloud.firestore.FieldValue;

import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PendingCheckinRepository {

    // Change this only if your actual Firestore collection
    // is named pending_checkins instead.
    private static final String COLLECTION = "pendingCheckins";

    private final Firestore db;
    private static final int MAX_FAILED_ATTEMPTS = 3;

    public PendingCheckinRepository(Firestore db) {
        this.db = db;
    }

    public String save(PendingCheckin pending) throws Exception {

        String id = UUID.randomUUID().toString();

        Map<String, Object> data = Map.of(
                "created_at", pending.getCreatedAt(),
                "session_id", pending.getSessionId(),
                "student_id", pending.getStudentId(),
                "unique_student_token",
                pending.getUniqueStudentToken());

        db.collection(COLLECTION)
                .document(id)
                .set(data)
                .get();

        return id;
    }

    public Optional<PendingCheckin> findById(String id)
            throws Exception {

        DocumentSnapshot document = db.collection(COLLECTION)
                .document(id)
                .get()
                .get();

        if (!document.exists()) {
            return Optional.empty();
        }

        PendingCheckin pending = new PendingCheckin();

        pending.setPendingCheckinId(document.getId());
        pending.setCreatedAt(document.getDate("created_at"));
        pending.setSessionId(document.getString("session_id"));
        pending.setStudentId(document.getString("student_id"));
        pending.setUniqueStudentToken(
                document.getString("unique_student_token"));

        return Optional.of(pending);
    }

    public void deleteById(String id) throws Exception {

        db.collection(COLLECTION)
                .document(id)
                .delete()
                .get();
    }

    public void deleteByStudentAndSession(
            String studentId,
            String sessionId) throws Exception {

        var result = db.collection(COLLECTION)
                .whereEqualTo("student_id", studentId)
                .whereEqualTo("session_id", sessionId)
                .get()
                .get();

        for (var document : result.getDocuments()) {
            document.getReference().delete().get();
        }
    }

    public void deleteExpired(Date expiryTime) throws Exception {

        var expired = db.collection(COLLECTION)
                .whereLessThan("created_at", expiryTime)
                .get()
                .get();

        for (DocumentSnapshot document : expired.getDocuments()) {
            document.getReference().delete().get();
        }
    }

    public long incrementFailedAttempts(String id) throws Exception {
        var ref = db.collection(COLLECTION).document(id);
        ref.update("failed_attempts", FieldValue.increment(1)).get();
        Long count = ref.get().get().getLong("failed_attempts");
        return count == null ? 0 : count;
    }

}
