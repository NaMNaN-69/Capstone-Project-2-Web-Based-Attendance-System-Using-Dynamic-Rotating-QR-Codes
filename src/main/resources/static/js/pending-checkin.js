import { auth } from "./firebase.js";

import {
    onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

// Get the pending check-in ID from the page URL.
const params = new URLSearchParams(window.location.search);
const pendingId = params.get("id");

// Get the elements used to display pending check-in information.
const statusMessage = document.getElementById("statusMessage");
const pendingDetails = document.getElementById("pendingDetails");
const sessionIdElement = document.getElementById("sessionId");
const countdownElement = document.getElementById("countdown");
const verifyButton = document.getElementById("verifyButton");

let remainingSeconds = 0;
let countdownTimer = null;
let expired = false;
let verificationInProgress = false;

// DISPLAY STATUS MESSAGE

// Update the message shown to the student.
function showMessage(message) {
    statusMessage.textContent = message;
}

// BASE64URL CONVERSION

// Convert a Base64URL value received from the backend into an ArrayBuffer.
function base64UrlToBuffer(value) {
    if (typeof value !== "string" || !value) {
        throw new Error("Invalid passkey challenge received from server.");
    }

    const base64 = value
        .replace(/-/g, "+")
        .replace(/_/g, "/");

    const padded = base64.padEnd(
        Math.ceil(base64.length / 4) * 4,
        "="
    );

    const binary = atob(padded);
    const bytes = new Uint8Array(binary.length);

    for (let i = 0; i < binary.length; i++) {
        bytes[i] = binary.charCodeAt(i);
    }

    return bytes.buffer;
}

// Convert an ArrayBuffer into a Base64URL string for the backend.
function bufferToBase64Url(buffer) {
    const bytes = new Uint8Array(buffer);
    let binary = "";

    for (const byte of bytes) {
        binary += String.fromCharCode(byte);
    }

    return btoa(binary)
        .replace(/\+/g, "-")
        .replace(/\//g, "_")
        .replace(/=+$/g, "");
}

// WEBAUTHN ASSERTION DATA

// Decode the challenge and allowed credential IDs received from the backend.
function decodeAssertionOptions(options) {
    if (!options || typeof options !== "object") {
        throw new Error("Invalid passkey options received from server.");
    }

    const publicKey = options.publicKey ?? options;

    if (!publicKey.challenge) {
        throw new Error("Passkey challenge is missing. Please try again.");
    }

    const decoded = {
        ...publicKey,
        challenge: base64UrlToBuffer(publicKey.challenge)
    };

    if (publicKey.allowCredentials) {
        decoded.allowCredentials = publicKey.allowCredentials.map(item => ({
            ...item,
            id: base64UrlToBuffer(item.id)
        }));
    }

    return decoded;
}

// Convert the browser's WebAuthn assertion into a format accepted by the backend.
function encodeAssertionResponse(credential) {
    if (!credential || !credential.response) {
        throw new Error("The browser returned an invalid passkey response.");
    }

    return {
        id: credential.id,

        rawId: bufferToBase64Url(
            credential.rawId
        ),

        type: credential.type,

        response: {
            clientDataJSON: bufferToBase64Url(
                credential.response.clientDataJSON
            ),

            authenticatorData: bufferToBase64Url(
                credential.response.authenticatorData
            ),

            signature: bufferToBase64Url(
                credential.response.signature
            ),

            userHandle: credential.response.userHandle
                ? bufferToBase64Url(
                    credential.response.userHandle
                )
                : null
        },

        clientExtensionResults:
            credential.getClientExtensionResults()
    };
}

// AUTHENTICATED API REQUESTS

// Obtain the Firebase ID token for the currently logged-in student.
async function getFirebaseToken() {
    const user = auth.currentUser;

    if (!user) {
        throw new Error("Please log in to continue.");
    }

    return await user.getIdToken();
}

// Send an authenticated request to the Spring Boot backend.
async function apiRequest(url, options = {}) {
    const token = await getFirebaseToken();

    const response = await fetch(url, {
        ...options,

        credentials: "same-origin",

        headers: {
            ...(options.headers || {}),
            Authorization: `Bearer ${token}`,
            "Content-Type": "application/json"
        }
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(
            data.message || `Request failed (${response.status}).`
        );
    }

    return data;
}

// LOAD PENDING CHECK-IN

// Retrieve the pending check-in details and initialise the expiry countdown.
async function loadPendingCheckin() {
    try {
        if (!pendingId) {
            throw new Error("Invalid pending check-in link.");
        }

        const data = await apiRequest(
            `/api/attendance/pending/${encodeURIComponent(pendingId)}`
        );

        remainingSeconds = Number(data.expiresIn);

        if (!Number.isFinite(remainingSeconds) || remainingSeconds <= 0) {
            throw new Error("Your pending check-in has expired.");
        }

        sessionIdElement.textContent = data.sessionId;
        countdownElement.textContent = remainingSeconds;

        showMessage(
            "Your attendance is pending passkey verification."
        );

        pendingDetails.hidden = false;
        verifyButton.disabled = false;

        startCountdown();

    } catch (error) {
        console.error("Pending check-in error:", error);

        showMessage(error.message || "Unable to load pending check-in.");

        pendingDetails.hidden = true;
        verifyButton.disabled = true;
    }
}

// PENDING CHECK-IN COUNTDOWN

// Update the remaining time every second and disable verification when it expires.
function startCountdown() {
    clearInterval(countdownTimer);

    countdownTimer = setInterval(() => {
        remainingSeconds--;

        countdownElement.textContent =
            Math.max(remainingSeconds, 0);

        if (remainingSeconds <= 0) {
            expired = true;

            clearInterval(countdownTimer);

            verifyButton.disabled = true;
            pendingDetails.hidden = true;

            showMessage(
                "Your pending check-in has expired. Please scan the QR code again."
            );
        }
    }, 1000);
}

// PASSKEY VERIFICATION

// Start the WebAuthn verification process when the student selects the button.
verifyButton.addEventListener("click", async () => {
    if (verificationInProgress || expired) {
        return;
    }

    verificationInProgress = true;
    verifyButton.disabled = true;

    try {
        showMessage("Preparing passkey verification...");

        // Check browser support.
        if (!window.PublicKeyCredential ||
            !navigator.credentials ||
            typeof navigator.credentials.get !== "function") {

            throw new Error(
                "Your browser does not support passkey verification."
            );
        }

        // WebAuthn requires a secure context.
        if (!window.isSecureContext) {
            throw new Error(
                "Passkey verification requires HTTPS. Please open the website using a secure connection."
            );
        }

        // Request verification options from Spring Boot.
        const options = await apiRequest(
            "/api/webauthn/verify/options",
            {
                method: "POST",
                body: JSON.stringify({
                    pendingId: pendingId
                })
            }
        );

        if (expired) {
            throw new Error("Your pending check-in has expired.");
        }

        // Convert Base64URL challenge into ArrayBuffer.
        const publicKey = decodeAssertionOptions(options);

        console.log("WebAuthn options received successfully.");

        showMessage("Waiting for passkey verification...");

        // Open the device's passkey prompt.
        const credential = await navigator.credentials.get({
            publicKey: publicKey
        });

        if (!credential) {
            throw new Error("Passkey verification was cancelled.");
        }

        if (expired) {
            throw new Error("Your pending check-in has expired.");
        }

        showMessage("Verifying your passkey...");

        // Send the assertion response to the backend.
        const result = await apiRequest(
            "/api/webauthn/verify/finish",
            {
                method: "POST",
                body: JSON.stringify(
                    encodeAssertionResponse(credential)
                )
            }
        );

        if (result.verified !== true) {
            throw new Error(
                result.message || "Passkey verification failed."
            );
        }

        clearInterval(countdownTimer);

        pendingDetails.hidden = true;
        verifyButton.disabled = true;

        showMessage(
            result.message || "Attendance recorded successfully."
        );

    } catch (error) {
        console.error("Passkey verification error:", error);

        showMessage(
            error.message || "Unable to verify your passkey."
        );

        if (!expired) {
            verifyButton.disabled = false;
        }

    } finally {
        verificationInProgress = false;
    }
});

// FIREBASE AUTHENTICATION

// Check the student's login state before loading the pending check-in.
onAuthStateChanged(auth, async (user) => {
    if (!user) {
        const redirect =
            window.location.pathname +
            window.location.search;

        window.location.replace(
            `/login.html?redirect=${encodeURIComponent(redirect)}`
        );

        return;
    }

    await loadPendingCheckin();
});