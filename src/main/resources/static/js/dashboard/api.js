// Handles authenticated requests to the Spring Boot backend.

let currentUser = null; // Stores the currently logged-in Firebase user.

export function setCurrentUser(user) {
    currentUser = user; // Updates the user used for authenticated requests.
}

async function getAuthHeaders() {
    if (!currentUser) {
        throw new Error("You are not logged in.");
    }

    const token = await currentUser.getIdToken(); // Gets a fresh Firebase ID token.

    return { Authorization: `Bearer ${token}` }; // Adds the token to the Authorization header.
}

export async function apiRequest(url, options = {}) {
    const headers = await getAuthHeaders(); // Gets the authentication header.

    const response = await fetch(url, {
        ...options,
        headers: {
            ...headers,
            ...(options.body instanceof FormData
                ? {}
                : { "Content-Type": "application/json" }),
            ...(options.headers || {})
        }
    });

    const data = await response.json().catch(() => ({})); // Reads the response body.

    if (!response.ok) {
        throw new Error(data.message || `Request failed (${response.status}).`);
    }

    return data;
}

export async function openProtectedFile(url) {
    const newTab = window.open("", "_blank"); // Opens a tab before the asynchronous request.

    if (!newTab) {
        alert("Please allow pop-ups for this site to view the document.");
        return;
    }

    try {
        const headers = await getAuthHeaders();

        const response = await fetch(url, { headers });

        if (!response.ok) {
            const data = await response.json().catch(() => ({}));
            throw new Error(data.message || `Request failed (${response.status}).`);
        }

        const blob = await response.blob(); // Converts the downloaded file into a Blob.

        newTab.location.href = URL.createObjectURL(blob); // Displays the file in the new tab.

    } catch (error) {
        newTab.close();
        alert(error.message);
    }
}