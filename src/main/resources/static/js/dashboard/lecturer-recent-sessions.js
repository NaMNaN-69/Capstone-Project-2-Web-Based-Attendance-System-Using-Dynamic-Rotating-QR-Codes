// lecturer-recent-sessions.js — lecturer's "Manage Sessions" tab (bottom part): past sessions, edit attendance, export PDF.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { // helpers from utils.js
    $, // getElementById shortcut
    el, // element creator
    formatDate, // readable date
    getStatusClass, // status -> badge colour
    sectionLabel, // "CSC1 - G1" label
    createTable // empty table builder
} from "./utils.js";
import { generateSessionPdf } from "./pdf-export.js"; // builds the printable report

const STATUS_OPTIONS = ["Present", "Excused", "Absent"]; // choices in the "Change Status" dropdown

export async function loadLecturerRecentSessions() { // loads all sessions of all sections, newest first
    const message = $("lecturerRecentSessionsMessage"); // status text above the list
    const container = $("lecturerRecentSessionsContainer"); // where session cards go

    message.textContent = "Loading recent sessions..."; // feedback
    container.innerHTML = ""; // clear old cards

    try {
        const sections = await apiRequest("/api/sessions/my-sections"); // GET the lecturer's sections

        if (!Array.isArray(sections) || sections.length === 0) { // none assigned
            message.textContent = "No assigned classes were found."; // tell the lecturer
            return; // done
        }

        const sessionsPerSection = await Promise.all( // fetch every section's sessions at the same time (faster)
            sections.map(async section => { // for each section…
                const sessions = await apiRequest( // GET that section's sessions
                    `/api/attendance/section/${encodeURIComponent(section.sectionId)}/sessions`
                );

                return (sessions || []).map(session => ({ // add the section info onto each session
                    ...session, // keep the session fields
                    courseId: section.courseId, // which course
                    groupNumber: section.groupNumber, // which group
                    classType: section.classType, // lecture / tutorial
                    semester: section.semester // which semester
                }));
            })
        );

        const allSessions = sessionsPerSection.flat(); // merge the per-section arrays into one list

        allSessions.sort( // sort newest first
            (a, b) =>
                new Date(b.sessionDate || 0) - new Date(a.sessionDate || 0) // later date goes first
        );

        if (allSessions.length === 0) { // no sessions yet
            message.textContent = "There are no previous sessions yet."; // tell the lecturer
            return; // done
        }

        message.textContent = // show how many were found
            `${allSessions.length} session(s) found across your assigned classes.`;

        allSessions.forEach(session => { // one card per session
            container.appendChild(createSessionCard(session)); // build + add the card
        });

    } catch (error) { // request failed
        message.textContent = // show the error
            error.message || "Failed to load recent sessions.";
    }
}

async function fetchSessionStudents(sessionId) { // gets the student list (with statuses) of one session
    const response = await apiRequest( // GET the session's attendance
        `/api/attendance/sessions/${encodeURIComponent(sessionId)}`
    );

    return Array.isArray(response) // backend may return an array directly…
        ? response // …use it as is
        : response.students || // …or an object with students
        response.records || // …or records
        response.attendanceRecords || // …or attendanceRecords
        []; // nothing found
}

// -----------------------------------------------------
// Session card
// -----------------------------------------------------

function createSessionCard(session) { // builds ONE session card (info + View Attendance + Export PDF)
    const card = el("div", "course-card"); // card container

    const title = el("strong", "", sectionLabel(session)); // e.g. "CSC1024 - G1"
    const date = el("p", "muted", `Date: ${formatDate(session.sessionDate)}`); // session date
    const id = el("p", "muted", `Session ID: ${session.sessionId}`); // session id
    const status = el( // open / closed
        "p",
        "muted",
        `Session status: ${session.sessionStatus || "Unknown"}`
    );

    const details = el("div", "session-attendance-details"); // hidden area that shows the student table
    details.hidden = true; // collapsed by default

    const detailsMessage = el("p", "muted"); // message inside the area ("Loading...", counts)
    const studentsContainer = el("div"); // where the table goes

    details.append(detailsMessage, studentsContainer); // put both inside the area

    const actions = el("div", "button-row"); // row for the two buttons
    actions.append(
        createViewButton(session, details, detailsMessage, studentsContainer), // View/Hide Attendance
        createExportButton(session) // Export PDF
    );

    card.append(title, date, id, status, actions, details); // assemble the card

    return card; // give the card back
}

