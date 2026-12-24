// Handles student passkey reset requests and lecturer approvals.

import { apiRequest } from "./api.js";
import {
    $,
    el,
    makeEmpty,
    formatDate
} from "./utils.js";

let buttonWired = false; // Prevents adding the same click listener more than once.

export function initPasskeyResetButton(alreadyRequested) {
    const button = $("resetPasskeyButton");

    button.hidden = false;
    showRequestState(button, alreadyRequested);

    if (buttonWired) return;
    buttonWired = true;

    button.addEventListener("click", async () => {
        const confirmed = confirm(
            "Request a passkey reset?\n\n" +
            "Your lecturer must approve it. After that your current passkey is deleted " +
            "and you register a new one the next time you log in."
        );

        if (!confirmed) return;

        button.disabled = true;

        try {
            const result = await apiRequest(
                "/api/webauthn/reset-request",
                { method: "POST" }
            );

            alert(result.message);

            showRequestState(button, true);

        } catch (error) {
            alert(error.message);

            button.disabled = false;
        }
    });
}

function showRequestState(button, requested) {
    button.disabled = requested;
    button.textContent = requested
        ? "Reset Requested"
        : "Request Passkey Reset";
}

export async function loadPasskeyResetRequests() {
    const container = $("passkeyResetsContainer");

    container.replaceChildren(makeEmpty("Loading reset requests..."));

    try {
        const requests = await apiRequest("/api/webauthn/reset-requests");

        container.innerHTML = "";

        if (!Array.isArray(requests) || requests.length === 0) {
            container.appendChild(
                makeEmpty("There are no passkey reset requests.")
            );
            return;
        }

        requests.forEach(request => container.appendChild(createRequestCard(request)));

    } catch (error) {
        container.textContent = error.message;
    }
}

function createRequestCard(request) {
    const card = el("div", "course-card");

    const approve = el("button", "danger-button", "Approve Reset");
    approve.style.marginTop = "12px";

    approve.addEventListener("click", () => approveReset(request));

    card.append(
        el("h3", "", `${request.studentName || "Student"} (${request.studentId})`),
        el("p", "muted", `Requested: ${formatDate(request.requestedAt)}`),
        approve
    );

    return card;
}

async function approveReset(request) {
    const confirmed = confirm(
        `Delete the passkey of ${request.studentName || request.studentId}?\n\n` +
        "They will have to register a new passkey on their own device. " +
        "Only approve if you are sure the request really came from this student."
    );

    if (!confirmed) return;

    try {
        const result = await apiRequest(
            `/api/webauthn/reset-requests/${encodeURIComponent(request.studentId)}/approve`,
            { method: "POST" }
        );

        alert(result.message);

        await loadPasskeyResetRequests();

    } catch (error) {
        alert(error.message);
    }
}