# Bay Time

Bay Time is a Material You Android app for keeping track of eBay auctions. Paste or share a direct item link, confirm the ending time, and choose how many minutes before the end you want a reminder. Open a saved item for the full eBay page, or use **Open in browser** to continue in your usual browser.

## Important limitations

* This project does not use the eBay API. The optional page metadata fetch is best-effort and eBay may block it or change its markup. Always **verify the end date and time on eBay**, and enter them manually when unavailable. The listing may change after it is saved; Bay Time does not automatically track revisions, cancellations, or bid changes.
* Direct HTTPS item URLs on ebay.com, ebay.co.uk, ebay.ca, ebay.com.au and ebay.de are supported. Expand short links in a browser first. The full listing is an embedded eBay web page, subject to eBay availability, sign-in and web restrictions. Browser sign-in is separate from the embedded view.
* Alerts use a high-priority, alarm-sound notification rather than a continuously ringing full-screen alarm. Sound and vibration depend on Android's notification settings, Do Not Disturb, and device policy. Exact-alarm and notification access must be enabled; the app warns when missing. Alarms are rescheduled following reboot, app update, and exact-alarm permission grant, but a force-stopped app cannot receive alarms until reopened. Keep a backup reminder for important auctions.
* Saved items are stored locally; no account or server is used. Removing an auction cancels its pending reminder. The app does not place bids.

## Build

Requires Android SDK 35, JDK 17 and an internet connection for Gradle dependencies. Run `./gradlew testDebugUnitTest assembleDebug`. The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Run `./gradlew assembleRelease` for an **unsigned** release APK; sign it with your own Android app-signing key before distribution. Never commit a keystore or credentials. GitHub Actions runs tests and builds a debug-signed APK; pushing a version tag publishes that APK as a GitHub Release. Debug builds are for testing, not production distribution.

This project began as [TimeSheet](https://github.com/toddsmith456/timesheet_pub); see the MIT license.
