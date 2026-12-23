package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;

import java.util.Date;

public class Session {

    private String sessionId;
    private String sectionId;

    // REFACTOR NOTE: added so SessionService can check who owns a session
    // using the Session model instead of reading raw Firestore fields.
    private String lecturerId;

    private Date startTime;

    // When the session was closed (field end_time). Null while it is open.
    private Date endTime;
    private String sessionStatus;

    public Session() {
    }

    public Session(
            String sessionId,
            String sectionId,
            Date startTime,
            String sessionStatus) {

        this.sessionId = sessionId;
        this.sectionId = sectionId;
        this.startTime = startTime;
        this.sessionStatus = sessionStatus;
    }

    @PropertyName("session_id")
    public String getSessionId() {
        return sessionId;
    }

    @PropertyName("session_id")
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    @PropertyName("section_id")
    public String getSectionId() {
        return sectionId;
    }

    @PropertyName("section_id")
    public void setSectionId(String sectionId) {
        this.sectionId = sectionId;
    }

    @PropertyName("lecturer_id")
    public String getLecturerId() {
        return lecturerId;
    }

    @PropertyName("lecturer_id")
    public void setLecturerId(String lecturerId) {
        this.lecturerId = lecturerId;
    }

    @PropertyName("start_time")
    public Date getStartTime() {
        return startTime;
    }

    @PropertyName("start_time")
    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    @PropertyName("end_time")
    public Date getEndTime() {
        return endTime;
    }

    @PropertyName("end_time")
    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }

    @PropertyName("session_status")
    public String getSessionStatus() {
        return sessionStatus;
    }

    @PropertyName("session_status")
    public void setSessionStatus(String sessionStatus) {
        this.sessionStatus = sessionStatus;
    }
}