function createViewButton(session, details, detailsMessage, studentsContainer) { // the "View Attendance" toggle button
    const button = el("button", "primary-button", "View Attendance"); // the button
    button.type = "button"; // plain button

    let loaded = false; // true once the table was loaded successfully (so we don't reload)
    let loading = false; // true while a request is running (prevents double requests)

    button.addEventListener("click", async () => { // when clicked
        if (!details.hidden) { // the table is currently visible
            details.hidden = true; // hide it
            button.textContent = "View Attendance"; // reset label
            return; // done
        }

        details.hidden = false; // show the area
        button.textContent = "Hide Attendance"; // next click will hide

        if (loaded || loading) return; // already have the data (or fetching it) — nothing more to do

        loading = true; // mark request as running
        detailsMessage.textContent = "Loading attendance..."; // feedback
        studentsContainer.innerHTML = ""; // clear old table

        try {
            const students = await fetchSessionStudents(session.sessionId); // GET the students

            renderSessionStudents( // draw the editable table
                session.sessionId, // which session (needed to save changes)
                students, // the data
                detailsMessage, // where to show the count message
                studentsContainer // where to put the table
            );

            loaded = true; // remember that we loaded it

        } catch (error) { // request failed
            detailsMessage.textContent = // show the error (loaded stays false so a click retries)
                error.message || "Failed to load attendance.";

        } finally { // always runs
            loading = false; // request finished
        }
    });

    return button; // give the button back
}

function createExportButton(session) { // the "Export PDF" button
    const button = el("button", "secondary-button", "Export PDF"); // the button
    button.type = "button"; // plain button

    button.addEventListener("click", async () => { // when clicked
        const printWindow = window.open("", "_blank"); // open the popup NOW (before any await) or browsers block it

        if (!printWindow) { // popup was blocked
            alert("Please allow pop-ups to export the attendance PDF."); // tell the lecturer
            return; // stop
        }

        button.disabled = true; // prevent double-click
        button.textContent = "Preparing PDF..."; // feedback

        try {
            const students = await fetchSessionStudents(session.sessionId); // GET the students

            generateSessionPdf(printWindow, session, students); // write the report into the popup + print

        } catch (error) { // request failed
            printWindow.close(); // close the empty popup

            alert(error.message || "Unable to export attendance report."); // tell the lecturer

        } finally { // always runs
            button.disabled = false; // re-enable
            button.textContent = "Export PDF"; // restore label
        }
    });

    return button; // give the button back
}

// -----------------------------------------------------
// Editable attendance table
// -----------------------------------------------------

function renderSessionStudents(sessionId, students, message, container) { // draws the table where the lecturer can change statuses
    container.innerHTML = ""; // clear old content

    if (students.length === 0) { // nobody enrolled
        message.textContent = "There are no enrolled students in this session."; // tell the lecturer
        return; // done
    }

    message.textContent = // show how many students
        `${students.length} enrolled student(s). You can update their attendance below.`;

    const { wrapper, tbody } = createTable([ // empty table with these column titles
        "Student",
        "Current Status",
        "Change Status",
        "Action"
    ]);

    students.forEach(student => { // one row per student
        tbody.appendChild(createStudentRow(sessionId, student)); // build + add the row
    });

    container.appendChild(wrapper); // put the table on the page
}

function createStudentRow(sessionId, student) { // builds ONE table row: name, badge, dropdown, Save button
    const row = el("tr"); // the row

    const nameCell = el("td", "", student.studentName || student.studentId); // name (fallback: id)

    const currentStatus = el( // coloured badge showing the saved status
        "span",
        getStatusClass(student.attendanceStatus), // colour
        student.attendanceStatus || "Absent" // no record = Absent
    );

    const currentCell = el("td"); // cell for the badge
    currentCell.appendChild(currentStatus); // put the badge in it

    const select = el("select", "record-select"); // dropdown to choose a new status
    select.style.margin = "0"; // remove default margin
    select.style.minWidth = "130px"; // keep it wide enough

    STATUS_OPTIONS.forEach(status => { // one option per status
        const option = el("option", "", status); // visible text
        option.value = status; // value sent when saving
        select.appendChild(option); // add to the dropdown
    });

    select.value = student.attendanceStatus || "Absent"; // pre-select the current status

    const selectCell = el("td"); // cell for the dropdown
    selectCell.appendChild(select); // put the dropdown in it

    const saveButton = el("button", "primary-button", "Save"); // saves the new status
    saveButton.type = "button"; // plain button

    saveButton.addEventListener("click", async () => { // when clicked
        const newStatus = select.value; // the chosen status

        if (newStatus === student.attendanceStatus) return; // nothing changed — don't call the backend

        saveButton.disabled = true; // prevent double-click
        saveButton.textContent = "Saving..."; // feedback

        try {
            await apiRequest( // POST the new status
                `/api/attendance/sessions/${encodeURIComponent(sessionId)}` + // which session
                `/students/${encodeURIComponent(student.studentId)}/status`, // which student
                {
                    method: "POST", // update
                    body: JSON.stringify({ status: newStatus }) // new status as JSON
                }
            );

            student.attendanceStatus = newStatus; // update the local data too

            currentStatus.textContent = newStatus; // update the badge text
            currentStatus.className = getStatusClass(newStatus); // update the badge colour

            saveButton.textContent = "Saved"; // confirmation

        } catch (error) { // request failed
            alert(error.message); // tell the lecturer
            saveButton.textContent = "Save"; // restore label

        } finally { // always runs
            saveButton.disabled = false; // re-enable
        }
    });

    const actionCell = el("td"); // cell for the button
    actionCell.appendChild(saveButton); // put the button in it

    row.append(nameCell, currentCell, selectCell, actionCell); // assemble the row in column order

    return row; // give the row back
}