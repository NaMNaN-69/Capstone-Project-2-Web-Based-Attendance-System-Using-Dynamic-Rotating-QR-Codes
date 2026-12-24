package cp.demo.config;

import cp.demo.repository.FirebaseCredentialRepository;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.data.RelyingPartyIdentity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
public class WebAuthnConfig {

    @Bean
    public RelyingParty relyingParty(
            FirebaseCredentialRepository credentialRepository) {

        // Define the application's identity for WebAuthn authentication.
        RelyingPartyIdentity rpIdentity =
                RelyingPartyIdentity.builder()
                        .id("unmanned-balancing-sprung.ngrok-free.dev")
                        .name("Sunway Attendance System")
                        .build();

        return RelyingParty.builder()
                .identity(rpIdentity)
                .credentialRepository(credentialRepository)
                // Only accept WebAuthn requests from the configured HTTPS origin.
                .origins(Set.of(
                        "https://unmanned-balancing-sprung.ngrok-free.dev"
                ))
                .build();
    }
}