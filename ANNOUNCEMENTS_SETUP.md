# 72Virgin Android-only announcements — deployment

The Android app contains the UI, but publishing and device-wide broadcast depend
on Firebase Cloud Functions, Firestore, Firebase Authentication and FCM. None of
these server services are hosted *inside* an APK. Your live 72virgin.com
website and its index.php are **not modified**.

## One-time setup (required before Publish works)

1. Open the Firebase project matching `app/google-services.json`.
2. Enable **Firestore Database**.
3. In Authentication -> Sign-in methods, enable **Anonymous** (for ordinary
   app installations) and **Email/Password** (for the administrator).
4. Create an admin Firebase Email/Password user (choose a new strong password).
   Your website username `nhwarner` is an account label, **not proof of
   Firebase identity**. The old website password should not be embedded in
   the APK or used as a shared secret. Change it if it was exposed.
5. Install Firebase CLI locally: `npm install -g firebase-tools`;
   run `firebase login`, then `firebase use --add` to select exactly the
   existing Firebase project. You may need to enable a billing plan for Cloud
   Functions deployment.
6. Before deploying Firestore rules, **back up and inspect your current project
   rules**. Merge the `/appAnnouncements/{announcementId}` rule in
   `firestore.rules` with any existing Firebase database rules. The sample
   file has a catch-all deny rule, which is safe for a new empty database but
   would block unrelated existing Firestore collections if deployed blindly.
   From repo root, run `npm --prefix functions install` and
   `firebase deploy --only functions:publishAnnouncement`; after the rules
   have been merged, separately run `firebase deploy --only firestore:rules`.
   This creates the separate Firebase backend (does not touch website PHP).
7. Run `npm --prefix functions install` first, then from repo root:
   `GOOGLE_APPLICATION_CREDENTIALS=/secure/path/admin-service-account.json node scripts/grant-admin.js <admin-email>`.
   Alternatively use appropriate Google Application Default Credentials.
   Do **not** commit your credentials, service-account keys or admin password.
   Only a trusted Firebase project owner should execute this step.
8. Install this updated Android APK. In Notifications -> **App updates**
   use **Admin sign-in** with the Firebase admin email/password. After the
   server-issued custom claim is verified, only that account sees the publishing form.
9. Enter title, long body, optional URL and optional HTTPS download URL/button
   label. Tap **Publish to Android users**. This writes one Firestore announcement
   and sends an FCM push to the Android topic. Users tap to read its full details.

## Constraints

- **Only Android users who install this release (or a later compatible release),
  launch it, and successfully subscribe to the FCM topic can receive remote
  push.** Old APKs cannot receive new FCM behavior retroactively.
- Everyone with the updated APK can access the native App updates inbox; push
  alerts also depend on Android notification permission, connectivity and OS settings.
- There is no secure way to grant Firebase publish authority based only on the
  old website login without website server support. This system uses its own
  privileged Firebase administrator identity.
- APK-only changes cannot guarantee real-time delivery in Doze/offline mode.
- Firestore is read-only to all clients; Cloud Functions enforces admin access
  server-side. Do not relax the rules.
- App notices are separate from website PHP notifications. Website notification
  lists are not changed.
- For seamless future app updates, use one stable private release signing key;
  the GitHub workflow currently uses a temporary test key for every build.
