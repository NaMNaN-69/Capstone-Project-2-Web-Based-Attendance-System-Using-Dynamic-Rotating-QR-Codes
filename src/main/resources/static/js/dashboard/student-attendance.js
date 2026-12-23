// student-attendance.js — the student's "Dashboard" tab: overall %, course cards, recent attendance.

import { apiRequest } from "./api.js"; // sends requests to the backend
import { // helper functions from utils.js
    $, // getElementById shortcut
    el, // element creator
    makeEmpty, // grey "empty" paragraph
    getStatusClass, // status -> badge colour class
    formatSessionTimes, // "Wed, 9 Dec 2026, 10:00 AM - 10:30 AM"
    formatPercent // "88%" or "--"
} from "./utils.js";
import { openAppealForm } from "./student-appeals.js"; // used by the Appeal button on a course card

let appealedRecordIds = new Set(); // attendance record IDs the student already appealed (to block duplicates)

export async function loadStudentAttendance() { // loads and shows everything on the student dashboard tab
    const overallValue = $("overallAttendanceValue"); // the big "Overall Attendance" number
    const pendingValue = $("pendingAppealsValue"); // the "Appeals Pending" number
    const classesContainer = $("studentClassesContainer"); // where course cards go
    const recentContainer = $("recentCheckinsContainer"); // where recent attendance goes

    classesContainer.replaceChildren( // replace everything inside with a loading text
        makeEmpty("Loading your course sections...") // temporary message
    );
    recentContainer.replaceChildren( // same for the recent list
        makeEmpty("Loading attendance records...") // temporary message
    );

    overallValue.textContent = "--"; // reset while loading
    pendingValue.textContent = "--"; // reset while loading

    try {
        const data = await apiRequest("/api/attendance/my-classes"); // GET the student's classes + attendance

        overallValue.textContent = formatPercent(data.overallPercentage); // show overall attendance %
        pendingValue.textContent = data.pendingAppeals ?? 0; // show pending appeals count (0 if missing)

        renderRecentCheckins( // draw the recent attendance list
            data.recentCheckins || data.recentAttendance || [] // backend may use either field name
        );

        await loadAppealedRecordIds(); // fetch appeals first so the Appeal button knows what is already appealed
        renderStudentClasses(data.classes || []); // draw the course cards

    } catch (error) { // the main request failed
        console.error("Student attendance error:", error); // log for debugging

        classesContainer.textContent = error.message; // show the error where the courses would be
        recentContainer.textContent = "Unable to load attendance records."; // generic error for the recent list
    }
}

async function loadAppealedRecordIds() { // fills appealedRecordIds from the backend (failure is non-fatal)
    try {
        const appeals = await apiRequest("/api/appeals/my"); // GET this student's submitted appeals

        appealedRecordIds = new Set( // Set = fast "has this id?" lookups
            (Array.isArray(appeals) ? appeals : []) // make sure we have an array
                .map(appeal => String(appeal.attendanceRecordId || "")) // take each appeal's record id as text
                .filter(Boolean) // drop empty ids
        );
    } catch (error) { // if this fails…
        console.error("Unable to load submitted appeals:", error); // …just log it; the dashboard still works
    }
}

// -----------------------------------------------------
// Course cards
// -----------------------------------------------------

function renderStudentClasses(classes) { // draws all course cards (or an empty message)
    const container = $("studentClassesContainer"); // where the cards go

    container.innerHTML = ""; // clear the loading text

    if (!classes.length) { // no enrolled classes
        container.appendChild( // show a message instead
            makeEmpty("You are not currently enrolled in any classes.") // empty-state text
        );
        return; // nothing more to draw
    }

    const list = el("div", "course-list"); // wrapper that stacks the cards

    classes.forEach(classData => list.appendChild(createClassCard(classData))); // one card per class

    container.appendChild(list); // put the list on the page
}

