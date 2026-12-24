// Displays attendance records and percentages for the lecturer's sections.

import { apiRequest } from "./api.js";
import { $, formatPercent, sectionLabel, el, createTable } from "./utils.js";

export async function loadLecturerStudentRecords() {
    const select = $("lecturerSectionSelect");
    const message = $("lecturerRecordsMessage");
    const container = $("lecturerRecordsContainer");

    select.innerHTML = '<option value="">Loading classes...</option>';
    message.textContent = "Loading your classes...";
    container.innerHTML = "";

    try {
        const sections = await apiRequest("/api/sessions/my-sections");

        if (!Array.isArray(sections) || sections.length === 0) {
            select.innerHTML = '<option value="">No assigned classes</option>';
            message.textContent = "No classes are assigned to you.";
            return;
        }

        select.innerHTML = '<option value="">Select a class</option>';

        sections.forEach(section => {
            const option = el("option", "", sectionLabel(section));
            option.value = section.sectionId;
            select.appendChild(option);
        });

        select.onchange = () => showSectionRecords(select.value, message, container);

        message.textContent = "Select a class to view student records.";

    } catch (error) {
        message.textContent = error.message;
    }
}

async function showSectionRecords(sectionId, message, container) {
    container.innerHTML = "";

    if (!sectionId) {
        message.textContent = "Select a class to view student records.";
        return;
    }

    message.textContent = "Loading student records...";

    try {
        const data = await apiRequest(
            `/api/attendance/section/${encodeURIComponent(sectionId)}/students`
        );

        renderStudentRecords(data, message, container);

    } catch (error) {
        message.textContent = error.message;
    }
}

function renderStudentRecords(data, message, container) {
    container.innerHTML = "";

    const students = data.students || [];

    if (!students.length) {
        message.textContent = "There are no enrolled students in this class.";
        return;
    }

    message.textContent = `${students.length} enrolled student(s).`;

    const { wrapper, tbody } = createTable([
        "Student",
        "Attended Sessions",
        "Attendance"
    ]);

    students.forEach(student => {
        const row = el("tr");

        row.append(
            el("td", "", student.studentName || student.studentId),
            el(
                "td",
                "",
                `${student.presentSessions ?? 0} / ${student.totalSessions ?? 0}`
            ),
            el("td", "", formatPercent(student.percentage))
        );

        tbody.appendChild(row);
    });

    container.appendChild(wrapper);
}