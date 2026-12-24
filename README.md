# Web-Based Attendance System Using Dynamic Rotating QR Codes

# Live System Access

The system may be running on my computer during the evaluation period. If it is online, you can access the live application using the link below.

**Live Application:** https://unmanned-balancing-sprung.ngrok-free.dev/

### Demo Test Accounts

| Role | ID | Password |
|---|---|---|
| Student | 22028690 | 123456Oo |
| Lecturer | 00000001 | 123456oO |

The demo credentials above are for the live system only. If you run the project locally, you must create your own Firebase Authentication accounts and corresponding Firestore records.

**Note:** The live system is only accessible while my computer, Spring Boot application and ngrok tunnel are running. If the link is unavailable, please follow the setup instructions below to run the system locally.

Students check in by scanning the lecturer's QR code, which changes every 5.5 seconds, and completing passkey verification (WebAuthn).

Built with Java 17, Spring Boot, Firebase Authentication, Cloud Firestore, HTML, CSS and JavaScript.

## What you need

- JDK 17
- A Firebase account
- An ngrok account (free) for the HTTPS address that passkeys need
- A phone and browser that support passkeys

Maven does not need to be installed because the project includes the Maven Wrapper.

**The Firebase service account key is not included in this repository for security reasons.** To run the system, set up your own Firebase project as described below.

## 1. Set up Firebase

1. In the [Firebase console](https://console.firebase.google.com/), create a project.
2. Under **Authentication > Sign-in method**, enable **Email/Password**.
3. Create a **Cloud Firestore** database.
4. Under **Project settings > Service accounts**, select **Generate new private key**. Rename the downloaded file to `serviceAccountKey.json` and save it in a secure location outside the project directory. Never commit this file.
5. Under **Project settings > General**, add a **Web app**. Copy its configuration into `firebaseConfig` in `src/main/resources/static/js/firebase.js`.
6. Under **Authentication > Settings > Authorized domains**, add your ngrok domain.

## 2. Set your web address

Get your domain from the ngrok dashboard (for example, `your-name.ngrok-free.dev`) and replace the existing domain in these places:

| File | Setting |
|---|---|
| `src/main/resources/application.properties` | `app.public-base-url=https://YOUR-DOMAIN` |
| `src/main/java/cp/demo/config/WebAuthnConfig.java` | `.id("YOUR-DOMAIN")` (no `https://`) |
| `src/main/java/cp/demo/config/WebAuthnConfig.java` | `.origins(Set.of("https://YOUR-DOMAIN"))` |

Make sure all three settings use the same domain.

### Getting an ngrok domain

1. Create an account at [ngrok](https://ngrok.com/).
2. Download and install ngrok.
3. Open the ngrok dashboard and obtain your free static domain.
4. Configure your ngrok authentication token by following the instructions in the ngrok dashboard.
5. Use your assigned domain to replace `YOUR-DOMAIN` in the three configuration settings above.
6. Add the same domain under Firebase Authentication > Settings > Authorized domains.

The domain must match across the ngrok command, Spring Boot configuration and WebAuthn configuration.

## 3. Add starting data

The system has no admin page, so add these records manually.

First, create each user under **Authentication > Users** with an email and password. Then add the corresponding Firestore documents below. Field names must match exactly.

### Creating the Firestore database

1. Open the [Firebase console](https://console.firebase.google.com/) and select your project.
2. Navigate to **Build > Firestore Database**.
3. Create a Firestore database and select a suitable location.
4. After creating the database, manually add the required collections and documents listed below.
5. Make sure the document IDs and field names match the examples in the table.

The system uses the following Firestore collections: `users`, `courses`, `sections` and `enrollments`. Each document must contain the fields required by the application.

**Note:** The document ID is used as the record identifier and is not stored as a separate field unless specified. For example, the section ID is the document ID of a document in the `sections` collection.

| Collection | Document ID | Fields |
|---|---|---|
| `users` (lecturer) | Staff ID, e.g. `00000001` | `email`, `full_name`, `user_role` = `lecturer` |
| `users` (student) | Student ID, e.g. `20000001` | `email`, `full_name`, `user_role` = `student` |
| `courses` | Course code, e.g. `CSC3024` | `course_name` |
| `sections` | e.g. `CSC3024-L1` | `course_id`, `lecturer_id`, `class_type`, `group_number`, `semester` |
| `enrollments` | Any unique ID | `student_id`, `section_id` |

The `email` in `users` must be the same as the one in Firebase Authentication. The `course_id`, `lecturer_id`, `student_id` and `section_id` values must match their corresponding Firestore document IDs.

## 4. Run the system

Open a terminal in the project root.

### Windows (PowerShell)

First, set the Firebase service account key environment variable. Adjust the path if you store the key elsewhere.

```powershell
$env:GOOGLE_APPLICATION_CREDENTIALS="$env:USERPROFILE\Desktop\CP2\FirebaseCredentials\serviceAccountKey.json"
```

Then start the Spring Boot application:

```powershell
.\mvnw.cmd spring-boot:run
```

### macOS or Linux

Set the environment variable using the location of your service account key:

```bash
export GOOGLE_APPLICATION_CREDENTIALS="/path/to/serviceAccountKey.json"
```

Then start the application:

```bash
sh mvnw spring-boot:run
```

In a second terminal, start ngrok:

```bash
ngrok http --url=YOUR-DOMAIN 8080
```

Replace `YOUR-DOMAIN` with the domain configured in Step 2.

Open `https://YOUR-DOMAIN` in your browser. Use your own ngrok domain rather than the developer's domain.

**Alternative: Local testing**

If ngrok is unavailable, the application can still be accessed locally through `http://localhost:8080` on the computer running the server. You can test the application locally, but WebAuthn operations on other devices may not work because localhost refers to the device itself and does not provide a shared HTTPS address. A QR code scanner can be used to read the QR content for inspection, but it does not replace the HTTPS requirement.

## 5. Try it

1. Log in as the lecturer and start an attendance session.
2. On a phone, scan the QR code and log in as a student.
3. Register a passkey if asked.
4. Verify with the passkey within 30 seconds.
5. Check that the student now shows as **Present**.

## Common problems

| Problem | Fix |
|---|---|
| `serviceAccountKey.json` not found | Check that the file exists at the path specified by `GOOGLE_APPLICATION_CREDENTIALS`. |
| "Account is not registered" | Check that the `email` in Firestore matches the email in Firebase Authentication. |
| Passkey error | Check that the three domain settings in Step 2 match the address in your browser, and restart the server. Also check that the ngrok domain is an authorized Firebase domain. |
| Firestore asks for an index | Open the link shown in the error and create the required index. |
| Port 8080 already in use | Stop the other program using port 8080. |

Appeal documents are saved on the server in `uploads/appeals`.
