package cp.demo.repository;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;

import com.yubico.webauthn.CredentialRepository;
import com.yubico.webauthn.RegisteredCredential;
import com.yubico.webauthn.RegistrationResult;

import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor;
import com.yubico.webauthn.data.exception.Base64UrlException;

import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
public class FirebaseCredentialRepository implements CredentialRepository {

    private final Firestore db;
    private static final String USERS = "users";

    public FirebaseCredentialRepository(Firestore db) {
        this.db = db;
    }

    private ByteArray decodeBase64Url(String value) {
        try {
            return ByteArray.fromBase64Url(value);
        } catch (Base64UrlException e) {
            throw new IllegalArgumentException(
                    "Invalid Base64URL data stored in Firestore.", e);
        }
    }

    private Optional<DocumentSnapshot> findUser(String sunwayId) {
        try {
            DocumentSnapshot user = db.collection(USERS)
                    .document(sunwayId)
                    .get()
                    .get();

            return user.exists()
                    ? Optional.of(user)
                    : Optional.empty();

        } catch (Exception e) {
            throw new IllegalStateException("Unable to find user.", e);
        }
    }

    @Override
    public Set<PublicKeyCredentialDescriptor> getCredentialIdsForUsername(
            String username) {

        Set<PublicKeyCredentialDescriptor> result = new HashSet<>();
        Optional<DocumentSnapshot> user = findUser(username);

        if (user.isEmpty()) {
            return result;
        }

        String credentialId = user.get().getString("webauthn_credential_id");

        if (credentialId != null && !credentialId.isBlank()) {
            result.add(
                    PublicKeyCredentialDescriptor.builder()
                            .id(decodeBase64Url(credentialId))
                            .build());
        }

        return result;
    }

    @Override
    public Optional<ByteArray> getUserHandleForUsername(String username) {
        Optional<DocumentSnapshot> user = findUser(username);

        if (user.isEmpty()) {
            return Optional.empty();
        }

        String handle = user.get().getString("webauthn_user_handle");

        if (handle == null || handle.isBlank()) {
            return Optional.empty();
        }

        return Optional.of(decodeBase64Url(handle));
    }

    @Override
    public Optional<String> getUsernameForUserHandle(ByteArray userHandle) {
        try {
            QuerySnapshot results = db.collection(USERS)
                    .whereEqualTo(
                            "webauthn_user_handle",
                            userHandle.getBase64Url())
                    .limit(1)
                    .get()
                    .get();

            if (results.isEmpty()) {
                return Optional.empty();
            }

            return Optional.of(results.getDocuments().get(0).getId());

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to retrieve username.", e);
        }
    }

    @Override
    public Optional<RegisteredCredential> lookup(
            ByteArray credentialId,
            ByteArray userHandle) {

        try {
            QuerySnapshot results = db.collection(USERS)
                    .whereEqualTo(
                            "webauthn_credential_id",
                            credentialId.getBase64Url())
                    .limit(1)
                    .get()
                    .get();

            if (results.isEmpty()) {
                return Optional.empty();
            }

            DocumentSnapshot user = results.getDocuments().get(0);

            String storedHandle = user.getString("webauthn_user_handle");

            if (storedHandle == null ||
                    !userHandle.getBase64Url().equals(storedHandle)) {
                return Optional.empty();
            }

            return Optional.of(buildCredential(user));

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to retrieve WebAuthn credential.", e);
        }
    }

    @Override
    public Set<RegisteredCredential> lookupAll(ByteArray credentialId) {
        Set<RegisteredCredential> result = new HashSet<>();

        try {
            QuerySnapshot results = db.collection(USERS)
                    .whereEqualTo(
                            "webauthn_credential_id",
                            credentialId.getBase64Url())
                    .get()
                    .get();

            for (DocumentSnapshot user : results.getDocuments()) {
                result.add(buildCredential(user));
            }

            return result;

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to check existing credentials.", e);
        }
    }

    private RegisteredCredential buildCredential(DocumentSnapshot user) {
        String credentialId = user.getString("webauthn_credential_id");

        String publicKey = user.getString("webauthn_public_key");

        String userHandle = user.getString("webauthn_user_handle");

        Long counter = user.getLong("webauthn_signature_count");

        if (credentialId == null || publicKey == null ||
                userHandle == null) {
            throw new IllegalStateException(
                    "Incomplete WebAuthn credential information.");
        }

        return RegisteredCredential.builder()
                .credentialId(decodeBase64Url(credentialId))
                .userHandle(decodeBase64Url(userHandle))
                .publicKeyCose(decodeBase64Url(publicKey))
                .signatureCount(counter == null ? 0 : counter)
                .build();
    }

