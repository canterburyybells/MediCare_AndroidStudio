MediCare - Smart Medication and Appointment Reminder
=====================================================
ANDROID STUDIO PROJECT - Java + XML + SQLite (offline)

HOW TO OPEN IN ANDROID STUDIO (Windows)
1. Extract MediCare_AndroidStudio.zip into a folder, e.g. Documents\MediCare_AndroidStudio.
2. Open Android Studio -> File -> Open.
3. Choose the MediCare_AndroidStudio FOLDER (the one containing settings.gradle).
   Do NOT select app, src, an XML file, or the ZIP itself.
4. Trust the project if Android Studio asks, then wait for Gradle Sync.
   An internet connection is required for FIRST SYNC to download Gradle 8.9,
   Android Gradle Plugin 8.7.3, and any missing SDK components.
5. Accept any SDK installation requests (Android SDK Platform 35).
6. Choose an emulator or connected Android device (Android 8.0 or newer).
7. Choose configuration 'app' and press the green Run triangle.
8. On the splash screen, tap Get Started.

FEATURES INCLUDED
- Gradient welcome screen (MediCare logo and Get Started)
- Home dashboard (today's medicines, low-stock indicator, next appointments)
- Medication vault with add, edit, details, delete, stock count
- Medicine photo selection from gallery or camera thumbnail
- Local SQLite data persistence
- Daily medication notifications and Taken/Snooze actions
- Medication history (Taken / Skipped, one entry per medicine/day)
- Appointment add/edit/delete, notes, date/time and local reminders
- Medicine directory with ILLUSTRATIVE names (not a clinical database)
- Profile name, notification toggle, alarm preview
- Five-item bottom navigation

IMPORTANT
This is an interactive educational prototype, NOT a medical device.
Reminders require notification permission (Android 13+) and the phone may
restrict exact alarms unless permission is granted in system settings.
Appointments are reminded approximately 24 hours before (or 1 hour before
if added inside 24h). Alarm timing can vary based on battery restrictions.
The SQLite database remains on the device; no server or account is needed.

BUILD CONFIGURATION
Gradle 8.9 | Android Gradle Plugin 8.7.3 | Java 17
compileSdk 35 | targetSdk 34 | minSdk 26
package: com.medicare.reminder

NOTE ABOUT GRADLE BOOTSTRAP
The included gradle-wrapper.jar is a transparent MINIMAL bootstrap built from
GradleWrapperMain.java in the same folder; it is NOT Gradle's official wrapper
JAR. It reads distributionUrl and downloads the official Gradle distribution.
For a standard official wrapper later, run the 'wrapper' task using Gradle 8.9
and replace the bootstrap/scripts with the generated official wrapper files.

TROUBLESHOOTING
- Gradle sync error: check internet, JDK 17, and Android SDK Platform 35.
- Emulator does not start: use Device Manager to create a virtual device.
- Reminder does not show: allow MediCare notifications, disable overly
  aggressive battery restriction, and grant exact alarms if supported.
- Screens are editable XML: app/src/main/res/layout/
- Java code: app/src/main/java/com/medicare/reminder/

The startup XML is clean and contains only one XML declaration.
