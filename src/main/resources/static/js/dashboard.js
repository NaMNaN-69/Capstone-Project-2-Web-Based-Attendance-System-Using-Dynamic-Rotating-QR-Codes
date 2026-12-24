// dashboard.js — ENTRY FILE (the only one dashboard.html loads). Handles login, role detection, menus, logout.

import { auth } from "./firebase.js"; // your Firebase auth object

import {
    onAuthStateChanged, // runs a function when login state changes
    signOut // logs the user out
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

import { $ } from "./dashboard/utils.js"; // getElementById shortcut
import { apiRequest, setCurrentUser } from "./dashboard/api.js"; // backend requests + remember logged-in user
import { buildNavigation, toggleSidebar } from "./dashboard/navigation.js"; // sidebar functions

import { loadStudentAttendance } from "./dashboard/student-attendance.js"; // student Dashboard tab
import { loadMyAppeals, initAppealForm } from "./dashboard/student-appeals.js"; // student My Appeals tab
import { initCheckin, stopCamera } from "./dashboard/student-checkin.js"; // student Check In tab

import { loadLecturerSections } from "./dashboard/lecturer-sessions.js"; // lecturer: sections + start session
import { loadLecturerRecentSessions } from "./dashboard/lecturer-recent-sessions.js"; // lecturer: past sessions
import { loadLecturerStudentRecords } from "./dashboard/lecturer-records.js"; // lecturer: attendance records
import { loadLecturerAppeals } from "./dashboard/lecturer-appeals.js"; // lecturer: review appeals
import { initPasskeyResetButton, loadPasskeyResetRequests } from "./dashboard/passkey-reset.js"; // student reset button + lecturer reset tab

// DASHBOARD MENUS

// Define the navigation options and actions available to students.
const studentMenu = [ // sidebar buttons for students
    { label: "Dashboard", id: "student-dashboard", onShow: loadStudentAttendance }, // id = <section id> in the HTML
    { label: "Check In", id: "student-checkin" }, // nothing to load
    { label: "My Appeals", id: "student-appeals", onShow: loadMyAppeals } // load appeals when opened
];

// Define the navigation options and actions available to lecturers.
const lecturerMenu = [ // sidebar buttons for lecturers
    {
        label: "Manage Sessions",
        id: "lecturer-sessions",
        onShow: () => { // this tab loads two things
            loadLecturerSections(); // sections + start buttons
            loadLecturerRecentSessions(); // recent sessions list
        }
    },
    { label: "Attendance Record", id: "lecturer-students", onShow: loadLecturerStudentRecords }, // fills the class dropdown
    { label: "Review Appeals", id: "lecturer-appeals", onShow: loadLecturerAppeals }, // loads appeals
    { label: "Passkey Resets", id: "lecturer-passkey-resets", onShow: loadPasskeyResetRequests } // students waiting for a passkey reset
];

// Store the menu and welcome description for each user role.
const roleConfig = { // everything that differs between the two roles
    student: {
        menu: studentMenu, // student sidebar
        description: "Here is your attendance overview." // welcome text
    },
    lecturer: {
        menu: lecturerMenu, // lecturer sidebar
        description: "Manage your classes and attendance." // welcome text
    }
};

// LOAD DASHBOARD AND IDENTIFY USER ROLE

// Retrieve the user's role and display the appropriate dashboard.
async function loadDashboard(firebaseUser) { // after login: ask the backend who this is, then build the right dashboard
    try {
        setCurrentUser(firebaseUser); // so apiRequest can attach their token

        const status = await apiRequest("/api/webauthn/status"); // GET: is the passkey registered + what role

        if (!status.registered) { // passkey not set up yet
            window.location.href = "/login.html"; // send back to login
            return; // stop
        }

        const role = String(status.role || "").toLowerCase(); // "student" or "lecturer"

        if (role !== "student" && role !== "lecturer") { // unknown role
            throw new Error("Your account has an invalid user role."); // handled by the catch below
        }

        const config = roleConfig[role]; // pick this role's settings

        $("userName").textContent = // name shown top-right
            firebaseUser.displayName || firebaseUser.email || "User"; // name, else email, else "User"

        $("userRole").textContent = role; // role shown under the name

        $("welcomeTitle").textContent = // big heading
            `Welcome, ${role === "student" ? "Student" : "Lecturer"}`;

        $("welcomeDescription").textContent = config.description; // sentence under the heading

        buildNavigation(config.menu); // create the sidebar buttons (also opens the first tab)

        if (role === "student") { // only students can request a passkey reset
            initPasskeyResetButton(status.resetRequested === true); // show the button above Log Out (disabled if a request is already waiting)
        }

        $("loadingMessage").hidden = true; // hide "Loading your dashboard..."
        $("dashboardLayout").hidden = false; // show the real dashboard

    } catch (error) { // anything above failed
        console.error("Dashboard loading error:", error); // log for debugging

        $("loadingMessage").textContent = // show the error instead of the dashboard
            error.message || "Unable to load your dashboard.";
    }
}

// EVENT LISTENERS

// Initialise the student appeal form and check-in camera controls.
initAppealForm(loadStudentAttendance); // wire the appeal form; refresh the dashboard after a successful appeal
initCheckin(); // wire the Start/Stop camera buttons

// Handle the mobile navigation menu button.
$("mobileMenuButton").addEventListener("click", toggleSidebar); // ☰ button opens/closes the sidebar on mobile

// Log out the current user and stop the camera before leaving the dashboard.
$("logoutButton").addEventListener("click", async () => { // Log Out button
    try {
        stopCamera(); // make sure the camera is off

        await signOut(auth); // log out of Firebase

        window.location.href = "/login.html"; // go to the login page

    } catch (error) { // logout failed
        console.error("Logout error:", error); // log for debugging

        alert("Unable to log out. Please try again."); // tell the user
    }
});

// FIREBASE AUTHENTICATION

// Check the Firebase login state and load the dashboard for authenticated users.
onAuthStateChanged(auth, firebaseUser => { // runs on page load and whenever login state changes
    if (!firebaseUser) { // not logged in
        window.location.href = "/login.html"; // send to login
        return; // stop
    }

    loadDashboard(firebaseUser); // logged in -> build the dashboard
});