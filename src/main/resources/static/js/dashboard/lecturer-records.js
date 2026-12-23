// lecturer-records.js — lecturer's "Attendance Record" tab: pick a class, see every student's attendance %.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { $, formatPercent, sectionLabel, el, createTable } from "./utils.js"; // shared helpers

export async function loadLecturerStudentRecords() { // fills the class dropdown when the tab opens
    const select = $("lecturerSectionSelect"); // the class dropdown
    const message = $("lecturerRecordsMessage"); // status text
    const container = $("lecturerRecordsContainer"); // where the table goes

    select.innerHTML = '<option value="">Loading classes...</option>'; // temporary option
    message.textContent = "Loading your classes..."; // feedback
    container.innerHTML = ""; // clear old table

    try {
        const sections = await apiRequest("/api/sessions/my-sections"); // GET the lecturer's sections

        if (!Array.isArray(sections) || sections.length === 0) { // none assigned
            select.innerHTML = '<option value="">No assigned classes</option>'; // dropdown text
            message.textContent = "No classes are assigned to you."; // tell the lecturer
            return; // done
        }

        select.innerHTML = '<option value="">Select a class</option>'; // first (empty) choice

        sections.forEach(section => { // one option per section
            const option = el("option", "", sectionLabel(section)); // visible text e.g. "CSC1 - G1"
            option.value = section.sectionId; // value = section id
            select.appendChild(option); // add to the dropdown
        });

        select.onchange = () => showSectionRecords(select.value, message, container); // when a class is chosen, load its records

        message.textContent = "Select a class to view student records."; // instruction

    } catch (error) { // request failed
        message.textContent = error.message; // show the error
    }
}

async function showSectionRecords(sectionId, message, container) { // loads + shows the students of the chosen class
    container.innerHTML = ""; // clear the old table

    if (!sectionId) { // the empty option was chosen
        message.textContent = "Select a class to view student records."; // instruction
        return; // done
    }

    message.textContent = "Loading student records..."; // feedback

    try {
        const data = await apiRequest( // GET students of this section
            `/api/attendance/section/${encodeURIComponent(sectionId)}/students`
        );

        renderStudentRecords(data, message, container); // draw the table

    } catch (error) { // request failed
        message.textContent = error.message; // show the error
    }
}

function renderStudentRecords(data, message, container) { // draws the table: student, attended/total, percentage
    container.innerHTML = ""; // clear old content

    const students = data.students || []; // student list (empty if missing)

    if (!students.length) { // nobody enrolled
        message.textContent = "There are no enrolled students in this class."; // tell the lecturer
        return; // done
    }

    message.textContent = `${students.length} enrolled student(s).`; // show how many

    const { wrapper, tbody } = createTable([ // empty table with these columns
        "Student",
        "Attended Sessions",
        "Attendance"
    ]);

    students.forEach(student => { // one row per student
        const row = el("tr"); // the row

        row.append(
            el("td", "", student.studentName || student.studentId), // name (fallback: id)
            el(
                "td",
                "",
                `${student.presentSessions ?? 0} / ${student.totalSessions ?? 0}` // e.g. "8 / 10"
            ),
            el("td", "", formatPercent(student.percentage)) // e.g. "80%"
        );

        tbody.appendChild(row); // add the row to the table
    });

    container.appendChild(wrapper); // put the table on the page
}