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

/**
 * All Firestore access for the "sessions" collection.
 */
@Repository
public class SessionRepository {

    private static final String COLLECTION = "sessions";

    private final Firestore db;

    public SessionRepository(Firestore db) {
        this.db = db;
    }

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

    public void save(Session session) throws Exception {
        db.collection(COLLECTION)
                .document(session.getSessionId())
                .set(session)
                .get();
    }

    // Creates a new session document with the status "open".
    // Fails if a session with the same id already exists.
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

    // Marks a session as closed and records when it ended.
    public void markClosed(String sessionId) throws Exception {
        db.collection(COLLECTION)
                .document(sessionId)
                .update(
                        "session_status", "closed",
                        "end_time", new Date())
                .get();
    }

    // Returns every session whose status is "open". The session id is always
    // the Firestore document id, which is the key used everywhere else.
    public List<Session> findOpenSessions() throws Exception {
        var documents = db.collection(COLLECTION)
                .whereEqualTo("session_status", "open")
                .get()
                .get();

        List<Session> sessions = new ArrayList<>();

        for (var document : documents) {
            Session session = document.toObject(Session.class);

            if (session == null) {
                continue;
            }

            session.setSessionId(document.getId());
            sessions.add(session);
        }

        return sessions;
    }

    // Returns the id of the open session for a section, if there is one.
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

    // Returns the id of every session (open or closed) held for a section.
    // The session_id field is used when present, otherwise the document id.
    public List<String> findSessionIdsBySectionId(String sectionId)
            throws Exception {

        var documents = db.collection(COLLECTION)
                .whereEqualTo("section_id", sectionId)
                .get()
                .get();

        List<String> sessionIds = new ArrayList<>();

        for (var document : documents) {
            String sessionId = document.getString("session_id");

            if (sessionId == null || sessionId.isBlank()) {
                sessionId = document.getId();
            }

            sessionIds.add(sessionId);
        }

        return sessionIds;
    }
}