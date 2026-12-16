# Eventify — UiTM Shah Alam Setup & Testing Guide

Follow these steps to connect **Eventify** to your Firebase project, configure Google Maps, and test all 6 mobile features on a physical Android device.

---

## 1. Open Project in Android Studio
1. Launch **Android Studio** and select **Open**.
2. Choose the `Eventify` folder inside your workspace (`Lab ICT602/Eventify`).
3. Wait for Gradle Sync to complete.

---

## 2. Configure Firebase & Place `google-services.json`
1. Go to the [Firebase Console](https://console.firebase.google.com/) and create a new project (e.g., **Eventify UiTM**).
2. Click **Add app → Android**:
   - **Android package name:** `com.uitm.eventify`
   - **App nickname:** `Eventify`
   - **Debug signing certificate SHA-1** *(required for Google Sign-In — see Step 3 below)*
3. Download `google-services.json` and place it at:
   ```text
   Eventify/app/google-services.json
   ```
4. Click **Sync Now** in Android Studio. (`app/build.gradle` automatically activates the `com.google.gms.google-services` plugin once `google-services.json` is present and generates `@string/default_web_client_id`.)

---

## 3. Enable Firebase Services & Debug SHA-1

### A. Generate Debug SHA-1 Fingerprint (Required for Google Sign-In)
Run either option below to get your **SHA-1** fingerprint:
- **Option 1 (Android Studio):** Open the **Gradle** tool window → `Eventify` → `Tasks` → `android` → double-click **`signingReport`**. Copy the `SHA1` under `Variant: debug`.
- **Option 2 (Windows PowerShell):**
  ```powershell
  keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
  ```
Add the SHA-1 in **Firebase Console → Project Settings → Your Apps → Add fingerprint**, then **re-download** `google-services.json` into `Eventify/app/google-services.json`.

### B. Enable Firebase Authentication
1. In Firebase Console, go to **Build → Authentication → Get started**.
2. Under **Sign-in method**, enable:
   - **Email/Password** (Enable → Save)
   - **Google** (Enable → select a Project support email → Save)

### C. Enable Firebase Realtime Database (NOT Firestore)
1. Go to **Build → Realtime Database → Create Database**.
2. Choose your nearest region (e.g., **Singapore `asia-southeast1`**) and start in **Test Mode** (or paste the rules below under **Rules**):
   ```json
   {
     "rules": {
       ".read": "auth != null",
       ".write": "auth != null"
     }
   }
   ```
3. *(Note: Eventify stores compressed event posters as Base64 strings directly inside Realtime Database, so you do **not** need Firebase Storage or Blaze billing.)*

### D. Firebase Cloud Messaging (FCM)
- FCM is enabled automatically with `google-services.json`. No billing plan is required.

---

## 4. Configure Google Maps API Key
1. Go to [Google Cloud Console](https://console.cloud.google.com/), select your project, and enable **Maps SDK for Android**.
2. Go to **APIs & Services → Credentials → Create Credentials → API Key**.
3. Open `Eventify/local.properties` and replace the placeholder with your key:
   ```properties
   sdk.dir=C\:\\Users\\haikalriez\\AppData\\Local\\Android\\Sdk
   MAPS_API_KEY=AIzaSyYOUR_ACTUAL_GOOGLE_MAPS_API_KEY
   ```
4. Sync Gradle and rebuild the app.

---

## 5. Step-by-Step Testing Guide (All 6 Mobile Features on a Physical Phone)

Connect an Android phone with **USB Debugging** enabled (or test with two accounts: 1 Admin + 1 Student).

### Feature 1: Authentication (Email/Password, Forgot Password, Google Sign-In & Role Access)
1. Launch **Eventify** — verify the branded purple/gold **Splash Screen** redirects to `LoginActivity`.
2. Tap **Register**, fill in your details, select **Event Organiser (Admin)**, and create the account.
3. Verify the **Manage** tab appears in the bottom navigation bar.
4. Go to **Profile** → edit your Faculty & Phone → tap **Logout** (confirm AlertDialog).
5. Test **Forgot Password?** from `LoginActivity` and verify the reset email toast.
6. Test **Sign in with Google** — verify it creates a `/users/<uid>` node automatically and logs in as a **Student** (Manage tab hidden).

### Feature 2: Online CRUD, Real-Time Search & Camera/Gallery Base64 Posters
1. Log in as **Admin**, open the **Manage** tab, and tap **Seed UiTM Events** to populate 5 UiTM Shah Alam events (DATC, Dewan Sri Budiman, KPPIM/FSKM, Pusat Sukan, PTAR Library).
2. Tap the **`+` FAB** to create a new event:
   - Tap **Camera** or **Gallery** to attach a poster image (auto-compressed to Base64 ~600px JPEG 60%).
   - Pick a venue from the **UiTM Shah Alam Venue Preset** spinner (coordinates auto-fill).
   - Pick Date & Time via the dialogs and tap **Publish Event**.
3. Switch to **Home**, test live search (title/venue/organiser) and category filter chips (**Academic**, **Club**, **Sports**, **Career**, **Cultural**).
4. Toggle Airplane Mode briefly and pull to refresh to verify the **Offline Banner & Toast**.
5. Test **Edit** and **Delete** (with AlertDialog confirmation) in the **Manage** tab.

### Feature 3: GPS Location & Interactive Google Maps
1. Open the **Map** tab and grant **Location Permission** when prompted.
2. Verify the map centers on **UiTM Shah Alam (`3.0698, 101.5037`)**, displays your live blue GPS dot, and shows color-coded markers for all campus events.
3. Tap a marker → tap its info window to open `EventDetailActivity`.
4. Verify the live **GPS distance badge** (e.g., `"0.6 km away"`), embedded venue map preview, and **Directions** button (launches Google Maps navigation).

### Feature 4: Event Registration & ZXing QR Code Ticket
1. As a **Student**, open any event and tap **Register Now**.
2. Verify the participant count updates in Firebase and open **My Events**.
3. Tap **QR Ticket** to display your unique `EVENTIFY|<eventId>|<studentUid>|<registrationId>` QR code and **REGISTERED** status badge.

### Feature 5: Admin ZXing QR Attendance Scanner & Haptic Feedback
1. On a second phone (or after displaying the Student's QR ticket on another screen), log in as **Admin**.
2. Open **Manage** → tap **Scan QR** (grant **Camera Permission**).
3. Scan the student's QR code:
   - **First scan:** Phone vibrates (haptic confirmation), AlertDialog displays **Check-In Verified ✓** with Student Name & ID, and status flips to **Attended** live in `AttendeeListActivity` and on the student's screen.
   - **Second scan:** Warns **Already Checked In**.
   - **Non-Eventify QR:** Shows **Invalid QR Code** error dialog + error vibration.

### Feature 6: Local Scheduled Reminders & FCM Push Notifications
1. **Local Reminder (`AlarmManager`):** In **My Events**, tap **Reminder** → choose **Test Reminder in 10 Seconds** (or pick an exact time). Lock or background the app — after 10 seconds, a high-priority heads-up notification arrives with sound and vibration.
2. **Push Notification (FCM):** In **Firebase Console → Engage → Messaging → Create your first campaign → Firebase Notification messages**, enter a title & text, target your app (`com.uitm.eventify`), and click **Publish**. Verify the heads-up notification appears even while the app is open in the foreground.
