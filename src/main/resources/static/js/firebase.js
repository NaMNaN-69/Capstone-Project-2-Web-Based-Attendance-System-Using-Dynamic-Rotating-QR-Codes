import { initializeApp } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js";
import { getAuth } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";

const firebaseConfig = {
    apiKey: "AIzaSyAgDeiLxx6l40m5LbzXs6_PTdSzFkM6t7Q",
    authDomain: "sunway-attendance-system-cp2.firebaseapp.com",
    projectId: "sunway-attendance-system-cp2",
    storageBucket: "sunway-attendance-system-cp2.firebasestorage.app",
    messagingSenderId: "746335006627",
    appId: "1:746335006627:web:bf37ad2f591214a5ee7416"
};

const app = initializeApp(firebaseConfig);

export const auth = getAuth(app);