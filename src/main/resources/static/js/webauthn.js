
import { auth } from "./firebase.js";

// Convert Base64URL strings into bytes.
function decodeBase64Url(value) {
    const base64 = value.replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64 + "=".repeat((4 - base64.length % 4) % 4);

    return Uint8Array.from(atob(padded), char => char.charCodeAt(0));
}

// Convert credential data into Base64URL strings.
function encodeBase64Url(buffer) {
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

// Prepare the server's registration options for the browser.
function decodeCreationOptions(options) {
    const publicKey = options.publicKey ?? options;

    if (!publicKey.challenge || !publicKey.user?.id) {
        throw new Error("Invalid registration options from the server.");
    }

    publicKey.challenge = decodeBase64Url(publicKey.challenge);
    publicKey.user.id = decodeBase64Url(publicKey.user.id);

    for (const credential of publicKey.excludeCredentials || []) {
        credential.id = decodeBase64Url(credential.id);
    }

    return publicKey;
}

// Prepare the browser's credential response for the backend.
function encodeRegistrationResponse(credential) {
    const response = {
        clientDataJSON: encodeBase64Url(credential.response.clientDataJSON),
        attestationObject: encodeBase64Url(credential.response.attestationObject)
    };

    if (typeof credential.response.getTransports === "function") {
        response.transports = credential.response.getTransports();
    }

    return {
        id: credential.id,
        rawId: encodeBase64Url(credential.rawId),
        type: credential.type,
        response,
        clientExtensionResults: credential.getClientExtensionResults()
    };
}

// Register a passkey for the currently logged-in account.
export async function registerPasskey() {
    if (!auth.currentUser) {
        throw new Error("Please log in again.");
    }

    if (!window.PublicKeyCredential || !navigator.credentials) {
        throw new Error("This browser does not support passkey registration.");
    }

    const token = await auth.currentUser.getIdToken();

    // Request registration options.
    const optionsResponse = await fetch("/api/webauthn/register/options", {
        method: "POST",
        headers: { Authorization: `Bearer ${token}` }
    });

    const options = await optionsResponse.json();

    if (!optionsResponse.ok) {
        throw new Error(options.message || "Could not start registration.");
    }

    // Create the passkey.
    const credential = await navigator.credentials.create({
        publicKey: decodeCreationOptions(options)
    });

    if (!credential) {
        throw new Error("Passkey registration was cancelled.");
    }

    // Send the credential to the backend.
    const finishResponse = await fetch("/api/webauthn/register/finish", {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${token}`
        },
        body: JSON.stringify(encodeRegistrationResponse(credential))
    });

    const result = await finishResponse.json();

    if (!finishResponse.ok) {
        throw new Error(result.message || "Passkey registration failed.");
    }

    // Confirm registration status.
    const statusResponse = await fetch("/api/webauthn/status", {
        headers: { Authorization: `Bearer ${token}` }
    });

    const status = await statusResponse.json();

    if (!statusResponse.ok || !status.registered) {
        throw new Error("Passkey registration could not be confirmed.");
    }

    // Redirect according to account role.
    window.location.href = status.role === "lecturer"
        ? "/dashboard-lecturer.html"
        : "/dashboard-student.html";
}
