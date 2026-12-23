package cp.demo.service;

import cp.demo.model.QrToken;
import cp.demo.model.Session;
import cp.demo.repository.QrTokenRepository;
import cp.demo.repository.SessionRepository;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.client.j2se.MatrixToImageWriter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Everything about the rotating QR code of an attendance session: creating
 * and rotating the token, checking a scanned token, drawing the QR image, and
 * the timer that rotates tokens and closes sessions after 30 minutes.
 *
 * All database access goes through SessionRepository and QrTokenRepository.
 * Creating a session for a lecturer is in SessionService.
 */
@Service
public class QrTokenService {

        private static final long SESSION_DURATION_MS = 30L * 60L * 1000L;

        private static final long QR_ROTATION_INTERVAL_MS = 5500L;

        private final SessionRepository sessionRepository;
        private final QrTokenRepository qrTokenRepository;
        private final String publicBaseUrl;
        private final SecureRandom secureRandom = new SecureRandom();

        public QrTokenService(
                        SessionRepository sessionRepository,
                        QrTokenRepository qrTokenRepository,
                        @Value("${app.public-base-url:http://localhost:8080}") String publicBaseUrl) {

                this.sessionRepository = sessionRepository;
                this.qrTokenRepository = qrTokenRepository;
                this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        }

        // True once a session has been open for 30 minutes or more.
        public boolean hasExpired(Date startTime) {
                return System.currentTimeMillis() - startTime.getTime() >= SESSION_DURATION_MS;
        }

        // Generate a secure random QR token.
        private String generateToken() {

                byte[] randomBytes = new byte[32];

                secureRandom.nextBytes(randomBytes);

                return Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(randomBytes);
        }

        // Create the token of a session, or replace the current one.
        public void rotateToken(String sessionId) throws Exception {

                qrTokenRepository.save(sessionId, generateToken(), new Date());

                System.out.println("QR token rotated for session: " + sessionId);
        }

        // Blank the token so it can no longer be scanned.
        private void invalidateToken(String sessionId) throws Exception {
                qrTokenRepository.invalidate(sessionId);
        }

        // Close a session and invalidate its QR token. A session that is already
        // closed is left unchanged.
        public void closeSession(String sessionId) throws Exception {

                Optional<Session> session = sessionRepository.findById(sessionId);

                if (session.isEmpty()) {
                        throw new IllegalArgumentException("Session does not exist.");
                }

                if (!"open".equals(session.get().getSessionStatus())) {
                        return;
                }

                sessionRepository.markClosed(sessionId);

                invalidateToken(sessionId);

                System.out.println("Attendance session closed: " + sessionId);
        }

        // Runs on a timer: closes sessions that are 30 minutes old and rotates
        // the QR token of every other open session.
        @Scheduled(fixedRate = QR_ROTATION_INTERVAL_MS, initialDelay = QR_ROTATION_INTERVAL_MS)
        public void rotateActiveSessions() {

                try {
                        for (Session session : sessionRepository.findOpenSessions()) {

                                String sessionId = session.getSessionId();

                                try {
                                        Date startTime = session.getStartTime();

                                        if (startTime == null) {
                                                continue;
                                        }

                                        if (hasExpired(startTime)) {
                                                closeSession(sessionId);
                                        } else {
                                                rotateToken(sessionId);
                                        }

                                } catch (Exception e) {
                                        System.err.println(
                                                        "Could not process session " + sessionId);
                                        e.printStackTrace();
                                }
                        }

                } catch (Exception e) {
                        System.err.println("QR scheduler failed.");
                        e.printStackTrace();
                }
        }

        // Returns the current token of an open session. A session that has run
        // for 30 minutes is closed here as well, then rejected.
        public Map<String, Object> getCurrentQrData(String sessionId)
                        throws Exception {

                Session session = sessionRepository.findById(sessionId)
                                .filter(found -> "open".equals(found.getSessionStatus()))
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Session is closed or unavailable."));

                Date startTime = session.getStartTime();

                if (startTime == null || hasExpired(startTime)) {

                        closeSession(sessionId);

                        throw new IllegalArgumentException(
                                        "Attendance session has expired.");
                }

                QrToken tokenDocument = qrTokenRepository.findBySessionId(sessionId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "QR token not found."));

                String token = tokenDocument.getQrToken();

                if (token == null || token.isBlank()) {
                        throw new IllegalArgumentException("QR token is unavailable.");
                }

                Date generatedAt = tokenDocument.getGeneratedAt();

                Map<String, Object> result = new HashMap<>();

                result.put("sessionId", sessionId);
                result.put("token", token);
                result.put(
                                "generatedAt",
                                generatedAt == null
                                                ? null
                                                : generatedAt.toInstant().toString());

                return result;
        }

        // Compares the scanned token with the current one.
        public boolean validateQrToken(
                        String sessionId,
                        String submittedToken) throws Exception {

                if (sessionId == null ||
                                submittedToken == null ||
                                submittedToken.isBlank()) {
                        return false;
                }

                Map<String, Object> currentData = getCurrentQrData(sessionId);

                String currentToken = (String) currentData.get("token");

                return currentToken != null &&
                                MessageDigest.isEqual(
                                                currentToken.getBytes(StandardCharsets.UTF_8),
                                                submittedToken.getBytes(StandardCharsets.UTF_8));
        }

        // PNG image of the check-in link containing the current token.
        public byte[] generateQrImage(String sessionId) throws Exception {

                Map<String, Object> qrData = getCurrentQrData(sessionId);

                String token = (String) qrData.get("token");

                String checkInUrl = UriComponentsBuilder
                                .fromUriString(publicBaseUrl)
                                .path("/check-in.html")
                                .queryParam("sessionId", sessionId)
                                .queryParam("token", token)
                                .build()
                                .toUriString();

                Map<EncodeHintType, Object> hints = new HashMap<>();

                hints.put(EncodeHintType.MARGIN, 2);

                BitMatrix matrix = new MultiFormatWriter().encode(
                                checkInUrl,
                                BarcodeFormat.QR_CODE,
                                350,
                                350,
                                hints);

                ByteArrayOutputStream output = new ByteArrayOutputStream();

                MatrixToImageWriter.writeToStream(matrix, "PNG", output);

                return output.toByteArray();
        }
}