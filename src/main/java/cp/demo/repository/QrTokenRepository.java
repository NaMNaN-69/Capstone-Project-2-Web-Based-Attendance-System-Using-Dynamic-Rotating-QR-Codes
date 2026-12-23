package cp.demo.repository;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import cp.demo.model.QrToken;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * All Firestore access for the "qrTokens" collection.
 * Each session has exactly one token document, and the document id is the
 * session id.
 */
@Repository
public class QrTokenRepository {

    private static final String COLLECTION = "qrTokens";

    private final Firestore db;

    public QrTokenRepository(Firestore db) {
        this.db = db;
    }

    private DocumentReference reference(String sessionId) {
        return db.collection(COLLECTION).document(sessionId);
    }

    public Optional<QrToken> findBySessionId(String sessionId)
            throws Exception {

        var document = reference(sessionId).get().get();

        if (!document.exists()) {
            return Optional.empty();
        }

        return Optional.ofNullable(document.toObject(QrToken.class));
    }

    // Creates the token document or replaces the current token.
    public void save(String sessionId, String token, Date generatedAt)
            throws Exception {

        Map<String, Object> data = new HashMap<>();

        data.put("token_id", sessionId);
        data.put("session_id", sessionId);
        data.put("qr_token", token);
        data.put("generated_at", generatedAt);

        reference(sessionId).set(data).get();
    }

    // Blanks the token so it can no longer be used. Does nothing when the
    // session has no token document.
    public void invalidate(String sessionId) throws Exception {
        DocumentReference reference = reference(sessionId);

        if (reference.get().get().exists()) {
            reference.update(
                    "qr_token", "",
                    "generated_at", new Date()).get();
        }
    }
}