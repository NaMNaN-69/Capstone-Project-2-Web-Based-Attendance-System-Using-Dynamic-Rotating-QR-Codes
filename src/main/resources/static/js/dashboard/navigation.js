// Handles dashboard navigation and section switching.

import { $ } from "./utils.js";

const navigation = $("navigation");
const sidebar = $("sidebar");
const pageTitle = $("pageTitle");

const sectionLoaders = new Map(); // Stores the loader function for each dashboard section.

export function showSection(sectionId, button) {
    document.querySelectorAll(".section").forEach(section => {
        section.classList.remove("active");
    });

    document.querySelectorAll(".nav-button").forEach(navButton => {
        navButton.classList.remove("active");
    });

    const section = $(sectionId);

    if (!section) return;

    section.classList.add("active");

    if (button) {
        button.classList.add("active");
        pageTitle.textContent = button.textContent.trim();
    }

    sidebar.classList.remove("open");

    sectionLoaders.get(sectionId)?.();
}

export function goToSection(sectionId) {
    const button = navigation.querySelector(`[data-section="${sectionId}"]`);

    showSection(sectionId, button);
}

export function buildNavigation(menu) {
    navigation.innerHTML = "";
    sectionLoaders.clear();

    menu.forEach(item => sectionLoaders.set(item.id, item.onShow));

    menu.forEach((item, index) => {
        const button = document.createElement("button");

        button.type = "button";
        button.className = "nav-button";
        button.textContent = item.label;
        button.dataset.section = item.id;

        button.addEventListener("click", () => showSection(item.id, button));

        navigation.appendChild(button);

        if (index === 0) {
            showSection(item.id, button);
        }
    });
}

export function toggleSidebar() {
    sidebar.classList.toggle("open");
}