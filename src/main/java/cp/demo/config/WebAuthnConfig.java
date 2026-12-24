
package cp.demo.config;

import cp.demo.repository.FirebaseCredentialRepository;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.data.RelyingPartyIdentity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
public class WebAuthnConfig {

    @Value("${app.webauthn.rp-id:localhost}")
    private String rpId;

    @Value("${app.webauthn.origin:http://localhost:8080}")
    private String origin;

    @Bean
    public RelyingParty relyingParty(
            FirebaseCredentialRepository credentialRepository) {

        // Define the application's identity for WebAuthn authentication.
        RelyingPartyIdentity rpIdentity =
                RelyingPartyIdentity.builder()
                        .id(rpId)
                        .name("Sunway Attendance System")
                        .build();

        return RelyingParty.builder()
                .identity(rpIdentity)
                .credentialRepository(credentialRepository)
                // Only accept requests from the configured origin.
                .origins(Set.of(origin))
                .build();
    }
}
