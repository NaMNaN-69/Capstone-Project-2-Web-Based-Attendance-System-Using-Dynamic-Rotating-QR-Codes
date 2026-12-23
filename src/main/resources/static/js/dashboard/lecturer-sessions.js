// lecturer-sessions.js — lecturer's "Manage Sessions" tab (top part): list sections and start attendance sessions.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { $, el, sectionLabel } from "./utils.js"; // getElementById, element creator, "CSC1 - G1" label

export async function loadLecturerSections() { // loads the lecturer's sections and draws one card per section
    const message = $("sectionsMessage"); // status text above the cards
    const container = $("sectionsContainer"); // where the cards go

    message.textContent = "Loading your sections..."; // feedback
    container.innerHTML = ""; // clear old cards

    try {
        const sections = await apiRequest("/api/sessions/my-sections"); // GET sections assigned to this lecturer

        if (!Array.isArray(sections) || sections.length === 0) { // none assigned
            message.textContent = "No sections are currently assigned to you."; // tell the lecturer
            return; // nothing to draw
        }

        message.textContent = ""; // hide the loading text

        sections.forEach(section => { // one card per section
            container.appendChild(createSectionCard(section)); // build + add the card
        });

    } catch (error) { // request failed
        console.error("Section loading error:", error); // log for debugging
        message.textContent = error.message; // show the error
    }
}

function createSectionCard(section) { // builds ONE section card with the Start Session button
    const hasActiveSession = Boolean(section.activeSessionId); // true if a session is already running

    const card = el("div", "content-card"); // card container

    const title = el("h3", "", sectionLabel(section)); // e.g. "CSC1024 - G1"

    const details = el( // small grey line
        "p",
        "empty-state",
        `${section.classType || "Class"} | ${section.semester || ""}` // e.g. "Lecture | Sem 1"
    );

    const status = el( // tells whether a session is running
        "p",
        "empty-state",
        hasActiveSession
            ? "Attendance session is active." // a session is running
            : "No active attendance session." // no session running
    );

    const startButton = el( // the main button
        "button",
        "primary-button",
        hasActiveSession ? "Session Active" : "Start Session" // label depends on state
    );
    startButton.disabled = hasActiveSession; // can't start a second session at the same time

    startButton.addEventListener("click", () => { // when clicked
        startSession(section.sectionId, startButton); // create the session on the backend
    });

    const buttonRow = el("div", "button-row"); // row that holds the button
    buttonRow.appendChild(startButton); // put the button in the row

    card.append(title, details, status, buttonRow); // assemble the card

    if (hasActiveSession) { // a session is running
        card.appendChild(createLiveSessionControls(section.activeSessionId)); // add the "Open Live QR Session" button
    }

    return card; // give the card back
}

function createLiveSessionControls(sessionId) { // builds the "Open Live QR Session" button for a running session
    const controls = el("div", "session-controls"); // wrapper
    controls.style.marginTop = "18px"; // spacing above

    const openButton = el( // the button
        "button",
        "primary-button",
        "Open Live QR Session" // label
    );
    openButton.type = "button"; // plain button

    openButton.addEventListener("click", () => openLiveSession(sessionId)); // click -> go to the QR page

    controls.appendChild(openButton); // put the button in the wrapper

    return controls; // give it back
}

async function startSession(sectionId, button) { // creates a new session on the backend, then opens its QR page
    try {
        button.disabled = true; // prevent double-click
        button.textContent = "Starting..."; // feedback

        const result = await apiRequest("/api/sessions", { // POST: create a session for this section
            method: "POST", // create
            body: JSON.stringify({ sectionId }) // send the section id as JSON
        });

        if (!result.sessionId) { // backend didn't return the new session id
            throw new Error("The server did not return a session ID."); // treat as an error
        }

        openLiveSession(result.sessionId); // go to the live QR page

    } catch (error) { // something went wrong
        console.error("Session creation error:", error); // log for debugging
        alert(error.message); // tell the lecturer

        button.disabled = false; // let them try again
        button.textContent = "Start Session"; // restore label
    }
}

function openLiveSession(sessionId) { // navigates to the page that shows the rotating QR code
    window.location.href = // this leaves the dashboard (qr-session.html is a separate page)
        `/qr-session.html?sessionId=${encodeURIComponent(sessionId)}`; // pass the session id in the URL
}