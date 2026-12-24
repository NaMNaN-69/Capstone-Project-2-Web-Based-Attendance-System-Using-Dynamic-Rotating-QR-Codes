// Handles lecturer appeal review.

import { apiRequest } from "./api.js";
import {
    $,
    el,
    makeEmpty,
    formatDate,
    getAppealStatusClass,
    createDocumentLink
} from "./utils.js";

export async function loadLecturerAppeals() {
    const container = $("lecturerAppealsContainer");

    container.replaceChildren(makeEmpty("Loading submitted appeals..."));

    try {
        const appeals = await apiRequest("/api/appeals/lecturer");

        container.innerHTML = "";

        if (!Array.isArray(appeals) || appeals.length === 0) {
            container.appendChild(
                makeEmpty("There are no appeals awaiting review.")
            );
            return;
        }

        appeals.forEach(appeal => container.appendChild(createAppealCard(appeal)));

    } catch (error) {
        container.textContent = error.message;
    }
}

function createAppealCard(appeal) {
    const card = el("div", "course-card");

    card.append(
        el(
            "h3",
            "",
            `${appeal.studentName || "Student"} - ${appeal.sectionName || "Section"}`
        ),
        el("p", "muted", appeal.appealReason || ""),
        el("p", "muted", `Submitted: ${formatDate(appeal.submittedAt)}`)
    );

    if (appeal.supportingDocument) {
        card.appendChild(
            createDocumentLink(appeal.supportingDocument, { marginBottom: "15px" })
        );
    }

    if (String(appeal.appealStatus).toLowerCase() === "pending") {
        card.appendChild(createDecisionButtons(appeal.appealId));
    } else {
        card.appendChild(
            el("p", getAppealStatusClass(appeal.appealStatus), appeal.appealStatus)
        );
    }

    return card;
}

function createDecisionButtons(appealId) {
    const buttons = el("div", "button-row");

    const approve = el("button", "primary-button", "Approve");
    approve.addEventListener("click", () => reviewAppeal(appealId, "Approved"));

    const reject = el("button", "danger-button", "Reject");
    reject.addEventListener("click", () => reviewAppeal(appealId, "Rejected"));

    buttons.append(approve, reject);

    return buttons;
}

async function reviewAppeal(appealId, decision) {
    if (!confirm(`Are you sure you want to ${decision.toLowerCase()} this appeal?`)) {
        return;
    }

    try {
        await apiRequest(
            `/api/appeals/${encodeURIComponent(appealId)}/decision`,
            {
                method: "POST",
                body: JSON.stringify({ decision })
            }
        );

        alert(`Appeal ${decision.toLowerCase()}.`);

        await loadLecturerAppeals();

    } catch (error) {
        alert(error.message);
    }
}