// navigation.js — sidebar buttons. Switches sections on the SAME page (no page reload).

import { $ } from "./utils.js"; // the getElementById shortcut

const navigation = $("navigation"); // the <nav> where menu buttons are inserted
const sidebar = $("sidebar"); // the sidebar (needed to close it on mobile)
const pageTitle = $("pageTitle"); // the title text in the top bar

const sectionLoaders = new Map(); // remembers: section id -> function that loads its data

export function showSection(sectionId, button) { // shows one section, hides the others, highlights the button, loads data
    document.querySelectorAll(".section").forEach(section => { // go through every section on the page
        section.classList.remove("active"); // hide it (CSS only shows .section.active)
    });

    document.querySelectorAll(".nav-button").forEach(navButton => { // go through every sidebar button
        navButton.classList.remove("active"); // remove the highlight
    });

    const section = $(sectionId); // find the section we want to show

    if (!section) return; // unknown id — do nothing

    section.classList.add("active"); // make it visible

    if (button) { // a button was provided
        button.classList.add("active"); // highlight it
        pageTitle.textContent = button.textContent.trim(); // top bar title = button label
    }

    sidebar.classList.remove("open"); // close the sidebar on mobile after choosing

    sectionLoaders.get(sectionId)?.(); // run this section's loader if it has one (fetches fresh data)
}

export function goToSection(sectionId) { // switches to a section from code (not from a click), e.g. after pressing Appeal
    const button = navigation.querySelector(`[data-section="${sectionId}"]`); // find the matching sidebar button

    showSection(sectionId, button); // reuse showSection so the highlight + loader still happen
}

export function buildNavigation(menu) { // creates the sidebar buttons from a menu list
    navigation.innerHTML = ""; // clear old buttons
    sectionLoaders.clear(); // clear old loaders

    menu.forEach(item => sectionLoaders.set(item.id, item.onShow)); // register each section's loader first

    menu.forEach((item, index) => { // now make one button per menu item
        const button = document.createElement("button"); // create the button

        button.type = "button"; // plain button (not a form submit)
        button.className = "nav-button"; // CSS styling
        button.textContent = item.label; // visible text, e.g. "Check In"
        button.dataset.section = item.id; // store the section id in data-section (used by goToSection)

        button.addEventListener("click", () => showSection(item.id, button)); // clicking switches section

        navigation.appendChild(button); // add the button to the sidebar

        if (index === 0) { // the first menu item…
            showSection(item.id, button); // …is opened automatically
        }
    });
}

export function toggleSidebar() { // opens/closes the sidebar (mobile ☰ button)
    sidebar.classList.toggle("open"); // add "open" if missing, remove if present
}