// Handles lecturer section listings and attendance session creation.

import { apiRequest } from "./api.js";
import { $, el, sectionLabel } from "./utils.js";

export async function loadLecturerSections() {
    const message = $("sectionsMessage");
    const container = $("sectionsContainer");

    message.textContent = "Loading your sections...";
    container.innerHTML = "";

    try {
        const sections = await apiRequest("/api/sessions/my-sections");

        if (!Array.isArray(sections) || sections.length === 0) {
            message.textContent = "No sections are currently assigned to you.";
            return;
        }

        message.textContent = "";

        sections.forEach(section => {
            container.appendChild(createSectionCard(section));
        });

    } catch (error) {
        console.error("Section loading error:", error);
        message.textContent = error.message;
    }
}

function createSectionCard(section) {
    const hasActiveSession = Boolean(section.activeSessionId);

    const card = el("div", "content-card");

    const title = el("h3", "", sectionLabel(section));

    const details = el(
        "p",
        "empty-state",
        `${section.classType || "Class"} | ${section.semester || ""}`
    );

    const status = el(
        "p",
        "empty-state",
        hasActiveSession
            ? "Attendance session is active."
            : "No active attendance session."
    );

    const startButton = el(
        "button",
        "primary-button",
        hasActiveSession ? "Session Active" : "Start Session"
    );
    startButton.disabled = hasActiveSession;

    startButton.addEventListener("click", () => {
        startSession(section.sectionId, startButton);
    });

    const buttonRow = el("div", "button-row");
    buttonRow.appendChild(startButton);

    card.append(title, details, status, buttonRow);

    if (hasActiveSession) {
        card.appendChild(createLiveSessionControls(section.activeSessionId));
    }

    return card;
}

function createLiveSessionControls(sessionId) {
    const controls = el("div", "session-controls");
    controls.style.marginTop = "18px";

    const openButton = el(
        "button",
        "primary-button",
        "Open Live QR Session"
    );
    openButton.type = "button";

    openButton.addEventListener("click", () => openLiveSession(sessionId));

    controls.appendChild(openButton);

    return controls;
}

async function startSession(sectionId, button) {
    try {
        button.disabled = true;
        button.textContent = "Starting...";

        const result = await apiRequest("/api/sessions", {
            method: "POST",
            body: JSON.stringify({ sectionId })
        });

        if (!result.sessionId) {
            throw new Error("The server did not return a session ID.");
        }

        openLiveSession(result.sessionId);

    } catch (error) {
        console.error("Session creation error:", error);
        alert(error.message);

        button.disabled = false;
        button.textContent = "Start Session";
    }
}

function openLiveSession(sessionId) {
    window.location.href =
        `/qr-session.html?sessionId=${encodeURIComponent(sessionId)}`;
}