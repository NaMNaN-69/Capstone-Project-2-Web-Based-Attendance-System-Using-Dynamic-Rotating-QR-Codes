package cp.demo.model;

import com.google.cloud.firestore.annotation.PropertyName;

public class Course {

    private String courseId;
    private String courseName;
    private String courseDescription;

    public Course() {
    }

    public Course(String courseId, String courseName,
                  String courseDescription) {
        this.courseId = courseId;
        this.courseName = courseName;
        this.courseDescription = courseDescription;
    }

    @PropertyName("course_id")
    public String getCourseId() {
        return courseId;
    }

    @PropertyName("course_id")
    public void setCourseId(String courseId) {
        this.courseId = courseId;
    }

    @PropertyName("course_name")
    public String getCourseName() {
        return courseName;
    }

    @PropertyName("course_name")
    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    @PropertyName("course_description")
    public String getCourseDescription() {
        return courseDescription;
    }

    @PropertyName("course_description")
    public void setCourseDescription(String courseDescription) {
        this.courseDescription = courseDescription;
    }
}