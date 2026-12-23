package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;

public class Enrollment {

    private String enrollmentId;
    private String sectionId;
    private String studentId;

    public Enrollment() {
    }

    public Enrollment(String enrollmentId, String sectionId,
                      String studentId) {
        this.enrollmentId = enrollmentId;
        this.sectionId = sectionId;
        this.studentId = studentId;
    }

    @PropertyName("enrollment_id")
    public String getEnrollmentId() {
        return enrollmentId;
    }

    @PropertyName("enrollment_id")
    public void setEnrollmentId(String enrollmentId) {
        this.enrollmentId = enrollmentId;
    }

    @PropertyName("section_id")
    public String getSectionId() {
        return sectionId;
    }

    @PropertyName("section_id")
    public void setSectionId(String sectionId) {
        this.sectionId = sectionId;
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