function createClassCard(classData) { // builds ONE course card (title, status, percentages, Appeal button)
    const courseLabel = // text like "Software Engineering - G1"
        `${classData.courseName || classData.courseId || "Course"} - ` + // course name, else id, else "Course"
        `${classData.groupNumber || "Section"}`; // group number, else "Section"

    const card = el("div", "course-card"); // the card container

    const top = el("div", "course-top"); // top row: title on left, status on right

    const statusBox = el("div", "course-status"); // right side: a small label above the status badge
    statusBox.append(
        el("span", "course-status-label", "Recent class status"), // the label
        el( // the status badge (Present / Absent / Excused)
            "span", // inline badge
            getStatusClass(classData.latestStatus), // colour by status
            classData.latestStatus || "No records" // text of the latest status
        )
    );

    top.append(
        el("div", "course-title", courseLabel), // the title
        statusBox // label + badge
    );

    const details = el( // small grey line under the title
        "div",
        "course-details",
        `${classData.classType || "Class"} | ${classData.semester || ""}` // e.g. "Lecture | Sem 1"
    );

    const sectionHeading = el("p", "muted", "Section Attendance"); // label for this section's %
    sectionHeading.style.margin = "15px 0 0"; // spacing above

    const percentage = el("h2", "", formatPercent(classData.percentage)); // big section attendance %
    percentage.style.color = "#092b75"; // dark blue
    percentage.style.margin = "5px 0"; // spacing

    const count = el( // "1 attended / 2 sessions"
        "p",
        "muted",
        `${classData.presentSessions ?? 0} attended / ` + // sessions attended
        `${classData.totalSessions ?? 0} sessions` // total sessions held
    );

    const courseHeading = el("p", "muted", "Overall Course Attendance"); // label for lecture + tutorial combined
    courseHeading.style.margin = "15px 0 5px"; // spacing

    const coursePercentage = el( // combined course %
        "h3",
        "",
        formatPercent(classData.coursePercentage) // "60%" or "--"
    );
    coursePercentage.style.color = "#2563a6"; // lighter blue
    coursePercentage.style.margin = "0 0 5px"; // spacing

    const courseCount = el( // "3 attended / 5 sessions across this course"
        "p",
        "muted",
        classData.courseTotalSessions == null // backend didn't send course totals
            ? "" // so show nothing
            : `${classData.coursePresentSessions} attended / ` + // course sessions attended
            `${classData.courseTotalSessions} sessions across this course` // course sessions total
    );

    card.append( // assemble the card in display order
        top, // title + badge
        details, // class type | semester
        sectionHeading, // "Section Attendance"
        percentage, // section %
        count, // section counts
        courseHeading, // "Overall Course Attendance"
        coursePercentage, // course %
        courseCount, // course counts
        createCardBottom(classData, courseLabel) // Appeal button area
    );

    return card; // give the card back
}

function createCardBottom(classData, courseLabel) { // builds the bottom row; shows an Appeal button only if absent
    const bottom = el("div", "course-bottom"); // bottom row container

    const canAppeal = // true only when the latest record is Absent AND has an id to appeal against
        String(classData.latestStatus || "").toLowerCase() === "absent" && // latest status is absent
        classData.latestAttendanceRecordId; // and we know which record

    if (!canAppeal) { // no appeal possible
        bottom.appendChild(el("span", "muted", " ")); // empty spacer keeps the layout the same
        return bottom; // done
    }

    const appealButton = el("button", "primary-button", "Appeal"); // the Appeal button

    appealButton.addEventListener("click", () => { // when the student clicks Appeal
        const recordId = String(classData.latestAttendanceRecordId); // the record being appealed (as text)

        if (appealedRecordIds.has(recordId)) { // already appealed this one
            alert( // tell the student
                "You have already submitted an appeal for this attendance session."
            );
            return; // don't open the form again
        }

        openAppealForm(recordId, courseLabel); // fill the form and jump to the My Appeals tab
    });

    bottom.appendChild(appealButton); // add the button to the row

    return bottom; // give the row back
}

// -----------------------------------------------------
// Recent attendance
// -----------------------------------------------------

function renderRecentCheckins(records) { // draws the "Recent Attendance" list
    const container = $("recentCheckinsContainer"); // where the list goes

    container.innerHTML = ""; // clear the loading text

    if (!records.length) { // nothing recorded yet
        container.appendChild( // show an empty message
            makeEmpty("No attendance records are available yet.") // empty-state text
        );
        return; // nothing more to draw
    }

    const list = el("div", "recent-list"); // wrapper that stacks the items

    records.forEach(record => { // one item per record
        const left = el("div"); // left side: course name + date
        left.append(
            el("strong", "", record.courseName || record.courseId || "Course"), // course name (bold)
            el( // session date and start - end time under it (no seconds)
                "p",
                "muted",
                formatSessionTimes(record.sessionDate, record.sessionEndTime) // e.g. "Wed, 9 Dec 2026, 10:00 AM - 10:30 AM"
            )
        );

        const status = el( // right side: status badge
            "span",
            getStatusClass(record.attendanceStatus), // colour by status
            record.attendanceStatus || "Unknown" // status text
        );

        const row = el("div", "recent-row"); // row layout (left + right)
        row.append(left, status); // put both in the row

        const item = el("div", "recent-item"); // white card around the row
        item.appendChild(row); // put the row inside the card

        list.appendChild(item); // add the card to the list
    });

    container.appendChild(list); // put the list on the page
}