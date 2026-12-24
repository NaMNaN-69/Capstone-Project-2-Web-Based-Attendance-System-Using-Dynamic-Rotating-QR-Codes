// Displays student attendance statistics, course sections and recent check-ins.

import { apiRequest } from "./api.js";
import {
    $,
    el,
    makeEmpty,
    getStatusClass,
    formatSessionTimes,
    formatPercent
} from "./utils.js";
import { openAppealForm } from "./student-appeals.js";

let appealedRecordIds = new Set(); // Stores attendance records that already have appeals.

export async function loadStudentAttendance() {
    const overallValue = $("overallAttendanceValue");
    const pendingValue = $("pendingAppealsValue");
    const classesContainer = $("studentClassesContainer");
    const recentContainer = $("recentCheckinsContainer");

    classesContainer.replaceChildren(
        makeEmpty("Loading your course sections...")
    );
    recentContainer.replaceChildren(
        makeEmpty("Loading attendance records...")
    );

    overallValue.textContent = "--";
    pendingValue.textContent = "--";

    try {
        const data = await apiRequest("/api/attendance/my-classes");

        overallValue.textContent = formatPercent(data.overallPercentage);
        pendingValue.textContent = data.pendingAppeals ?? 0;

        renderRecentCheckins(
            data.recentCheckins || data.recentAttendance || []
        );

        await loadAppealedRecordIds();
        renderStudentClasses(data.classes || []);

    } catch (error) {
        console.error("Student attendance error:", error);

        classesContainer.textContent = error.message;
        recentContainer.textContent = "Unable to load attendance records.";
    }
}

async function loadAppealedRecordIds() {
    try {
        const appeals = await apiRequest("/api/appeals/my");

        appealedRecordIds = new Set(
            (Array.isArray(appeals) ? appeals : [])
                .map(appeal => String(appeal.attendanceRecordId || ""))
                .filter(Boolean)
        );
    } catch (error) {
        console.error("Unable to load submitted appeals:", error);
    }
}

function renderStudentClasses(classes) {
    const container = $("studentClassesContainer");

    container.innerHTML = "";

    if (!classes.length) {
        container.appendChild(
            makeEmpty("You are not currently enrolled in any classes.")
        );
        return;
    }

    const list = el("div", "course-list");

    classes.forEach(classData => list.appendChild(createClassCard(classData)));

    container.appendChild(list);
}

function createClassCard(classData) {
    const courseLabel =
        `${classData.courseName || classData.courseId || "Course"} - ` +
        `${classData.groupNumber || "Section"}`;

    const card = el("div", "course-card");

    const top = el("div", "course-top");

    const statusBox = el("div", "course-status");
    statusBox.append(
        el("span", "course-status-label", "Recent class status"),
        el(
            "span",
            getStatusClass(classData.latestStatus),
            classData.latestStatus || "No records"
        )
    );

    top.append(
        el("div", "course-title", courseLabel),
        statusBox
    );

    const details = el(
        "div",
        "course-details",
        `${classData.classType || "Class"} | ${classData.semester || ""}`
    );

    const sectionHeading = el("p", "muted", "Section Attendance");
    sectionHeading.style.margin = "15px 0 0";

    const percentage = el("h2", "", formatPercent(classData.percentage));
    percentage.style.color = "#092b75";
    percentage.style.margin = "5px 0";

    const count = el(
        "p",
        "muted",
        `${classData.presentSessions ?? 0} attended / ` +
        `${classData.totalSessions ?? 0} sessions`
    );

    const courseHeading = el("p", "muted", "Overall Course Attendance");
    courseHeading.style.margin = "15px 0 5px";

    const coursePercentage = el(
        "h3",
        "",
        formatPercent(classData.coursePercentage)
    );
    coursePercentage.style.color = "#2563a6";
    coursePercentage.style.margin = "0 0 5px";

    const courseCount = el(
        "p",
        "muted",
        classData.courseTotalSessions == null
            ? ""
            : `${classData.coursePresentSessions} attended / ` +
            `${classData.courseTotalSessions} sessions across this course`
    );

    card.append(
        top,
        details,
        sectionHeading,
        percentage,
        count,
        courseHeading,
        coursePercentage,
        courseCount,
        createCardBottom(classData, courseLabel)
    );

    return card;
}

function createCardBottom(classData, courseLabel) {
    const bottom = el("div", "course-bottom");

    const canAppeal =
        String(classData.latestStatus || "").toLowerCase() === "absent" &&
        classData.latestAttendanceRecordId;

    if (!canAppeal) {
        bottom.appendChild(el("span", "muted", " "));
        return bottom;
    }

    const appealButton = el("button", "primary-button", "Appeal");

    appealButton.addEventListener("click", () => {
        const recordId = String(classData.latestAttendanceRecordId);

        if (appealedRecordIds.has(recordId)) {
            alert(
                "You have already submitted an appeal for this attendance session."
            );
            return;
        }

        openAppealForm(recordId, courseLabel);
    });

    bottom.appendChild(appealButton);

    return bottom;
}

function renderRecentCheckins(records) {
    const container = $("recentCheckinsContainer");

    container.innerHTML = "";

    if (!records.length) {
        container.appendChild(
            makeEmpty("No attendance records are available yet.")
        );
        return;
    }

    const list = el("div", "recent-list");

    records.forEach(record => {
        const left = el("div");
        left.append(
            el("strong", "", record.courseName || record.courseId || "Course"),
            el(
                "p",
                "muted",
                formatSessionTimes(record.sessionDate, record.sessionEndTime)
            )
        );

        const status = el(
            "span",
            getStatusClass(record.attendanceStatus),
            record.attendanceStatus || "Unknown"
        );

        const row = el("div", "recent-row");
        row.append(left, status);

        const item = el("div", "recent-item");
        item.appendChild(row);

        list.appendChild(item);
    });

    container.appendChild(list);
}