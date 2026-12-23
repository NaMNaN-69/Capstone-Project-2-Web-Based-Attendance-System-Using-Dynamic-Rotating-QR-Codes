// passkey-reset.js — passkey reset: the student's "Request Passkey Reset" button and the lecturer's "Passkey Resets" tab.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { // helpers from utils.js
    $, // getElementById shortcut
    el, // element creator
    makeEmpty, // grey "empty" paragraph
    formatDate // readable date
} from "./utils.js";

let buttonWired = false; // true once the click listener has been added (so it is never added twice)

// -----------------------------------------------------
// Student: the button above "Log Out"
// -----------------------------------------------------

export function initPasskeyResetButton(alreadyRequested) { // shows the button; alreadyRequested = a request is already waiting
    const button = $("resetPasskeyButton"); // the sidebar button

    button.hidden = false; // it is hidden in the HTML so lecturers never see it
    showRequestState(button, alreadyRequested); // "Request Passkey Reset" or "Reset Requested"

    if (buttonWired) return; // the click listener is already there
    buttonWired = true; // remember that it is now

    button.addEventListener("click", async () => { // when the student clicks the button
        const confirmed = confirm( // make sure it was not a mis-click
            "Request a passkey reset?\n\n" +
            "Your lecturer must approve it. After that your current passkey is deleted " +
            "and you register a new one the next time you log in."
        );

        if (!confirmed) return; // the student pressed Cancel

        button.disabled = true; // prevent double-clicking

        try {
            const result = await apiRequest( // POST the request
                "/api/webauthn/reset-request", // student endpoint
                { method: "POST" } // no body needed
            );

            alert(result.message); // e.g. "Reset requested. Your lecturer must approve it..."

            showRequestState(button, true); // the button now says "Reset Requested"

        } catch (error) { // request failed
            alert(error.message); // tell the student why

            button.disabled = false; // let them try again
        }
    });
}

function showRequestState(button, requested) { // sets the button text and enabled state
    button.disabled = requested; // nothing to click while a request is waiting
    button.textContent = requested // label
        ? "Reset Requested" // a request is waiting for the lecturer
        : "Request Passkey Reset"; // normal label
}

// -----------------------------------------------------
// Lecturer: the "Passkey Resets" tab
// -----------------------------------------------------

export async function loadPasskeyResetRequests() { // loads and shows the open reset requests from this lecturer's students
    const container = $("passkeyResetsContainer"); // where the request cards go

    container.replaceChildren(makeEmpty("Loading reset requests...")); // temporary loading text

    try {
        const requests = await apiRequest("/api/webauthn/reset-requests"); // GET requests from this lecturer's students

        container.innerHTML = ""; // clear the loading text

        if (!Array.isArray(requests) || requests.length === 0) { // nothing waiting
            container.appendChild( // show an empty message
                makeEmpty("There are no passkey reset requests.") // empty-state text
            );
            return; // done
        }

        requests.forEach(request => container.appendChild(createRequestCard(request))); // one card per request

    } catch (error) { // request failed
        container.textContent = error.message; // show the error
    }
}

function createRequestCard(request) { // builds ONE reset request card with an Approve button
    const card = el("div", "course-card"); // card container

    const approve = el("button", "danger-button", "Approve Reset"); // red button because it deletes the passkey
    approve.style.marginTop = "12px"; // spacing above the button

    approve.addEventListener("click", () => approveReset(request)); // click -> approve this request

    card.append(
        el("h3", "", `${request.studentName || "Student"} (${request.studentId})`), // name and Sunway ID
        el("p", "muted", `Requested: ${formatDate(request.requestedAt)}`), // when they asked
        approve // the button
    );

    return card; // give the card back
}

async function approveReset(request) { // deletes the student's passkey after the lecturer confirms
    const confirmed = confirm( // this cannot be undone, so ask first
        `Delete the passkey of ${request.studentName || request.studentId}?\n\n` +
        "They will have to register a new passkey on their own device. " +
        "Only approve if you are sure the request really came from this student."
    );

    if (!confirmed) return; // the lecturer pressed Cancel

    try {
        const result = await apiRequest( // POST the approval
            `/api/webauthn/reset-requests/${encodeURIComponent(request.studentId)}/approve`, // which student
            { method: "POST" } // no body needed
        );

        alert(result.message); // "Passkey removed. The student can register a new passkey..."

        await loadPasskeyResetRequests(); // refresh the list so the request disappears

    } catch (error) { // request failed
        alert(error.message); // tell the lecturer why
    }
}