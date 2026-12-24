
package cp.demo.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class CourseRepository {

    private final Firestore db;

    public CourseRepository(Firestore db) {
        this.db = db;
    }

    // Retrieves the course name, returning empty if the course or its name is unavailable.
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

        // Reject missing or blank course names.
        if (courseName == null || courseName.isBlank()) {
            return Optional.empty();
        }

        return Optional.of(courseName);
    }
}
