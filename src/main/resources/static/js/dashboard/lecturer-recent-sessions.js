// Handles recent attendance sessions and attendance report export.

import { apiRequest } from "./api.js";
import {
    $,
    el,
    formatDate,
    getStatusClass,
    sectionLabel,
    createTable
} from "./utils.js";
import { generateSessionPdf } from "./pdf-export.js";

const STATUS_OPTIONS = ["Present", "Excused", "Absent"]; // Available attendance statuses.

export async function loadLecturerRecentSessions() {
    const message = $("lecturerRecentSessionsMessage");
    const container = $("lecturerRecentSessionsContainer");

    message.textContent = "Loading recent sessions...";
    container.innerHTML = "";

    try {
        const sections = await apiRequest("/api/sessions/my-sections");

        if (!Array.isArray(sections) || sections.length === 0) {
            message.textContent = "No assigned classes were found.";
            return;
        }

        const sessionsPerSection = await Promise.all(
            sections.map(async section => {
                const sessions = await apiRequest(
                    `/api/attendance/section/${encodeURIComponent(section.sectionId)}/sessions`
                );

                return (sessions || []).map(session => ({
                    ...session,
                    courseId: section.courseId,
                    groupNumber: section.groupNumber,
                    classType: section.classType,
                    semester: section.semester
                }));
            })
        );

        const allSessions = sessionsPerSection.flat();

        allSessions.sort(
            (a, b) =>
                new Date(b.sessionDate || 0) - new Date(a.sessionDate || 0)
        );

        if (allSessions.length === 0) {
            message.textContent = "There are no previous sessions yet.";
            return;
        }

        message.textContent =
            `${allSessions.length} session(s) found across your assigned classes.`;

        allSessions.forEach(session => {
            container.appendChild(createSessionCard(session));
        });

    } catch (error) {
        message.textContent =
            error.message || "Failed to load recent sessions.";
    }
}

async function fetchSessionStudents(sessionId) {
    const response = await apiRequest(
        `/api/attendance/sessions/${encodeURIComponent(sessionId)}`
    );

    return Array.isArray(response)
        ? response
        : response.students ||
        response.records ||
        response.attendanceRecords ||
        [];
}

function createSessionCard(session) {
    const card = el("div", "course-card");

    const title = el("strong", "", sectionLabel(session));
    const date = el("p", "muted", `Date: ${formatDate(session.sessionDate)}`);
    const id = el("p", "muted", `Session ID: ${session.sessionId}`);
    const status = el(
        "p",
        "muted",
        `Session status: ${session.sessionStatus || "Unknown"}`
    );

    const details = el("div", "session-attendance-details");
    details.hidden = true;

    const detailsMessage = el("p", "muted");
    const studentsContainer = el("div");

    details.append(detailsMessage, studentsContainer);

    const actions = el("div", "button-row");
    actions.append(
        createViewButton(session, details, detailsMessage, studentsContainer),
        createExportButton(session)
    );

    card.append(title, date, id, status, actions, details);

    return card;
}

function createViewButton(session, details, detailsMessage, studentsContainer) {
    const button = el("button", "primary-button", "View Attendance");
    button.type = "button";

    let loaded = false;
    let loading = false;

    button.addEventListener("click", async () => {
        if (!details.hidden) {
            details.hidden = true;
            button.textContent = "View Attendance";
            return;
        }

        details.hidden = false;
        button.textContent = "Hide Attendance";

        if (loaded || loading) return;

        loading = true;
        detailsMessage.textContent = "Loading attendance...";
        studentsContainer.innerHTML = "";

        try {
            const students = await fetchSessionStudents(session.sessionId);

            renderSessionStudents(
                session.sessionId,
                students,
                detailsMessage,
                studentsContainer
            );

            loaded = true;

        } catch (error) {
            detailsMessage.textContent =
                error.message || "Failed to load attendance.";

        } finally {
            loading = false;
        }
    });

    return button;
}

function createExportButton(session) {
    const button = el("button", "secondary-button", "Export PDF");
    button.type = "button";

    button.addEventListener("click", async () => {
        const printWindow = window.open("", "_blank");

        if (!printWindow) {
            alert("Please allow pop-ups to export the attendance PDF.");
            return;
        }

        button.disabled = true;
        button.textContent = "Preparing PDF...";

        try {
            const students = await fetchSessionStudents(session.sessionId);

            generateSessionPdf(printWindow, session, students);

        } catch (error) {
            printWindow.close();

            alert(error.message || "Unable to export attendance report.");

        } finally {
            button.disabled = false;
            button.textContent = "Export PDF";
        }
    });

    return button;
}

function renderSessionStudents(sessionId, students, message, container) {
    container.innerHTML = "";

    if (students.length === 0) {
        message.textContent = "There are no enrolled students in this session.";
        return;
    }

    message.textContent =
        `${students.length} enrolled student(s). You can update their attendance below.`;

    const { wrapper, tbody } = createTable([
        "Student",
        "Current Status",
        "Change Status",
        "Action"
    ]);

    students.forEach(student => {
        tbody.appendChild(createStudentRow(sessionId, student));
    });

    container.appendChild(wrapper);
}

function createStudentRow(sessionId, student) {
    const row = el("tr");

    const nameCell = el("td", "", student.studentName || student.studentId);

    const currentStatus = el(
        "span",
        getStatusClass(student.attendanceStatus),
        student.attendanceStatus || "Absent"
    );

    const currentCell = el("td");
    currentCell.appendChild(currentStatus);

    const select = el("select", "record-select");
    select.style.margin = "0";
    select.style.minWidth = "130px";

    STATUS_OPTIONS.forEach(status => {
        const option = el("option", "", status);
        option.value = status;
        select.appendChild(option);
    });

    select.value = student.attendanceStatus || "Absent";

    const selectCell = el("td");
    selectCell.appendChild(select);

    const saveButton = el("button", "primary-button", "Save");
    saveButton.type = "button";

    saveButton.addEventListener("click", async () => {
        const newStatus = select.value;

        if (newStatus === student.attendanceStatus) return;

        saveButton.disabled = true;
        saveButton.textContent = "Saving...";

        try {
            await apiRequest(
                `/api/attendance/sessions/${encodeURIComponent(sessionId)}` +
                `/students/${encodeURIComponent(student.studentId)}/status`,
                {
                    method: "POST",
                    body: JSON.stringify({ status: newStatus })
                }
            );

            student.attendanceStatus = newStatus;

            currentStatus.textContent = newStatus;
            currentStatus.className = getStatusClass(newStatus);

            saveButton.textContent = "Saved";

        } catch (error) {
            alert(error.message);
            saveButton.textContent = "Save";

        } finally {
            saveButton.disabled = false;
        }
    });

    const actionCell = el("td");
    actionCell.appendChild(saveButton);

    row.append(nameCell, currentCell, selectCell, actionCell);

    return row;
}