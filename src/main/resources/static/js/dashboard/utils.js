// utils.js — small helper functions reused by every other dashboard file.

import { openProtectedFile } from "./api.js"; // opens files that need the login token

export const $ = id => document.getElementById(id); // shortcut: $("x") = document.getElementById("x")

export function el(tag, className = "", text = "") { // creates an HTML element with optional class + text in one line
    const node = document.createElement(tag); // make the element, e.g. <div>

    if (className) node.className = className; // only set the class if one was given
    if (text) node.textContent = text; // only set the text if some was given (textContent is XSS-safe)

    return node; // give the finished element back
}

export function makeEmpty(message) { // creates the grey "empty state" paragraph (e.g. "No appeals yet")
    return el("p", "empty-state", message); // <p class="empty-state">message</p>
}

export function getStatusClass(status) { // maps an attendance status to its coloured badge CSS class
    const value = String(status || "").toLowerCase(); // normalise: null -> "", "Present" -> "present"

    if (value === "present") return "status status-present"; // green badge
    if (value === "absent") return "status status-absent"; // red badge
    if (value === "excused") return "status status-excused"; // blue badge

    return "status status-none"; // grey badge for anything else
}

export function getAppealStatusClass(status) { // same idea, but for appeal statuses (approved/rejected/pending)
    const value = String(status || "").toLowerCase(); // normalise the text

    if (value === "approved") return "status status-present"; // approved = green
    if (value === "rejected") return "status status-absent"; // rejected = red

    return "status status-none"; // pending/unknown = grey
}

export function formatDate(value) { // turns a date/timestamp from the backend into readable local text
    if (!value) return "Date unavailable"; // nothing to format

    const date = value?.toDate // Firestore Timestamp objects have a toDate() method
        ? value.toDate() // convert Firestore Timestamp -> JS Date
        : new Date(value); // otherwise treat it as an ISO string / number

    if (Number.isNaN(date.getTime())) { // the value wasn't a valid date
        return String(value); // show the raw value instead of "Invalid Date"
    }

    return date.toLocaleString(); // e.g. "1/2/2026, 10:00:00 AM" in the user's locale
}

function toDate(value) { // turns a backend date (Firestore Timestamp, ISO text or number) into a Date, or null
    if (!value) return null; // nothing to convert

    const date = value?.toDate ? value.toDate() : new Date(value); // Firestore Timestamp -> Date, otherwise parse it

    return Number.isNaN(date.getTime()) ? null : date; // null if it was not a valid date
}

export function formatSessionTimes(start, end) { // e.g. "Wed, 9 Dec 2026, 10:00 AM - 10:30 AM" (no seconds)
    const startDate = toDate(start); // when the session started
    const endDate = toDate(end); // when the session ended (null while it is still running)

    if (!startDate) return "Session time unavailable"; // no start time stored

    const dayOptions = { weekday: "short", day: "numeric", month: "short", year: "numeric" }; // "Wed, 9 Dec 2026"
    const timeOptions = { hour: "numeric", minute: "2-digit" }; // "10:00 AM" (no seconds)

    const day = date => date.toLocaleDateString([], dayOptions); // date part in the user's language
    const time = date => date.toLocaleTimeString([], timeOptions); // time part without seconds

    if (!endDate) { // no end time yet
        return `${day(startDate)}, ${time(startDate)}`; // show only the start
    }

    if (day(startDate) === day(endDate)) { // starts and ends on the same day (normal case)
        return `${day(startDate)}, ${time(startDate)} - ${time(endDate)}`; // one date, two times
    }

    return `${day(startDate)}, ${time(startDate)} - ${day(endDate)}, ${time(endDate)}`; // session ran past midnight
}

export function formatPercent(value) { // formats a number as "88%" or "--" when missing
    return value == null ? "--" : `${value}%`; // == null catches both null and undefined
}

export function escapeHtml(value) { // makes text safe to put inside an HTML string (used by the PDF report)
    return String(value ?? "").replace(/[&<>"']/g, character => ({ // find each dangerous character
        "&": "&amp;", // & -> &amp;
        "<": "&lt;", // < -> &lt;
        ">": "&gt;", // > -> &gt;
        '"': "&quot;", // " -> &quot;
        "'": "&#39;" // ' -> &#39;
    })[character]); // look up the safe replacement
}

export function sectionLabel(section) { // builds a label like "CSC1024 - G1" for a section
    return `${section.courseId || "Course"} - ${section.groupNumber || "Section"}`; // fall back to generic words if missing
}

export function createTable(headers) { // builds an empty scrollable table with a header row
    const wrapper = el("div", "records-table-wrapper"); // outer div makes the table scroll sideways on phones
    const table = el("table", "records-table"); // the table itself
    const thead = el("thead"); // header section
    const headerRow = el("tr"); // the single header row

    headers.forEach(label => headerRow.appendChild(el("th", "", label))); // one <th> per column title
    thead.appendChild(headerRow); // put the row inside <thead>

    const tbody = el("tbody"); // body section — the caller adds rows here

    table.append(thead, tbody); // assemble the table
    wrapper.appendChild(table); // put the table inside the wrapper

    return { wrapper, tbody }; // caller appends `wrapper` to the page and rows to `tbody`
}

export function createDocumentLink(url, spacing = {}) { // creates the "View supporting document" link
    const link = el("a", "", "View supporting document"); // <a> with the link text

    link.href = url; // where the link goes (the uploaded file)

    if (url.startsWith("/api/")) { // a file on our own server: it is protected, so it must be fetched with the login token
        link.href = "#"; // a plain link cannot send the token
        link.addEventListener("click", event => { // when the link is clicked...
            event.preventDefault(); // ...do not follow the "#"
            openProtectedFile(url); // ...fetch the file with the token and show it in a new tab
        });
    }

    link.target = "_blank"; // open in a new tab
    link.rel = "noopener noreferrer"; // security: new tab can't access this page
    link.style.display = "block"; // put the link on its own line
    Object.assign(link.style, spacing); // apply extra margin passed in, e.g. { marginTop: "12px" }

    return link; // give the link back
}