    public void saveCredential(
            String sunwayId,
            ByteArray userHandle,
            RegistrationResult result) {

        try {
            DocumentReference userRef = db.collection(USERS).document(sunwayId);

            // Atomic check-and-save: never overwrite an existing credential.
            db.runTransaction(transaction -> {
                DocumentSnapshot user = transaction.get(userRef).get();

                if (!user.exists()) {
                    throw new IllegalStateException(
                            "Student account does not exist.");
                }

                String existingCredential = user.getString("webauthn_credential_id");

                if (existingCredential != null &&
                        !existingCredential.isBlank()) {
                    throw new IllegalStateException(
                            "This account already has a registered passkey. Contact your lecturer to reset it.");
                }

                transaction.update(
                        userRef,
                        "webauthn_credential_id",
                        result.getKeyId().getId().getBase64Url(),
                        "webauthn_public_key",
                        result.getPublicKeyCose().getBase64Url(),
                        "webauthn_user_handle",
                        userHandle.getBase64Url(),
                        "webauthn_signature_count",
                        result.getSignatureCount());

                return null;
            }).get();

        } catch (Exception e) {
            if (e.getCause() instanceof IllegalStateException) {
                throw (IllegalStateException) e.getCause();
            }

            throw new IllegalStateException(
                    "Unable to save WebAuthn credential.", e);
        }
    }

    public void updateSignatureCount(String sunwayId, long newCount) {
        try {
            db.collection(USERS)
                    .document(sunwayId)
                    .update("webauthn_signature_count", newCount)
                    .get();

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to update signature count.", e);
        }
    }

        // --------------------------------------------------
        // PASSKEY RESET REQUESTS
        // A student asks for a reset, and a lecturer approves it. The request
        // is stored on the student's own user document, so no new collection
        // is needed.
        // --------------------------------------------------

        // True when the student has asked for a passkey reset that has not
        // been approved yet.
        public boolean isResetRequested(String sunwayId) {
                return findUser(sunwayId)
                                .map(user -> Boolean.TRUE.equals(
                                                user.getBoolean("passkey_reset_requested")))
                                .orElse(false);
        }

        // Marks that the student has asked for a passkey reset.
        public void requestReset(String sunwayId) {
                try {
                        db.collection(USERS)
                                        .document(sunwayId)
                                        .update(
                                                        "passkey_reset_requested", true,
                                                        "passkey_reset_requested_at", new Date())
                                        .get();

                } catch (Exception e) {
                        throw new IllegalStateException(
                                        "Unable to save the reset request.", e);
                }
        }

        // Every student with an open reset request, with the time they asked.
        public Map<String, Date> findResetRequests() {
                try {
                        QuerySnapshot results = db.collection(USERS)
                                        .whereEqualTo("passkey_reset_requested", true)
                                        .get()
                                        .get();

                        Map<String, Date> requests = new LinkedHashMap<>();

                        for (DocumentSnapshot user : results.getDocuments()) {
                                requests.put(
                                                user.getId(),
                                                user.getDate("passkey_reset_requested_at"));
                        }

                        return requests;

                } catch (Exception e) {
                        throw new IllegalStateException(
                                        "Unable to load reset requests.", e);
                }
        }

        // Deletes the student's passkey and closes the reset request, so the
        // student can register a new passkey.
        public void resetCredential(String sunwayId) {
                try {
                        db.collection(USERS)
                                        .document(sunwayId)
                                        .update(
                                                        "webauthn_credential_id", FieldValue.delete(),
                                                        "webauthn_public_key", FieldValue.delete(),
                                                        "webauthn_user_handle", FieldValue.delete(),
                                                        "webauthn_signature_count", FieldValue.delete(),
                                                        "passkey_reset_requested", FieldValue.delete(),
                                                        "passkey_reset_requested_at", FieldValue.delete())
                                        .get();

                } catch (Exception e) {
                        throw new IllegalStateException(
                                        "Unable to reset the passkey.", e);
                }
        }
}