package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;

import java.util.Date;

public class PendingCheckin {

    private String pendingCheckinId;
    private Date createdAt;
    private String sessionId;
    private String studentId;
    private String uniqueStudentToken;

    public PendingCheckin() {
    }

    public PendingCheckin(
            Date createdAt,
            String sessionId,
            String studentId,
            String uniqueStudentToken) {

        this.createdAt = createdAt;
        this.sessionId = sessionId;
        this.studentId = studentId;
        this.uniqueStudentToken = uniqueStudentToken;
    }

    public String getPendingCheckinId() {
        return pendingCheckinId;
    }

    public void setPendingCheckinId(String pendingCheckinId) {
        this.pendingCheckinId = pendingCheckinId;
    }

    @PropertyName("created_at")
    public Date getCreatedAt() {
        return createdAt;
    }

    @PropertyName("created_at")
    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    @PropertyName("session_id")
    public String getSessionId() {
        return sessionId;
    }

    @PropertyName("session_id")
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    @PropertyName("student_id")
    public String getStudentId() {
        return studentId;
    }

    @PropertyName("student_id")
    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    @PropertyName("unique_student_token")
    public String getUniqueStudentToken() {
        return uniqueStudentToken;
    }

    @PropertyName("unique_student_token")
    public void setUniqueStudentToken(String uniqueStudentToken) {
        this.uniqueStudentToken = uniqueStudentToken;
    }
}