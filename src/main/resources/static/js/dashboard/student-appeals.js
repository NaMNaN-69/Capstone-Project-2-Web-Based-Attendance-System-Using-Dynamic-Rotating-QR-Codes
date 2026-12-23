// student-appeals.js — the student's "My Appeals" tab: appeal form + list of submitted appeals.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { // helpers from utils.js
    $, // getElementById shortcut
    el, // element creator
    makeEmpty, // grey "empty" paragraph
    formatDate, // readable date
    getAppealStatusClass, // appeal status -> badge colour
    createDocumentLink // "View supporting document" link
} from "./utils.js";
import { goToSection } from "./navigation.js"; // lets us switch tabs from code

export function openAppealForm(attendanceRecordId, courseLabel) { // called by an Appeal button: prepares the form and shows the tab
    $("appealAttendanceRecordId").value = attendanceRecordId; // hidden input: which record is being appealed
    $("appealRecordLabel").textContent = // small text above the form
        `Appealing attendance record for ${courseLabel}`; // e.g. "...for Software Engineering - G1"

    $("appealReason").value = ""; // clear any old reason
    $("appealDocument").value = ""; // clear any old file
    $("appealFormContainer").hidden = false; // reveal the form

    goToSection("student-appeals"); // switch to the My Appeals tab (same page)
}

export function initAppealForm(onSubmitted) { // attaches the Cancel + Submit behaviour; onSubmitted runs after success
    $("cancelAppealButton").addEventListener("click", () => { // Cancel button
        $("appealFormContainer").hidden = true; // just hide the form
    });

    $("appealForm").addEventListener("submit", async event => { // when the form is submitted
        event.preventDefault(); // stop the browser from reloading the page

        const recordId = $("appealAttendanceRecordId").value; // which record
        const reason = $("appealReason").value.trim(); // the reason text (trimmed)
        const file = $("appealDocument").files[0]; // optional uploaded file (undefined if none)

        if (!recordId || !reason) { // missing required data
            alert("Please provide an appeal reason."); // tell the student
            return; // stop
        }

        const button = $("submitAppealButton"); // the submit button

        button.disabled = true; // prevent double-clicking
        button.textContent = "Submitting..."; // feedback

        try {
            const formData = new FormData(); // multipart body (needed for file uploads)

            formData.append("attendanceRecordId", recordId); // field 1
            formData.append("appealReason", reason); // field 2

            if (file) { // only if a file was chosen
                formData.append("supportingDocument", file); // field 3 (the file)
            }

            await apiRequest("/api/appeals", { // POST the appeal to the backend
                method: "POST", // create something new
                body: formData // the multipart data
            });

            alert("Your appeal has been submitted."); // success message

            $("appealForm").reset(); // clear the form inputs
            $("appealFormContainer").hidden = true; // hide the form again

            await loadMyAppeals(); // refresh the submitted-appeals list
            await onSubmitted?.(); // refresh the dashboard too (pending count, appealed ids)

        } catch (error) { // any failure above
            alert(error.message); // show the backend's / network error

        } finally { // always runs, success or fail
            button.disabled = false; // re-enable the button
            button.textContent = "Submit Appeal"; // restore the label
        }
    });
}

export async function loadMyAppeals() { // loads and shows the student's submitted appeals
    const container = $("myAppealsContainer"); // where appeal cards go

    container.replaceChildren(makeEmpty("Loading your appeals...")); // temporary loading text

    try {
        const appeals = await apiRequest("/api/appeals/my"); // GET this student's appeals

        container.innerHTML = ""; // clear the loading text

        if (!Array.isArray(appeals) || appeals.length === 0) { // nothing submitted
            container.appendChild( // show an empty message
                makeEmpty("You have not submitted any appeals.") // empty-state text
            );
            return; // done
        }

        appeals.forEach(appeal => container.appendChild(createAppealCard(appeal))); // one card per appeal

    } catch (error) { // request failed
        container.textContent = error.message; // show the error text
    }
}

function createAppealCard(appeal) { // builds ONE appeal card
    const card = el("div", "course-card"); // card container

    card.append(
        el("strong", "", appeal.sectionName || "Attendance Appeal"), // title: which section
        el("p", "muted", appeal.appealReason || ""), // the reason the student wrote
        el( // status badge
            "span",
            getAppealStatusClass(appeal.appealStatus), // colour by status
            appeal.appealStatus || "Pending" // default to Pending
        ),
        el("p", "muted", `Submitted: ${formatDate(appeal.submittedAt)}`) // submission time
    );

    if (appeal.supportingDocument) { // the student uploaded a file
        card.appendChild( // add a link to it
            createDocumentLink(appeal.supportingDocument, { marginTop: "12px" }) // spacing above the link
        );
    }

    return card; // give the card back
}