package cp.demo.controller;

import cp.demo.service.QrTokenService;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/qr")
public class QrCodeController {

    private final QrTokenService qrTokenService;

    public QrCodeController(QrTokenService qrTokenService) {
        this.qrTokenService = qrTokenService;
    }

    @GetMapping(
            value = "/{sessionId}",
            produces = MediaType.IMAGE_PNG_VALUE
    )
    public ResponseEntity<byte[]> getQrImage(
            @PathVariable String sessionId) {

        try {
            byte[] image =
                    qrTokenService.generateQrImage(sessionId);

            return ResponseEntity.ok()
                    .header(
                            HttpHeaders.CACHE_CONTROL,
                            "no-store, no-cache, must-revalidate, max-age=0"
                    )
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .header(HttpHeaders.EXPIRES, "0")
                    .contentType(MediaType.IMAGE_PNG)
                    .body(image);

        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping(
            value = "/{sessionId}/current",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<?> getCurrentQrData(
            @PathVariable String sessionId) {

        try {
            return ResponseEntity.ok()
                    .header(
                            HttpHeaders.CACHE_CONTROL,
                            "no-store, no-cache, must-revalidate"
                    )
                    .body(
                            qrTokenService.getCurrentQrData(sessionId)
                    );

        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }
}