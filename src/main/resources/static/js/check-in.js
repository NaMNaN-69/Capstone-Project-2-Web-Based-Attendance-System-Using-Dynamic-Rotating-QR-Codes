import { auth } from "./firebase.js";
import { onAuthStateChanged } from
    "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

// Get the session ID and QR token from the scanned QR code URL.
const params = new URLSearchParams(window.location.search);

const sessionId = params.get("sessionId");
const qrToken = params.get("token");

// Get the element used to display the check-in status.
const scanMessage = document.getElementById("scanMessage");

let scanStarted = false;

// DISPLAY STATUS MESSAGE

// Update the message shown while the attendance scan is processed.
function showMessage(message) {
    scanMessage.textContent = message;
}

// SUBMIT ATTENDANCE SCAN

// Send the scanned session ID and QR token to the backend for validation.
async function submitAttendanceScan(user) {

    if (scanStarted) {
        return;
    }

    scanStarted = true;

    try {
        if (!sessionId || !qrToken) {
            throw new Error(
                "Invalid QR code. Please scan the lecturer's QR code again."
            );
        }

        showMessage("Validating your attendance...");

        const firebaseToken = await user.getIdToken();

        const response = await fetch(
            "/api/attendance/scan",
            {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    "Content-Type": "application/json",
                    Authorization: `Bearer ${firebaseToken}`
                },
                body: JSON.stringify({
                    sessionId: sessionId,
                    token: qrToken
                })
            }
        );

        const result = await response.json();

        if (!response.ok) {
            throw new Error(
                result.message || "Unable to process attendance."
            );
        }

        if (!result.pendingId || !result.redirectUrl) {
            throw new Error(
                "The server returned an invalid pending check-in response."
            );
        }

        showMessage(
            "QR code accepted. Redirecting to passkey verification..."
        );

        window.location.replace(result.redirectUrl);

    } catch (error) {
        console.error("Attendance scan error:", error);

        showMessage(
            error.message ||
            "Unable to check in. Please scan the QR code again."
        );

        scanStarted = false;
    }
}

// FIREBASE AUTHENTICATION

// Check the student's login state before submitting the attendance scan.
onAuthStateChanged(auth, async (user) => {

    if (!user) {

        const currentUrl =
            window.location.pathname +
            window.location.search;

        window.location.replace(
            `/login.html?redirect=${encodeURIComponent(currentUrl)}`
        );

        return;
    }

    await submitAttendanceScan(user);
});