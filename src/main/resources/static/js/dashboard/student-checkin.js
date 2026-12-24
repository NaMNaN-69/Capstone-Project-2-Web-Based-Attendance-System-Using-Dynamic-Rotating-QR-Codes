// Handles QR scanning through the student's device camera.

import { $ } from "./utils.js";

let qrReaderControls = null; // Stores the QR scanner controls so the camera can be stopped.

export function initCheckin() {
    $("startCameraButton").addEventListener("click", startCamera);

    $("stopCameraButton").addEventListener("click", () => {
        stopCamera();
        $("cameraMessage").textContent = "Camera stopped.";
    });
}

export function stopCamera() {
    if (qrReaderControls) {
        qrReaderControls.stop();
        qrReaderControls = null;
    }

    const video = $("cameraPreview");

    video.srcObject = null;
    video.hidden = true;

    $("startCameraButton").disabled = false;
    $("stopCameraButton").disabled = true;
}

async function startCamera() {
    const video = $("cameraPreview");
    const message = $("cameraMessage");

    try {
        const { BrowserQRCodeReader } = await import(
            "https://cdn.jsdelivr.net/npm/@zxing/browser@0.1.5/+esm"
        );

        const reader = new BrowserQRCodeReader();

        message.textContent = "Starting camera...";

        qrReaderControls = await reader.decodeFromVideoDevice(
            undefined,
            video,
            result => {
                if (result) {
                    handleScan(result.getText(), message);
                }
            }
        );

        video.hidden = false;

        $("startCameraButton").disabled = true;
        $("stopCameraButton").disabled = false;

        message.textContent =
            "Camera is active. Point it at the lecturer's QR code.";

    } catch (error) {
        console.error("Camera error:", error);

        message.textContent =
            "Unable to start camera. Check camera permission and HTTPS connection.";
    }
}

function handleScan(scannedValue, message) {
    message.textContent = "QR code detected. Opening check-in...";

    stopCamera();

    try {
        const scannedUrl = new URL(scannedValue);

        if (
            scannedUrl.protocol === "https:" ||
            scannedUrl.hostname === "localhost"
        ) {
            window.location.href = scannedUrl.href;
        } else {
            message.textContent =
                "The scanned QR code is not a valid attendance link.";
        }

    } catch {
        message.textContent =
            "The scanned QR code is not a valid attendance link.";
    }
}