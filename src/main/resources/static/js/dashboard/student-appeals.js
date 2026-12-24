// Handles student appeal submission and appeal history.

import { apiRequest } from "./api.js";
import {
    $,
    el,
    makeEmpty,
    formatDate,
    getAppealStatusClass,
    createDocumentLink
} from "./utils.js";
import { goToSection } from "./navigation.js";

export function openAppealForm(attendanceRecordId, courseLabel) {
    $("appealAttendanceRecordId").value = attendanceRecordId;
    $("appealRecordLabel").textContent =
        `Appealing attendance record for ${courseLabel}`;

    $("appealReason").value = "";
    $("appealDocument").value = "";
    $("appealFormContainer").hidden = false;

    goToSection("student-appeals");
}

export function initAppealForm(onSubmitted) {
    $("cancelAppealButton").addEventListener("click", () => {
        $("appealFormContainer").hidden = true;
    });

    $("appealForm").addEventListener("submit", async event => {
        event.preventDefault();

        const recordId = $("appealAttendanceRecordId").value;
        const reason = $("appealReason").value.trim();
        const file = $("appealDocument").files[0];

        if (!recordId || !reason) {
            alert("Please provide an appeal reason.");
            return;
        }

        const button = $("submitAppealButton");

        button.disabled = true;
        button.textContent = "Submitting...";

        try {
            const formData = new FormData();

            formData.append("attendanceRecordId", recordId);
            formData.append("appealReason", reason);

            if (file) {
                formData.append("supportingDocument", file);
            }

            await apiRequest("/api/appeals", {
                method: "POST",
                body: formData
            });

            alert("Your appeal has been submitted.");

            $("appealForm").reset();
            $("appealFormContainer").hidden = true;

            await loadMyAppeals();
            await onSubmitted?.();

        } catch (error) {
            alert(error.message);

        } finally {
            button.disabled = false;
            button.textContent = "Submit Appeal";
        }
    });
}

export async function loadMyAppeals() {
    const container = $("myAppealsContainer");

    container.replaceChildren(makeEmpty("Loading your appeals..."));

    try {
        const appeals = await apiRequest("/api/appeals/my");

        container.innerHTML = "";

        if (!Array.isArray(appeals) || appeals.length === 0) {
            container.appendChild(
                makeEmpty("You have not submitted any appeals.")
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
        el("strong", "", appeal.sectionName || "Attendance Appeal"),
        el("p", "muted", appeal.appealReason || ""),
        el(
            "span",
            getAppealStatusClass(appeal.appealStatus),
            appeal.appealStatus || "Pending"
        ),
        el("p", "muted", `Submitted: ${formatDate(appeal.submittedAt)}`)
    );

    if (appeal.supportingDocument) {
        card.appendChild(
            createDocumentLink(appeal.supportingDocument, { marginTop: "12px" })
        );
    }

    return card;
}