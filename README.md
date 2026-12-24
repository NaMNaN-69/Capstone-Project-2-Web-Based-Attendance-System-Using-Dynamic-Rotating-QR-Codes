# Web-Based Attendance System Using Dynamic Rotating QR Codes

## Live System Access

The system may be running on my computer during the evaluation period. If it is online, you can access the live application using the link below.

**Live Application:** https://unmanned-balancing-sprung.ngrok-free.dev/

### Demo Test Accounts

| Role | ID | Password |
|---|---|---|
| Lecturer | `00000002` | `123456Oo` |
| Student (S1) | `20000001` | `123456Oo` |
| Student (S2) | `20000002` | `123456Oo` |
| Student (S3) | `20000003` | `123456Oo` |
| Student (S4) | `20000004` | `123456Oo` |

These accounts are provided for evaluation purposes. Students may need to register a passkey when completing their first attendance verification.

The demo credentials above are for the live system only. If you run the project locally, you must create your own Firebase Authentication accounts and corresponding Firestore records.

**Note:** The live system is only accessible while my computer, Spring Boot application and ngrok tunnel are running. If the link is unavailable, please follow the setup instructions below to run the system locally.

If the live application is unavailable during the evaluation period, please contact me through Microsoft Teams. I can start the application and ngrok tunnel when needed.

Students check in by scanning the lecturer's QR code, which changes every 5.5 seconds, and completing passkey verification (WebAuthn).

Built with Java 17, Spring Boot, Firebase Authentication, Cloud Firestore, HTML, CSS and JavaScript.

## What You Need

- JDK 17
- A Firebase account
- An ngrok account (free) for accessing the application through an HTTPS address
- A phone and browser that support passkeys

Maven does not need to be installed because the project includes the Maven Wrapper.

**The Firebase service account key is not included in this repository for security reasons.** To run the system, set up your own Firebase project as described below.

## 1. Set Up Firebase

1. In the [Firebase console](https://console.firebase.google.com/), create a project.
2. Under **Authentication > Sign-in method**, enable **Email/Password**.
3. Create a **Cloud Firestore** database.
4. Under **Project settings > Service accounts**, select **Generate new private key**. Rename the downloaded file to `serviceAccountKey.json` and save it in a secure location outside the project directory. Never commit this file.
5. Under **Project settings > General**, add a **Web app**. Copy its configuration into `firebaseConfig` in `src/main/resources/static/js/firebase.js`.
6. Under **Authentication > Settings > Authorized domains**, add your ngrok domain if you intend to use ngrok.

## 2. Configure the Web Address

The application supports both ngrok and localhost. Choose the environment you want to use by changing the following three properties in `src/main/resources/application.properties`.

### Option A: ngrok (Access from Other Devices)

Get your domain from the ngrok dashboard (for example, `your-name.ngrok-free.dev`).

Set the following properties:

```properties
app.public-base-url=https://YOUR-DOMAIN
app.webauthn.rp-id=YOUR-DOMAIN
app.webauthn.origin=https://YOUR-DOMAIN
```

Replace `YOUR-DOMAIN` with your assigned ngrok domain.

**Getting an ngrok domain:**

1. Create an account at [ngrok](https://ngrok.com/).
2. Download and install ngrok.
3. Open the ngrok dashboard and obtain your free static domain.
4. Configure your ngrok authentication token by following the instructions in the ngrok dashboard.
5. Add the same domain under Firebase Authentication > Settings > Authorized domains.

Start ngrok using:

```bash
ngrok http --url=YOUR-DOMAIN 8080
```

Replace `YOUR-DOMAIN` with your assigned domain.

Open `https://YOUR-DOMAIN` in your browser.

### Option B: Localhost (Access from the Server Computer)

To run the application locally, change the same three properties in `application.properties` to:

```properties
app.public-base-url=http://localhost:8080
app.webauthn.rp-id=localhost
app.webauthn.origin=http://localhost:8080
```

Open the application through:

```text
http://localhost:8080
```

You do not need ngrok for local testing. However, localhost refers to the computer running the application, so other devices cannot use that localhost address to access your computer.

**Important:**

- Restart Spring Boot after changing the properties.
- Use the same environment for passkey registration and subsequent attendance verification.

## 3. Add Starting Data

The system has no admin page, so add these records manually.

First, create each user under **Authentication > Users** with an email and password. Then add the corresponding Firestore documents below. Field names must match exactly.

### Creating the Firestore Database

1. Open the [Firebase console](https://console.firebase.google.com/) and select your project.
2. Navigate to **Build > Firestore Database**.
3. Create a Firestore database and select a suitable location.
4. After creating the database, manually add the required collections and documents listed below.
5. Make sure the document IDs and field names match the examples in the table.

The system uses the following Firestore collections: `users`, `courses`, `sections` and `enrollments`. Each document must contain the fields required by the application.

**Note:** The document ID is used as the record identifier and is not stored as a separate field unless specified. For example, the section ID is the document ID of a document in the `sections` collection.

| Collection | Document ID | Fields |
|---|---|---|
| `users` (lecturer) | Staff ID, e.g. `00000002` | `email`, `full_name`, `user_role` = `lecturer` |
| `users` (student) | Student ID, e.g. `20000001` | `email`, `full_name`, `user_role` = `student` |
| `courses` | Course code, e.g. `CSC3024` | `course_name` |
| `sections` | e.g. `CSC3024-L1` | `course_id`, `lecturer_id`, `class_type`, `group_number`, `semester` |
| `enrollments` | Any unique ID | `student_id`, `section_id` |

The `email` in `users` must be the same as the one in Firebase Authentication. The `course_id`, `lecturer_id`, `student_id` and `section_id` values must match their corresponding Firestore document IDs.

## 4. Run the System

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

If using ngrok, open a second terminal and start the tunnel:

```bash
ngrok http --url=YOUR-DOMAIN 8080
```

Replace `YOUR-DOMAIN` with the domain configured in Option A.

If using localhost, you do not need to start ngrok.

## 5. Try It

1. Log in as the lecturer and start an attendance session.
2. On a phone, scan the QR code and log in as a student.
3. Register a passkey if asked.
4. Verify with the passkey within 30 seconds.
5. Check that the student now shows as **Present**.

## Common Problems

| Problem | Fix |
|---|---|
| `serviceAccountKey.json` not found | Check that the file exists at the path specified by `GOOGLE_APPLICATION_CREDENTIALS`. |
| "Account is not registered" | Check that the `email` in Firestore matches the email in Firebase Authentication. |
| Passkey error | Check that the RP ID and origin in `application.properties` match the address in your browser. Restart Spring Boot after changing the properties. Also check that the ngrok domain is an authorized Firebase domain when using ngrok. |
| Firestore asks for an index | Open the link shown in the error and create the required index. |
| Port 8080 already in use | Stop the other program using port 8080. |

Appeal documents are saved on the server in `uploads/appeals`.
