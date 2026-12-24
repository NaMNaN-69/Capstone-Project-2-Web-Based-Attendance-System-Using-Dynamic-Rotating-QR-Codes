// Import Firebase application and authentication functions.
import { initializeApp } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js";
import { getAuth } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

// Firebase project configuration.
const firebaseConfig = {
    apiKey: "AIzaSyAgDeiLxx6l40m5LbzXs6_PTdSzFkM6t7Q",
    authDomain: "sunway-attendance-system-cp2.firebaseapp.com",
    projectId: "sunway-attendance-system-cp2",
    storageBucket: "sunway-attendance-system-cp2.firebasestorage.app",
    messagingSenderId: "746335006627",
    appId: "1:746335006627:web:bf37ad2f591214a5ee7416"
};

// Initialise the Firebase application.
const app = initializeApp(firebaseConfig);

// Export the Firebase Authentication instance for use in other JavaScript files.
export const auth = getAuth(app);