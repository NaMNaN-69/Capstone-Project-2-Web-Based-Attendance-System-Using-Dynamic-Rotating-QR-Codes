
package cp.demo.repository;

import cp.demo.model.User;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;

import org.springframework.stereotype.Repository;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

@Repository
public class UserRepository {

        private final Firestore db;

        private static final String COLLECTION = "users";

        public UserRepository(Firestore db) {
                this.db = db;
        }

        // Convert a Firestore document into a User object.
        private User convertToUser(DocumentSnapshot document) {
                return new User(
                                document.getId(),
                                document.getString("email"),
                                document.getString("full_name"),
                                document.getString("user_role"),
                                document.getString("webauthn_user_handle"));
        }

        // 1. Find a user using their Sunway ID.
        public Optional<User> findById(String studentId)
                        throws ExecutionException, InterruptedException {

                DocumentSnapshot document = db.collection(COLLECTION)
                                .document(studentId)
                                .get()
                                .get();

                if (!document.exists()) {
                        return Optional.empty();
                }

                return Optional.of(convertToUser(document));
        }

        // 2. Find a user using their email address.
        public Optional<User> findByEmail(String email)
                        throws ExecutionException, InterruptedException {

                QuerySnapshot results = db.collection(COLLECTION)
                                .whereEqualTo("email", email)
                                .limit(1)
                                .get()
                                .get();

                if (results.isEmpty()) {
                        return Optional.empty();
                }

                return Optional.of(convertToUser(
                                results.getDocuments().get(0)));
        }

        // 3. Retrieve all users.
        public List<Map<String, Object>> findAll()
                        throws ExecutionException, InterruptedException {

                QuerySnapshot results = db.collection(COLLECTION)
                                .get()
                                .get();

                return results.getDocuments()
                                .stream()
                                .map(document -> {
                                        Map<String, Object> user = new HashMap<>(document.getData());

                                        user.put("student_id", document.getId());

                                        return user;
                                })
                                .toList();
        }

        // 4. Create a new user.
        public void createUser(
                        String studentId,
                        String email,
                        String fullName,
                        String userRole)
                        throws ExecutionException, InterruptedException {

                Map<String, Object> user = new HashMap<>();

                user.put("email", email);
                user.put("full_name", fullName);
                user.put("user_role", userRole);
                user.put("webauthn_credential_id", "");
                user.put("webauthn_public_key", "");
                user.put("webauthn_user_handle", "");
                user.put("webauthn_signature_count", 0L);

                db.collection(COLLECTION)
                                .document(studentId)
                                .create(user)
                                .get();
        }

        // 5. Update a user's basic information.
        public void updateUser(
                        String studentId,
                        String email,
                        String fullName,
                        String userRole)
                        throws ExecutionException, InterruptedException {

                Map<String, Object> updates = new HashMap<>();

                updates.put("email", email);
                updates.put("full_name", fullName);
                updates.put("user_role", userRole);

                db.collection(COLLECTION)
                                .document(studentId)
                                .update(updates)
                                .get();
        }

        // 6. Retrieve or create a WebAuthn user handle.
        public String getOrCreateUserHandle(String studentId)
                        throws ExecutionException, InterruptedException {

                DocumentSnapshot document = db.collection(COLLECTION)
                                .document(studentId)
                                .get()
                                .get();

                if (!document.exists()) {
                        throw new IllegalArgumentException("User does not exist.");
                }

                String handle = document.getString("webauthn_user_handle");

                if (handle != null && !handle.isBlank()) {
                        return handle;
                }

                byte[] randomBytes = new byte[32];
                new SecureRandom().nextBytes(randomBytes);

                String newHandle = Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(randomBytes);

                db.collection(COLLECTION)
                                .document(studentId)
                                .update("webauthn_user_handle", newHandle)
                                .get();

                return newHandle;
        }

        // 7. Delete a user.
        public void deleteUser(String studentId)
                        throws ExecutionException, InterruptedException {

                db.collection(COLLECTION)
                                .document(studentId)
                                .delete()
                                .get();
        }
}
