import { auth } from "./firebase.js";

import {
    onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

// Get the attendance session ID from the page URL.
const params = new URLSearchParams(window.location.search);
const sessionId = params.get("sessionId");

// Get the elements used to display the QR code and session status.
const qrImage = document.getElementById("qrImage");
const sessionStatus = document.getElementById("sessionStatus");

let firebaseUser = null;
let attendanceTimer = null;
let qrTimer = null;
let requestInProgress = false;
let qrRequestInProgress = false;
let sessionClosed = false;
let previousToken = null;

// API REQUESTS

// Send authenticated requests to the Spring Boot backend.
async function apiRequest(url, options = {}) {
    if (!firebaseUser) {
        throw new Error("You are not logged in.");
    }

    const token = await firebaseUser.getIdToken();

    const response = await fetch(url, {
        ...options,
        headers: {
            Authorization: `Bearer ${token}`,
            ...(options.body
                ? { "Content-Type": "application/json" }
                : {}),
            ...(options.headers || {})
        }
    });

    const data = await response.json().catch(() => ({}));

    if (!response.ok) {
        throw new Error(
            data.message || `Request failed (${response.status}).`
        );
    }

    return data;
}

// QR CODE REFRESH

// Retrieve the current server-generated QR token and update the image when it changes.
async function refreshQr() {
    if (!sessionId || sessionClosed || qrRequestInProgress) {
        return;
    }

    qrRequestInProgress = true;

    try {
        const response = await fetch(
            `/api/qr/${encodeURIComponent(sessionId)}/current`,
            {
                method: "GET",
                cache: "no-store",
                headers: {
                    Accept: "application/json"
                }
            }
        );

        if (!response.ok) {
            throw new Error("Unable to retrieve the current QR token.");
        }

        const data = await response.json();

        if (!data.token) {
            throw new Error("QR token is unavailable.");
        }

        // Refresh the image only when the server rotates the token.
        if (data.token !== previousToken) {
            previousToken = data.token;

            qrImage.src =
                `/api/qr/${encodeURIComponent(sessionId)}?t=${Date.now()}`;
        }

    } catch (error) {
        console.error("QR refresh error:", error);
    } finally {
        qrRequestInProgress = false;
    }
}

// STUDENT ATTENDANCE LISTS

// Display a message when an attendance list has no students.
function showEmptyMessage(container, message) {
    container.replaceChildren();

    const paragraph = document.createElement("p");
    paragraph.className = "message";
    paragraph.textContent = message;

    container.appendChild(paragraph);
}

// Display students according to their attendance status.
// Allow lecturers to change attendance while the session is open.
function renderStudentList(containerId, students, status, isOpen) {
    const container = document.getElementById(containerId);

    container.replaceChildren();

    const filteredStudents = students.filter(student =>
        String(student.attendanceStatus || "")
            .toLowerCase() === status.toLowerCase()
    );

    if (filteredStudents.length === 0) {
        showEmptyMessage(
            container,
            `No ${status.toLowerCase()} students.`
        );
        return;
    }

    filteredStudents.forEach(student => {
        const row = document.createElement("div");
        row.className = "student-row";

        const name = document.createElement("span");
        name.className = "student-name";
        name.textContent =
            student.studentName || student.studentId;

        row.appendChild(name);

        if (isOpen) {
            const button = document.createElement("button");

            button.type = "button";
            button.className = "mark-button";

            const newStatus =
                status.toLowerCase() === "absent"
                    ? "present"
                    : "absent";

            button.textContent =
                newStatus === "present"
                    ? "Mark Present"
                    : "Mark Absent";

            button.addEventListener("click", async () => {
                await updateStudentStatus(
                    student.studentId,
                    newStatus,
                    button
                );
            });

            row.appendChild(button);
        }

        container.appendChild(row);
    });
}

// LOAD LIVE ATTENDANCE

// Retrieve the latest attendance records and update the displayed student lists.
async function loadAttendance() {
    if (
        requestInProgress ||
        !sessionId ||
        !firebaseUser
    ) {
        return;
    }

    requestInProgress = true;

    try {
        const data = await apiRequest(
            `/api/attendance/sessions/${encodeURIComponent(sessionId)}`
        );

        const students = data.students || [];

        const present = students.filter(student =>
            String(student.attendanceStatus || "")
                .toLowerCase() === "present"
        ).length;

        const absent = students.filter(student =>
            String(student.attendanceStatus || "")
                .toLowerCase() === "absent"
        ).length;

        document.getElementById("sessionHeading").textContent =
            "Live Attendance Session";

        document.getElementById("courseHeading").textContent =
            data.courseName || data.courseId || "Attendance Session";

        document.getElementById("sectionDetails").textContent =
            `${data.sectionId || "Section"} | Session ID: ${data.sessionId || sessionId}`;

        document.getElementById("presentCount").textContent = present;
        document.getElementById("absentCount").textContent = absent;

        const isOpen =
            String(data.sessionStatus || "").toLowerCase() === "open";

        renderStudentList(
            "presentStudents",
            students,
            "Present",
            isOpen
        );

        renderStudentList(
            "absentStudents",
            students,
            "Absent",
            isOpen
        );

        if (isOpen) {
            sessionStatus.textContent =
                `Session active • Last updated ${new Date().toLocaleTimeString()}`;
        } else {
            sessionClosed = true;

            sessionStatus.textContent =
                "This attendance session has ended.";

            stopTimers();
            qrImage.removeAttribute("src");

            document.getElementById("endSessionButton").disabled = true;
            document.getElementById("openQrPopupButton").disabled = true;
        }

    } catch (error) {
        console.error("Live attendance error:", error);
        sessionStatus.textContent = error.message;
    } finally {
        requestInProgress = false;
    }
}

// MANUAL ATTENDANCE UPDATE

// Allow the lecturer to change an individual student's attendance status.
async function updateStudentStatus(studentId, newStatus, button) {
    if (sessionClosed) {
        alert("This attendance session has already ended.");
        return;
    }

    const label =
        newStatus === "present" ? "Present" : "Absent";

    if (!confirm(`Mark this student as ${label}?`)) {
        return;
    }

    const originalText = button.textContent;

    button.disabled = true;
    button.textContent = "Updating...";

    try {
        await apiRequest(
            `/api/attendance/sessions/${encodeURIComponent(sessionId)}` +
            `/students/${encodeURIComponent(studentId)}/${newStatus}`,
            {
                method: "POST"
            }
        );

        await loadAttendance();

    } catch (error) {
        alert(error.message);

        button.disabled = false;
        button.textContent = originalText;
    }
}

// OPEN QR-ONLY POP-UP

// Open a separate window that displays only the session QR code.
document.getElementById("openQrPopupButton")
    .addEventListener("click", () => {
        if (sessionClosed) {
            alert("This attendance session has already ended.");
            return;
        }

        const url =
            `/qr-display.html?sessionId=${encodeURIComponent(sessionId)}`;

        const qrWindow = window.open(
            url,
            "sunway-qr-display",
            "width=500,height=600,resizable=yes"
        );

        if (!qrWindow) {
            alert(
                "Your browser blocked the QR pop-up. " +
                "Allow pop-ups for this site and try again."
            );
        }
    });

// RETURN TO DASHBOARD

// Stop this page's local timers before returning to the dashboard.
// This does not close the server-side attendance session.
document.getElementById("backDashboardButton")
    .addEventListener("click", () => {
        // Only stop this page's timers.
        // Do not send a request to close the attendance session.
        stopTimers();

        window.location.href = "/dashboard.html";
    });

// END ATTENDANCE SESSION

// Send a request to the backend to manually close the attendance session.
document.getElementById("endSessionButton")
    .addEventListener("click", async () => {
        if (sessionClosed) {
            return;
        }

        if (!confirm(
            "Are you sure you want to end this attendance session?"
        )) {
            return;
        }

        const button =
            document.getElementById("endSessionButton");

        button.disabled = true;
        button.textContent = "Ending...";

        try {
            await apiRequest(
                `/api/sessions/${encodeURIComponent(sessionId)}/close`,
                {
                    method: "POST"
                }
            );

            sessionClosed = true;
            stopTimers();

            qrImage.removeAttribute("src");

            sessionStatus.textContent =
                "This attendance session has ended.";

            document.getElementById("openQrPopupButton").disabled = true;

            await loadAttendance();

        } catch (error) {
            alert(error.message);

            button.disabled = false;
            button.textContent = "End Session";
        }
    });

// AUTOMATIC REFRESH TIMERS

// Stop both automatic refresh timers when they are active.
function stopTimers() {
    if (attendanceTimer) {
        clearInterval(attendanceTimer);
        attendanceTimer = null;
    }

    if (qrTimer) {
        clearInterval(qrTimer);
        qrTimer = null;
    }
}

// Start the QR and attendance refresh processes for an authenticated user.
function startTimers() {
    if (
        sessionClosed ||
        attendanceTimer ||
        qrTimer ||
        !firebaseUser
    ) {
        return;
    }

    refreshQr();
    loadAttendance();

    // Server rotates the QR every 15 seconds.
    // Check for a new token every 5.5 seconds.
    qrTimer = setInterval(refreshQr, 5500);

    // Refresh student attendance automatically.
    attendanceTimer = setInterval(loadAttendance, 2500);
}

// FIREBASE AUTHENTICATION

// Check the login state before starting the attendance page.
if (!sessionId) {
    sessionStatus.textContent =
        "Session ID is missing from the page URL.";

    document.getElementById("endSessionButton").disabled = true;
    document.getElementById("openQrPopupButton").disabled = true;

} else {
    onAuthStateChanged(auth, user => {
        if (!user) {
            stopTimers();

            sessionStatus.textContent =
                "Your login session has expired. Please log in again.";

            return;
        }

        firebaseUser = user;
        startTimers();
    });
}

// Leaving this page only stops its local timers.
// It does NOT close the server-side attendance session.
window.addEventListener("beforeunload", stopTimers);

// Restart local timers if the browser restores this page from its cache.
window.addEventListener("pageshow", () => {
    if (firebaseUser && !sessionClosed) {
        startTimers();
    }
});