package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;
import java.util.Date;

public class AttendanceRecord {

    private String attendanceRecordId;
    private String attendanceStatus;
    private Date checkInTime;
    private String sessionId;
    private String studentId;

    public AttendanceRecord() {
    }

    public AttendanceRecord(String attendanceRecordId,
            String attendanceStatus,
            Date checkInTime,
            String sessionId,
            String studentId) {

        this.attendanceRecordId = attendanceRecordId;
        this.attendanceStatus = attendanceStatus;
        this.checkInTime = checkInTime;
        this.sessionId = sessionId;
        this.studentId = studentId;
    }

    @PropertyName("attendance_record_id")
    public String getAttendanceRecordId() {
        return attendanceRecordId;
    }

    @PropertyName("attendance_record_id")
    public void setAttendanceRecordId(String attendanceRecordId) {
        this.attendanceRecordId = attendanceRecordId;
    }

    @PropertyName("attendance_status")
    public String getAttendanceStatus() {
        return attendanceStatus;
    }

    @PropertyName("attendance_status")
    public void setAttendanceStatus(String attendanceStatus) {
        this.attendanceStatus = attendanceStatus;
    }

    @PropertyName("check_in_time")
    public Date getCheckInTime() {
        return checkInTime;
    }

    @PropertyName("check_in_time")
    public void setCheckInTime(Date checkInTime) {
        this.checkInTime = checkInTime;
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
}