package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;
import java.util.Date;

public class Appeal {

    private String appealId;
    private String attendanceRecordId;
    private String studentId;
    private String appealReason;
    private String appealStatus;
    private Date submittedAt;
    private Date reviewedAt;
    private String reviewedBy;
    private String documentUrl;

    public Appeal() {
    }

    @PropertyName("appeal_id")
    public String getAppealId() {
        return appealId;
    }

    @PropertyName("appeal_id")
    public void setAppealId(String appealId) {
        this.appealId = appealId;
    }

    @PropertyName("attendance_record_id")
    public String getAttendanceRecordId() {
        return attendanceRecordId;
    }

    @PropertyName("attendance_record_id")
    public void setAttendanceRecordId(String attendanceRecordId) {
        this.attendanceRecordId = attendanceRecordId;
    }

    @PropertyName("student_id")
    public String getStudentId() {
        return studentId;
    }

    @PropertyName("student_id")
    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    @PropertyName("appeal_reason")
    public String getAppealReason() {
        return appealReason;
    }

    @PropertyName("appeal_reason")
    public void setAppealReason(String appealReason) {
        this.appealReason = appealReason;
    }

    @PropertyName("appeal_status")
    public String getAppealStatus() {
        return appealStatus;
    }

    @PropertyName("appeal_status")
    public void setAppealStatus(String appealStatus) {
        this.appealStatus = appealStatus;
    }

    @PropertyName("submitted_at")
    public Date getSubmittedAt() {
        return submittedAt;
    }

    @PropertyName("submitted_at")
    public void setSubmittedAt(Date submittedAt) {
        this.submittedAt = submittedAt;
    }

    @PropertyName("reviewed_at")
    public Date getReviewedAt() {
        return reviewedAt;
    }

    @PropertyName("reviewed_at")
    public void setReviewedAt(Date reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    @PropertyName("reviewed_by")
    public String getReviewedBy() {
        return reviewedBy;
    }

    @PropertyName("reviewed_by")
    public void setReviewedBy(String reviewedBy) {
        this.reviewedBy = reviewedBy;
    }

    @PropertyName("document_url")
    public String getDocumentUrl() {
        return documentUrl;
    }

    @PropertyName("document_url")
    public void setDocumentUrl(String documentUrl) {
        this.documentUrl = documentUrl;
    }
}