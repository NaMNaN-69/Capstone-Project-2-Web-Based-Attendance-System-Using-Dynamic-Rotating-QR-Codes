
package cp.demo.repository;

import com.google.cloud.firestore.Firestore;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashSet;
import java.util.Set;

@Repository
public class EnrollmentRepository {

    private final Firestore db;

    public EnrollmentRepository(Firestore db) {
        this.db = db;
    }

    public boolean isEnrolled(
            String studentId,
            String sectionId) throws Exception {

        var result = db.collection("enrollments")
                .whereEqualTo("student_id", studentId)
                .whereEqualTo("section_id", sectionId)
                .limit(1)
                .get()
                .get();

        return !result.isEmpty();
    }

    public Set<String> findSectionIdsByStudentId(
            String studentId) throws Exception {

        var enrollments = db.collection("enrollments")
                .whereEqualTo("student_id", studentId)
                .get()
                .get();

        Set<String> sectionIds = new LinkedHashSet<>();

        for (var enrollment : enrollments) {
            String sectionId = enrollment.getString("section_id");

            if (sectionId != null && !sectionId.isBlank()) {
                sectionIds.add(sectionId);
            }
        }

        return sectionIds;
    }

    public Set<String> findStudentIdsBySectionId(
            String sectionId) throws Exception {

        var enrollments = db.collection("enrollments")
                .whereEqualTo("section_id", sectionId)
                .get()
                .get();

        Set<String> studentIds = new LinkedHashSet<>();

        for (var enrollment : enrollments) {
            String studentId = enrollment.getString("student_id");

            if (studentId != null && !studentId.isBlank()) {
                studentIds.add(studentId);
            }
        }

        return studentIds;
    }
}
