import { auth } from "./firebase.js";

import {
    signInWithEmailAndPassword,
    signOut
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

// Get the login form and its input elements.
const form = document.getElementById("loginForm");
const identity = document.getElementById("identity");
const password = document.getElementById("password");
const loginButton = document.getElementById("loginButton");
const message = document.getElementById("message");

// Get the passkey registration dialog and its steps.
const dialog = document.getElementById("passkeyDialog");
const stepOne = document.getElementById("passkeyStepOne");
const stepTwo = document.getElementById("passkeyStepTwo");

// Get the buttons used to navigate and confirm passkey registration.
const cancelButton = document.getElementById("cancelPasskey");
const continueButton = document.getElementById("continuePasskey");
const backButton = document.getElementById("backPasskey");
const confirmButton = document.getElementById("confirmPasskey");

const passkeyMessage = document.getElementById("passkeyMessage");

let currentRole = null;

// REDIRECT HANDLING

// Validate the redirect URL to ensure that navigation stays within this website.
function getSafeRedirect() {

    const params = new URLSearchParams(window.location.search);
    const redirect = params.get("redirect");

    if (!redirect) {
        return null;
    }

    // Only allow local paths.
    if (!redirect.startsWith("/") ||
            redirect.startsWith("//") ||
            redirect.includes("\\")) {
        return null;
    }

    try {
        const url = new URL(redirect, window.location.origin);

        if (url.origin !== window.location.origin) {
            return null;
        }

        return url.pathname + url.search + url.hash;

    } catch {
        return null;
    }
}

// Navigate to the validated redirect destination or the dashboard.
function goToNextPage() {

    const redirect = getSafeRedirect();

    if (redirect) {
        window.location.replace(redirect);
        return;
    }

    window.location.replace("/dashboard.html");
}

// BASE64URL CONVERSION

// Convert a Base64URL string into a byte array for WebAuthn.
function decodeBase64Url(value) {

    const base64 = value
        .replace(/-/g, "+")
        .replace(/_/g, "/");

    const padded = base64 +
        "=".repeat((4 - base64.length % 4) % 4);

    const binary = atob(padded);

    return Uint8Array.from(
        binary,
        character => character.charCodeAt(0)
    );
}

// Convert an ArrayBuffer into a Base64URL string for the backend.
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

// WEBAUTHN REGISTRATION DATA

// Decode the registration challenge, user ID and excluded credentials.
function decodeCreationOptions(options) {

    const publicKeyOptions = options.publicKey ?? options;

    if (!publicKeyOptions.challenge ||
            !publicKeyOptions.user?.id) {

        throw new Error(
            "Invalid registration options from the server."
        );
    }

    publicKeyOptions.challenge =
        decodeBase64Url(publicKeyOptions.challenge);

    publicKeyOptions.user.id =
        decodeBase64Url(publicKeyOptions.user.id);

    for (const credential of
        publicKeyOptions.excludeCredentials || []) {

        credential.id =
            decodeBase64Url(credential.id);
    }

    return publicKeyOptions;
}

// Convert the browser's passkey registration response into a format accepted by the backend.
function encodeRegistrationResponse(credential) {

    const response = {
        clientDataJSON: encodeBase64Url(
            credential.response.clientDataJSON
        ),

        attestationObject: encodeBase64Url(
            credential.response.attestationObject
        )
    };

    if (typeof credential.response.getTransports === "function") {
        response.transports =
            credential.response.getTransports();
    }

    return {
        id: credential.id,
        rawId: encodeBase64Url(credential.rawId),
        type: credential.type,
        response,
        clientExtensionResults:
            credential.getClientExtensionResults()
    };
}

// PASSKEY REGISTRATION POP-UP

// Display the first step of the passkey registration dialog.
function showPasskeyPopup() {

    stepOne.hidden = false;
    stepTwo.hidden = true;

    passkeyMessage.textContent = "";

    dialog.showModal();
}

// Close the dialog and reset its displayed steps and message.
function closePasskeyPopup() {

    dialog.close();

    stepOne.hidden = false;
    stepTwo.hidden = true;

    passkeyMessage.textContent = "";
}

// Cancel passkey registration and sign out the current user.
async function cancelRegistration() {

    closePasskeyPopup();

    await signOut(auth);

    form.reset();

    message.textContent =
        "Passkey registration is required to access the system.";
}

// Handle navigation from the first registration step to the second.
continueButton.addEventListener("click", () => {

    stepOne.hidden = true;
    stepTwo.hidden = false;

    passkeyMessage.textContent = "";
});

// Return to the first registration step.
backButton.addEventListener("click", () => {

    stepTwo.hidden = true;
    stepOne.hidden = false;

    passkeyMessage.textContent = "";
});

// Handle cancellation of passkey registration.
cancelButton.addEventListener(
    "click",
    cancelRegistration
);

// REGISTER PASSKEY

// Request registration options, create a passkey and submit the response to the backend.
async function registerPasskey() {

    if (!auth.currentUser) {
        throw new Error("Please log in again.");
    }

    if (!window.PublicKeyCredential ||
            !navigator.credentials) {

        throw new Error(
            "This browser does not support passkey registration."
        );
    }

    const token = await auth.currentUser.getIdToken();

    // Request passkey registration options from the backend.
    const optionsResponse = await fetch(
        "/api/webauthn/register/options",
        {
            method: "POST",
            credentials: "same-origin",
            headers: {
                Authorization: `Bearer ${token}`
            }
        }
    );

    const options = await optionsResponse.json();

    if (!optionsResponse.ok) {
        throw new Error(
            options.message ||
            "Could not start passkey registration."
        );
    }

    // Ask the browser to create a passkey using the received options.
    const credential = await navigator.credentials.create({
        publicKey: decodeCreationOptions(options)
    });

    if (!credential) {
        throw new Error(
            "Passkey registration was cancelled."
        );
    }

    // Submit the newly created passkey credential to the backend.
    const finishResponse = await fetch(
        "/api/webauthn/register/finish",
        {
            method: "POST",
            credentials: "same-origin",
            headers: {
                "Content-Type": "application/json",
                Authorization: `Bearer ${token}`
            },
            body: JSON.stringify(
                encodeRegistrationResponse(credential)
            )
        }
    );

    const result = await finishResponse.json();

    if (!finishResponse.ok) {
        throw new Error(
            result.message ||
            "Passkey registration failed."
        );
    }

    // Confirm that the backend recognises the passkey as registered.
    const statusResponse = await fetch(
        "/api/webauthn/status",
        {
            credentials: "same-origin",
            headers: {
                Authorization: `Bearer ${token}`
            }
        }
    );

    const status = await statusResponse.json();

    if (!statusResponse.ok || !status.registered) {
        throw new Error(
            "Passkey was registered, but its status could not be confirmed."
        );
    }

    goToNextPage();
}

// Handle confirmation of passkey registration.
confirmButton.addEventListener("click", async () => {

    confirmButton.disabled = true;
    backButton.disabled = true;
    cancelButton.disabled = true;

    passkeyMessage.textContent =
        "Preparing your passkey registration...";

    try {
        await registerPasskey();

    } catch (error) {

        console.error(
            "Passkey registration error:",
            error
        );

        passkeyMessage.textContent =
            error.message ||
            "Unable to register your passkey.";

    } finally {

        confirmButton.disabled = false;
        backButton.disabled = false;
        cancelButton.disabled = false;
    }
});

// LOGIN FORM SUBMISSION

// Look up the email linked to the Sunway ID and authenticate the user with Firebase.
form.addEventListener("submit", async (event) => {

    event.preventDefault();

    loginButton.disabled = true;
    loginButton.textContent = "Logging in...";
    message.textContent = "";

    const sunwayId = identity.value.trim();

    try {

        // Find the email linked to the Sunway ID.
        const lookupResponse = await fetch(
            "/api/auth/lookup",
            {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    "Content-Type": "application/json"
                },
                body: JSON.stringify({ sunwayId })
            }
        );

        const lookupResult = await lookupResponse.json();

        if (!lookupResponse.ok) {
            throw new Error(
                lookupResult.message ||
                "Account not found."
            );
        }

        // Sign in using Firebase Authentication.
        const credential = await signInWithEmailAndPassword(
            auth,
            lookupResult.email,
            password.value
        );

        const idToken = await credential.user.getIdToken();

        // Verify the account with the backend.
        const response = await fetch(
            "/api/auth/session",
            {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    Authorization: `Bearer ${idToken}`
                }
            }
        );

        const result = await response.json();

        if (!response.ok) {
            throw new Error(
                result.message || "Login failed."
            );
        }

        currentRole = result.role;

        // Check whether this account has a passkey.
        const statusResponse = await fetch(
            "/api/webauthn/status",
            {
                credentials: "same-origin",
                headers: {
                    Authorization: `Bearer ${idToken}`
                }
            }
        );

        const status = await statusResponse.json();

        if (!statusResponse.ok) {
            throw new Error(
                status.message ||
                "Unable to check passkey status."
            );
        }

        if (!status.registered) {
            showPasskeyPopup();
            return;
        }

        goToNextPage();

    } catch (error) {

        console.error("Login error:", error);

        await signOut(auth).catch(() => {});

        message.textContent =
            error.code === "auth/invalid-credential"
                ? "Incorrect Sunway ID or password."
                : error.message || "Login failed. Please try again.";

    } finally {

        loginButton.disabled = false;
        loginButton.textContent = "Log In";
    }
});