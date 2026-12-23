// api.js — the ONE place that talks to your Spring Boot backend, always sending the Firebase login token.

let currentUser = null; // the logged-in Firebase user (set once after login)

export function setCurrentUser(user) { // remembers who is logged in so apiRequest can get their token
    currentUser = user; // store it in the module variable above
}

async function getAuthHeaders() { // builds the Authorization header the backend uses to identify the user
    if (!currentUser) { // nobody logged in yet
        throw new Error("You are not logged in."); // stop — the caller shows this message
    }

    const token = await currentUser.getIdToken(); // ask Firebase for a fresh ID token (auto-refreshes if expired)

    return { Authorization: `Bearer ${token}` }; // standard "Bearer <token>" header
}

export async function apiRequest(url, options = {}) { // fetch() wrapper: adds login token, parses JSON, throws on errors
    const headers = await getAuthHeaders(); // get the token header first

    const response = await fetch(url, { // send the HTTP request
        ...options, // keep method/body passed by the caller
        headers: { // merge all headers together
            ...headers, // Authorization header
            ...(options.body instanceof FormData // file uploads (FormData) set their own Content-Type
                ? {} // so don't add one
                : { "Content-Type": "application/json" }), // otherwise we are sending JSON
            ...(options.headers || {}) // allow the caller to add/override headers
        }
    });

    const data = await response.json().catch(() => ({})); // parse the JSON body; use {} if the body isn't JSON

    if (!response.ok) { // HTTP status was 400/401/500 etc.
        throw new Error(data.message || `Request failed (${response.status}).`); // use the backend's message if it sent one
    }

    return data; // success — hand the parsed JSON to the caller
}

export async function openProtectedFile(url) { // opens a file that the server only gives to logged-in users (e.g. an appeal document)
    const newTab = window.open("", "_blank"); // open the tab FIRST (inside the click) so the browser does not block it

    if (!newTab) { // pop-ups are blocked
        alert("Please allow pop-ups for this site to view the document."); // tell the user how to fix it
        return; // stop
    }

    try {
        const headers = await getAuthHeaders(); // the login token header

        const response = await fetch(url, { headers }); // download the file with the token

        if (!response.ok) { // 403 / 404 / 401 etc.
            const data = await response.json().catch(() => ({})); // the backend sends {message: "..."} for errors
            throw new Error(data.message || `Request failed (${response.status}).`); // show that message
        }

        const blob = await response.blob(); // the file as a blob

        newTab.location.href = URL.createObjectURL(blob); // show it in the tab we opened

    } catch (error) { // anything above failed
        newTab.close(); // close the empty tab
        alert(error.message); // tell the user why
    }
}