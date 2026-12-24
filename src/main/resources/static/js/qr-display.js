// Get the QR image and status elements from the page.
const qrImage = document.getElementById("qrImage");
const status = document.getElementById("status");
const lastUpdated = document.getElementById("lastUpdated");

// Get the attendance session ID from the page URL.
const params = new URLSearchParams(window.location.search);
const sessionId = params.get("sessionId");

let previousToken = null;
let checking = false;

// QR CODE REFRESH

// Retrieve the latest QR token and update the displayed image when it changes.
async function checkCurrentToken() {
    if (checking) return;

    checking = true;

    try {
        const response = await fetch(
            `/api/qr/${encodeURIComponent(sessionId)}/current`,
            {
                method: "GET",
                cache: "no-store",
                headers: {
                    "Accept": "application/json"
                }
            }
        );

        if (!response.ok) {
            throw new Error("Unable to retrieve current QR token.");
        }

        const data = await response.json();

        if (!data.token) {
            throw new Error("QR token is unavailable.");
        }

        // Only refresh the QR image when the token changes.
        if (data.token !== previousToken) {
            previousToken = data.token;

            qrImage.hidden = false;

            qrImage.src =
                `/api/qr/${encodeURIComponent(sessionId)}?t=${Date.now()}`;

            status.textContent = "QR token updated.";

            lastUpdated.textContent =
                "Token generated: " +
                new Date(data.generatedAt).toLocaleTimeString();
        }

    } catch (error) {
        console.error("QR refresh error:", error);

        status.textContent = error.message;

    } finally {
        checking = false;
    }
}

// CHECK SESSION ID AND START AUTOMATIC REFRESH

// Check that the session ID exists before requesting the current QR token.
if (!sessionId) {
    status.textContent = "Missing session ID.";
} else {
    status.textContent = "Connecting to attendance session...";

    checkCurrentToken();

    // Check for a new token every 5.5 seconds.
    setInterval(checkCurrentToken, 5500);
}