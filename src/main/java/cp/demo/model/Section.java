package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;

public class Section {

    private String sectionId;
    private String classType;
    private String courseId;
    private String groupNumber;
    private String lecturerId;
    private String semester;

    public Section() {
    }

    public Section(String sectionId, String classType,
                   String courseId, String groupNumber,
                   String lecturerId, String semester) {

        this.sectionId = sectionId;
        this.classType = classType;
        this.courseId = courseId;
        this.groupNumber = groupNumber;
        this.lecturerId = lecturerId;
        this.semester = semester;
    }

    @PropertyName("section_id")
    public String getSectionId() {
        return sectionId;
    }

    @PropertyName("section_id")
    public void setSectionId(String sectionId) {
        this.sectionId = sectionId;
    }

    @PropertyName("class_type")
    public String getClassType() {
        return classType;
    }

    @PropertyName("class_type")
    public void setClassType(String classType) {
        this.classType = classType;
    }

    @PropertyName("course_id")
    public String getCourseId() {
        return courseId;
    }

    @PropertyName("course_id")
    public void setCourseId(String courseId) {
        this.courseId = courseId;
    }

    @PropertyName("group_number")
    public String getGroupNumber() {
        return groupNumber;
    }

    @PropertyName("group_number")
    public void setGroupNumber(String groupNumber) {
        this.groupNumber = groupNumber;
    }

    @PropertyName("lecturer_id")
    public String getLecturerId() {
        return lecturerId;
    }

    @PropertyName("lecturer_id")
    public void setLecturerId(String lecturerId) {
        this.lecturerId = lecturerId;
    }

    @PropertyName("semester")
    public String getSemester() {
        return semester;
    }

    @PropertyName("semester")
    public void setSemester(String semester) {
        this.semester = semester;
    }
}