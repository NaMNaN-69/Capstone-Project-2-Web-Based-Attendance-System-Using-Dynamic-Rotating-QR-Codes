package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;
import java.util.Date;

public class QrToken {

    private String tokenId;
    private String sessionId;
    private String qrToken;
    private Date generatedAt;

    public QrToken() {
    }

    public QrToken(String tokenId, String sessionId,
                   String qrToken, Date generatedAt) {
        this.tokenId = tokenId;
        this.sessionId = sessionId;
        this.qrToken = qrToken;
        this.generatedAt = generatedAt;
    }

    @PropertyName("token_id")
    public String getTokenId() {
        return tokenId;
    }

    @PropertyName("token_id")
    public void setTokenId(String tokenId) {
        this.tokenId = tokenId;
    }

    @PropertyName("session_id")
    public String getSessionId() {
        return sessionId;
    }

    @PropertyName("session_id")
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    @PropertyName("qr_token")
    public String getQrToken() {
        return qrToken;
    }

    @PropertyName("qr_token")
    public void setQrToken(String qrToken) {
        this.qrToken = qrToken;
    }

    @PropertyName("generated_at")
    public Date getGeneratedAt() {
        return generatedAt;
    }

    @PropertyName("generated_at")
    public void setGeneratedAt(Date generatedAt) {
        this.generatedAt = generatedAt;
    }
}