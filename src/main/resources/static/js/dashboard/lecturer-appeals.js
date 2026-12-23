// lecturer-appeals.js — lecturer's "Review Appeals" tab: read student appeals and approve / reject them.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { // helpers from utils.js
    $, // getElementById shortcut
    el, // element creator
    makeEmpty, // grey "empty" paragraph
    formatDate, // readable date
    getAppealStatusClass, // appeal status -> badge colour
    createDocumentLink // "View supporting document" link
} from "./utils.js";

export async function loadLecturerAppeals() { // loads and shows all appeals sent to this lecturer
    const container = $("lecturerAppealsContainer"); // where appeal cards go

    container.replaceChildren(makeEmpty("Loading submitted appeals...")); // temporary loading text

    try {
        const appeals = await apiRequest("/api/appeals/lecturer"); // GET appeals for this lecturer's classes

        container.innerHTML = ""; // clear the loading text

        if (!Array.isArray(appeals) || appeals.length === 0) { // nothing to review
            container.appendChild( // show an empty message
                makeEmpty("There are no appeals awaiting review.") // empty-state text
            );
            return; // done
        }

        appeals.forEach(appeal => container.appendChild(createAppealCard(appeal))); // one card per appeal

    } catch (error) { // request failed
        container.textContent = error.message; // show the error
    }
}

function createAppealCard(appeal) { // builds ONE appeal card with Approve/Reject (if still pending)
    const card = el("div", "course-card"); // card container

    card.append(
        el( // heading: student + section
            "h3",
            "",
            `${appeal.studentName || "Student"} - ${appeal.sectionName || "Section"}`
        ),
        el("p", "muted", appeal.appealReason || ""), // the student's reason
        el("p", "muted", `Submitted: ${formatDate(appeal.submittedAt)}`) // when it was submitted
    );

    if (appeal.supportingDocument) { // the student uploaded a file
        card.appendChild( // add a link to it
            createDocumentLink(appeal.supportingDocument, { marginBottom: "15px" }) // spacing below the link
        );
    }

    if (String(appeal.appealStatus).toLowerCase() === "pending") { // not decided yet
        card.appendChild(createDecisionButtons(appeal.appealId)); // show Approve / Reject
    } else { // already decided
        card.appendChild( // just show the final status
            el("p", getAppealStatusClass(appeal.appealStatus), appeal.appealStatus) // coloured badge
        );
    }

    return card; // give the card back
}

function createDecisionButtons(appealId) { // builds the Approve + Reject buttons
    const buttons = el("div", "button-row"); // row for both buttons

    const approve = el("button", "primary-button", "Approve"); // Approve button
    approve.addEventListener("click", () => reviewAppeal(appealId, "Approved")); // click -> approve

    const reject = el("button", "danger-button", "Reject"); // Reject button (red)
    reject.addEventListener("click", () => reviewAppeal(appealId, "Rejected")); // click -> reject

    buttons.append(approve, reject); // put both in the row

    return buttons; // give the row back
}

async function reviewAppeal(appealId, decision) { // sends the lecturer's decision to the backend
    if (!confirm(`Are you sure you want to ${decision.toLowerCase()} this appeal?`)) { // ask for confirmation
        return; // lecturer pressed Cancel
    }

    try {
        await apiRequest( // POST the decision
            `/api/appeals/${encodeURIComponent(appealId)}/decision`, // which appeal
            {
                method: "POST", // update
                body: JSON.stringify({ decision }) // "Approved" or "Rejected"
            }
        );

        alert(`Appeal ${decision.toLowerCase()}.`); // success message

        await loadLecturerAppeals(); // refresh the list so the status updates

    } catch (error) { // request failed
        alert(error.message); // tell the lecturer
    }
}