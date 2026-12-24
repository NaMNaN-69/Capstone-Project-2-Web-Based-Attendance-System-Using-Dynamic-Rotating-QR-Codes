// Provides shared helper functions for dashboard components.

import { openProtectedFile } from "./api.js";

export const $ = id => document.getElementById(id);

export function el(tag, className = "", text = "") {
    const node = document.createElement(tag);

    if (className) node.className = className;
    if (text) node.textContent = text;

    return node;
}

export function makeEmpty(message) {
    return el("p", "empty-state", message);
}

export function getStatusClass(status) {
    const value = String(status || "").toLowerCase();

    if (value === "present") return "status status-present";
    if (value === "absent") return "status status-absent";
    if (value === "excused") return "status status-excused";

    return "status status-none";
}

export function getAppealStatusClass(status) {
    const value = String(status || "").toLowerCase();

    if (value === "approved") return "status status-present";
    if (value === "rejected") return "status status-absent";

    return "status status-none";
}

export function formatDate(value) {
    if (!value) return "Date unavailable";

    const date = value?.toDate
        ? value.toDate()
        : new Date(value);

    if (Number.isNaN(date.getTime())) {
        return String(value);
    }

    return date.toLocaleString();
}

function toDate(value) {
    if (!value) return null;

    const date = value?.toDate ? value.toDate() : new Date(value);

    return Number.isNaN(date.getTime()) ? null : date;
}

export function formatSessionTimes(start, end) {
    const startDate = toDate(start);
    const endDate = toDate(end);

    if (!startDate) return "Session time unavailable";

    const dayOptions = {
        weekday: "short",
        day: "numeric",
        month: "short",
        year: "numeric"
    };
    const timeOptions = {
        hour: "numeric",
        minute: "2-digit"
    };

    const day = date => date.toLocaleDateString([], dayOptions);
    const time = date => date.toLocaleTimeString([], timeOptions);

    if (!endDate) {
        return `${day(startDate)}, ${time(startDate)}`;
    }

    if (day(startDate) === day(endDate)) {
        return `${day(startDate)}, ${time(startDate)} - ${time(endDate)}`;
    }

    return `${day(startDate)}, ${time(startDate)} - ${day(endDate)}, ${time(endDate)}`;
}

export function formatPercent(value) {
    return value == null ? "--" : `${value}%`;
}

export function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#39;"
    })[character]);
}

export function sectionLabel(section) {
    return `${section.courseId || "Course"} - ${section.groupNumber || "Section"}`;
}

export function createTable(headers) {
    const wrapper = el("div", "records-table-wrapper");
    const table = el("table", "records-table");
    const thead = el("thead");
    const headerRow = el("tr");

    headers.forEach(label => headerRow.appendChild(el("th", "", label)));
    thead.appendChild(headerRow);

    const tbody = el("tbody");

    table.append(thead, tbody);
    wrapper.appendChild(table);

    return { wrapper, tbody };
}

export function createDocumentLink(url, spacing = {}) {
    const link = el("a", "", "View supporting document");

    link.href = url;

    if (url.startsWith("/api/")) {
        link.href = "#";
        link.addEventListener("click", event => {
            event.preventDefault();
            openProtectedFile(url);
        });
    }

    link.target = "_blank";
    link.rel = "noopener noreferrer";
    link.style.display = "block";
    Object.assign(link.style, spacing);

    return link;
}