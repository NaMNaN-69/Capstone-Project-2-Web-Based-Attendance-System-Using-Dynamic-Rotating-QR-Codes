
package cp.demo.repository;

import com.google.cloud.firestore.Firestore;
import cp.demo.model.Session;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class SessionRepository {

    private static final String COLLECTION = "sessions";

    private final Firestore db;

    public SessionRepository(Firestore db) {
        this.db = db;
    }

    // Retrieves a session using its document ID.
    public Optional<Session> findById(String sessionId) throws Exception {
        var document = db.collection(COLLECTION)
                .document(sessionId)
                .get()
                .get();

        if (!document.exists()) {
            return Optional.empty();
        }

        return Optional.ofNullable(document.toObject(Session.class));
    }

    // Saves a session, replacing the document if it already exists.
    public void save(Session session) throws Exception {
        db.collection(COLLECTION)
                .document(session.getSessionId())
                .set(session)
                .get();
    }

    // Creates a new session document with the status "open".
    public void createOpenSession(
            String sessionId,
            String sectionId,
            String lecturerId,
            Date startTime) throws Exception {

        Map<String, Object> session = new HashMap<>();

        session.put("session_id", sessionId);
        session.put("section_id", sectionId);
        session.put("lecturer_id", lecturerId);
        session.put("start_time", startTime);
        session.put("session_status", "open");

        db.collection(COLLECTION)
                .document(sessionId)
                .create(session)
                .get();
    }

    // Marks a session as closed and records its end time.
    public void markClosed(String sessionId) throws Exception {
        db.collection(COLLECTION)
                .document(sessionId)
                .update(
                        "session_status", "closed",
                        "end_time", new Date())
                .get();
    }

    // Retrieves all sessions that are currently open.
    public List<Session> findOpenSessions() throws Exception {
        var documents = db.collection(COLLECTION)
                .whereEqualTo("session_status", "open")
                .get()
                .get();

        List<Session> sessions = new ArrayList<>();

        for (var document : documents) {
            Session session = document.toObject(Session.class);

            // Skip documents that cannot be converted into a Session object.
            if (session == null) {
                continue;
            }

            session.setSessionId(document.getId());
            sessions.add(session);
        }

        return sessions;
    }

    // Retrieves the ID of the open session belonging to a section, if one exists.
    public Optional<String> findActiveSessionId(String sectionId)
            throws Exception {

        var documents = db.collection(COLLECTION)
                .whereEqualTo("section_id", sectionId)
                .whereEqualTo("session_status", "open")
                .get()
                .get();

        if (documents.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(documents.getDocuments().get(0).getId());
    }

    // Retrieves all session IDs associated with a section, including closed sessions.
    public List<String> findSessionIdsBySectionId(String sectionId)
            throws Exception {

        var documents = db.collection(COLLECTION)
                .whereEqualTo("section_id", sectionId)
                .get()
                .get();

        List<String> sessionIds = new ArrayList<>();

        for (var document : documents) {
            String sessionId = document.getString("session_id");

            // Use the Firestore document ID when the session_id field is missing or blank.
            if (sessionId == null || sessionId.isBlank()) {
                sessionId = document.getId();
            }

            sessionIds.add(sessionId);
        }

        return sessionIds;
    }
}
