package cp.demo.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import com.google.cloud.firestore.Firestore;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.FileInputStream;
import java.io.IOException;

@Configuration
public class FirebaseConfig {

    @Value("${app.firebase.storage-bucket:}")
    private String storageBucket;

    @Bean
    public Firestore firestore() throws IOException {

        // Initialize Firebase only if it has not already been initialized.
        if (FirebaseApp.getApps().isEmpty()) {

            // Read the service account key path from the environment variable.
            String credentialsPath =
                    System.getenv("GOOGLE_APPLICATION_CREDENTIALS");

            if (credentialsPath == null || credentialsPath.isBlank()) {
                throw new IllegalStateException(
                        "GOOGLE_APPLICATION_CREDENTIALS is not configured."
                );
            }

            try (FileInputStream serviceAccount =
                    new FileInputStream(credentialsPath)) {

                FirebaseOptions.Builder optionsBuilder =
                        FirebaseOptions.builder()
                                .setCredentials(
                                        GoogleCredentials.fromStream(serviceAccount));

                // Set the storage bucket only when a value is configured.
                if (storageBucket != null && !storageBucket.isBlank()) {
                    optionsBuilder.setStorageBucket(storageBucket);
                }

                FirebaseOptions options = optionsBuilder.build();

                FirebaseApp.initializeApp(options);
            }
        }

        return FirestoreClient.getFirestore();
    }
}