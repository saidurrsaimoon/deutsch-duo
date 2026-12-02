# Deutsch Duo (Firebase Spark-friendly)

## Files to upload to the root of your GitHub Pages repository
- `index.html`
Profile photos are selected inside Settings; compressed images are saved in each user Firestore profile.

## Firebase setup
1. Firebase Authentication: keep Email/Password enabled. Use the two existing accounts; this app has sign-in only, not account creation.
2. Firestore Database: open Rules, paste the complete `firestore.rules` file, then Publish.
3. Keep the project on Spark. Do not upgrade to Blaze if you want to avoid billing.
4. In Settings, each account should save the other person's UID. The UIDs are already allowlisted in the rules file.

## Features
- Mobile-friendly pages; Chat opens in a dedicated full-screen view.
- Couple chat with swipe-right or Reply button, and delete-own-message.
- Daily meals, shower, five prayers, Sunday–Thursday college attendance, and custom daily activities.
- German A1 routine: Netzwerk neu A1 Kapitel 1–12, planned from 2–30 December 2026.
- Vocabulary categories, noun article + plural, adjective opposite, examples, and a 30/40/50-word test from saved vocabulary.
- Profile pictures are uploaded from Settings and stored as compressed image data in Firestore. For Memories and the private area, paste a Google Drive share link and set access to “Anyone with the link”.
- Love → Memories contains a subtle unlabeled entry to a PIN-locked private memories area. Each account sets its own six-digit PIN; PIN hashes are stored in that account profile subcollection.

## Security note
Only the two specified Firebase UIDs should be allowed. Daily logs are readable by the pair; each person writes their own. Vocabulary and German progress are private to each account. The six-digit PIN is an in-app lock, not encryption of Firestore data; keep Firestore Rules restricted to the two accounts. Google Drive images set to “Anyone with the link” can be viewed by anyone who has that link. Never upload Firebase service-account private keys or passwords to GitHub.

The files are a static starter and should be tested on the live Firebase project after publishing the rules. If a permission error remains, check that the rules were published in the correct Firebase project and both accounts' UIDs match exactly.


## Android app (offline + notifications)
- Android APK path: `android-app/`. It opens the same GitHub Pages interface so the Android app and website keep the same screens and chat layout.
- Open the app once while connected to the internet. The Android WebView and service worker cache the app shell; Firestore persistent local cache keeps previously loaded records on the device and queues supported writes while offline. New/updated Firebase content syncs when connectivity returns.
- Chat push notifications use the existing Cloudflare Worker at `our-life-push-api.saidur-r-saimoon.workers.dev`. Enable notifications from the Chat options and allow Android's notification permission. The app registers its FCM token to the signed-in user's `users/{uid}.fcms` field.
- After updating the repository, open **Actions → Build Our Life Android APK**. Download the `Our-Life-Android-APK` artifact from a successful run.
- Important: publish the updated `firestore.rules` file in Firebase Console. The new rules allow each account to save up to 20 of its own FCM device tokens. Without publishing this rules change, notification token registration will be rejected.

Offline sign-in still requires that the account has signed in on that installation before. Offline data is limited to records previously cached on that device; a first install cannot download the site or account data without internet.
