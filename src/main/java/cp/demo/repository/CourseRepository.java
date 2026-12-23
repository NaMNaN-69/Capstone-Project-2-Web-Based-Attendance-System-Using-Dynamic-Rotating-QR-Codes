package cp.demo.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * REFACTOR NOTE (new class)
 *
 * StudentAttendanceController used to read the "courses" collection
 * directly. Database access belongs in a repository, so it now lives here.
 */
@Repository
public class CourseRepository {

    private final Firestore db;

    public CourseRepository(Firestore db) {
        this.db = db;
    }

    // Returns the stored course name, or empty if the course does not exist
    // or its name is missing or blank.
    public Optional<String> findCourseNameById(String courseId)
            throws Exception {

        DocumentSnapshot document = db.collection("courses")
                .document(courseId)
                .get()
                .get();

        if (!document.exists()) {
            return Optional.empty();
        }

        String courseName = document.getString("course_name");

        if (courseName == null || courseName.isBlank()) {
            return Optional.empty();
        }

        return Optional.of(courseName);
    }
}