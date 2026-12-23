// student-checkin.js — the student's "Check In" tab: opens the camera and scans the lecturer's QR code.

import { $ } from "./utils.js"; // getElementById shortcut

let qrReaderControls = null; // handle returned by the QR library so we can stop the camera later

export function initCheckin() { // attaches the Start/Stop camera button behaviour
    $("startCameraButton").addEventListener("click", startCamera); // Start button -> startCamera()

    $("stopCameraButton").addEventListener("click", () => { // Stop button
        stopCamera(); // turn the camera off
        $("cameraMessage").textContent = "Camera stopped."; // tell the student
    });
}

export function stopCamera() { // turns the camera off and resets the buttons (also used when logging out)
    if (qrReaderControls) { // the camera is running
        qrReaderControls.stop(); // stop scanning + release the camera
        qrReaderControls = null; // forget the handle
    }

    const video = $("cameraPreview"); // the <video> preview

    video.srcObject = null; // detach the camera stream
    video.hidden = true; // hide the preview

    $("startCameraButton").disabled = false; // Start can be pressed again
    $("stopCameraButton").disabled = true; // Stop is useless now
}

async function startCamera() { // loads the QR library, starts the camera and begins scanning
    const video = $("cameraPreview"); // video preview element
    const message = $("cameraMessage"); // status text under the camera

    try {
        const { BrowserQRCodeReader } = await import( // load the QR scanner library only when needed
            "https://cdn.jsdelivr.net/npm/@zxing/browser@0.1.5/+esm" // library URL
        );

        const reader = new BrowserQRCodeReader(); // create the scanner

        message.textContent = "Starting camera..."; // feedback

        qrReaderControls = await reader.decodeFromVideoDevice( // start the default camera and scan frames
            undefined, // undefined = use the default camera
            video, // show the camera in this <video>
            result => { // called whenever a frame is scanned
                if (result) { // a QR code was actually found
                    handleScan(result.getText(), message); // process the QR text
                }
            }
        );

        video.hidden = false; // show the preview now that the camera works

        $("startCameraButton").disabled = true; // can't start twice
        $("stopCameraButton").disabled = false; // allow stopping

        message.textContent = // instruction for the student
            "Camera is active. Point it at the lecturer's QR code.";

    } catch (error) { // permission denied / no camera / no HTTPS
        console.error("Camera error:", error); // log for debugging

        message.textContent = // friendly error
            "Unable to start camera. Check camera permission and HTTPS connection.";
    }
}

function handleScan(scannedValue, message) { // checks the scanned QR is a safe link, then opens it (continues check-in flow)
    message.textContent = "QR code detected. Opening check-in..."; // feedback

    stopCamera(); // stop scanning so it doesn't trigger again

    try {
        const scannedUrl = new URL(scannedValue); // parse the QR text as a URL (throws if it isn't one)

        if ( // only allow safe links
            scannedUrl.protocol === "https:" || // secure sites
            scannedUrl.hostname === "localhost" // or local testing
        ) {
            window.location.href = scannedUrl.href; // go to the check-in page from the QR
        } else { // http:// or other weird protocol
            message.textContent = // reject it
                "The scanned QR code is not a valid attendance link.";
        }

    } catch { // the QR text wasn't a URL at all
        message.textContent = // reject it
            "The scanned QR code is not a valid attendance link.";
    }
}