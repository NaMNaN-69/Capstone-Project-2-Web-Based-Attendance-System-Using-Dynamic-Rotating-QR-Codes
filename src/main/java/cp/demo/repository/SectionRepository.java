
package cp.demo.repository;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import cp.demo.model.Section;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class SectionRepository {

    private final Firestore db;

    public SectionRepository(Firestore db) {
        this.db = db;
    }

    // Retrieves a section using its document ID.
    public Optional<Section> findById(String sectionId) throws Exception {
        var document = db.collection("sections")
                .document(sectionId)
                .get()
                .get();

        if (!document.exists()) {
            return Optional.empty();
        }

        Section section = document.toObject(Section.class);

        // Assign the Firestore document ID to the model.
        if (section != null) {
            section.setSectionId(document.getId());
        }

        return Optional.ofNullable(section);
    }

    // Retrieves all sections assigned to a lecturer.
    public List<Section> findByLecturerId(String lecturerId)
            throws Exception {

        var documents = db.collection("sections")
                .whereEqualTo("lecturer_id", lecturerId)
                .get()
                .get()
                .getDocuments();

        List<Section> sections = new ArrayList<>();

        for (QueryDocumentSnapshot document : documents) {
            Section section = document.toObject(Section.class);

            if (section != null) {
                section.setSectionId(document.getId());
                sections.add(section);
            }
        }

        return sections;
    }
}
