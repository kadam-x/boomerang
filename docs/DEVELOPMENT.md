# Development

How to build Boomerang yourself, test it by hand, and why it is built the way it is. For what the
app does and how to install it, see the [README](../README.md). The original product plan is in
[PLAN.md](PLAN.md).

## Building from source

### 1. Install Android Studio

Android Studio is Google's official IDE. You open the project in it, and it installs the app on
your phone.

1. Download it from <https://developer.android.com/studio>.
   - On Arch Linux the AUR is easier: `yay -S android-studio` (or use JetBrains Toolbox).
2. Start it. A setup wizard appears on first launch: choose **Standard** and accept the licenses.
   It downloads the Android SDK (a few GB, this can take a while).

### 2. Open the project

1. Android Studio → **File → Open…** → select this folder (`boomerang`).
2. If asked whether you trust the project, click **Trust Project**.
3. A progress bar at the bottom shows the **Gradle sync**. It downloads the required libraries; the
   first time this can take several minutes. When it's done, the `app` module appears in the tree
   on the left.
   - If it complains about a missing SDK platform (e.g. "Android SDK Platform 37.2"), click the
     **Install** link in the error message.

**What's where in the project?**
- `app/src/main/java/hu/kadam/boomerang/`: the Kotlin source code
  - `ui/CaptureActivity.kt`: the small input window opened by the tile
  - `ui/MainActivity.kt`: the list view
  - `tile/CaptureTileService.kt`: the Quick Settings tile
  - `core/ThoughtRepository.kt`: all the logic (capture, done, dismissal, rescheduling)
  - `core/Notifier.kt`: notifications
  - `core/AlarmScheduler.kt`: exact timing
  - `receiver/`: receivers for the alarm, the buttons and reboot
  - `data/`: the database (Room)
- `app/src/main/AndroidManifest.xml`: the app's "ID card" (permissions, components)
- `app/src/main/res/`: icons, strings, themes

### 3. Developer mode and debugging

Android Studio installs the app over a debug connection. You only need to enable this once.

#### Enable developer mode

1. **Settings → About phone (on OnePlus: About device → Version)**.
2. Tap **Build number** **7 times** until it says "You are now a developer". The phone may ask for
   your PIN.
3. A new **Developer options** menu appears under Settings → System (on OnePlus: System & updates).

#### A) USB debugging (simplest)

1. Developer options → turn on **USB debugging**.
2. Connect the phone to the computer with a USB cable.
3. The phone asks "Allow USB debugging?" → tick **Always allow from this computer** → **Allow**.
4. On Linux, if Android Studio doesn't see the phone, install the udev rules (on Arch:
   `sudo pacman -S android-udev`), then unplug and replug the cable.

#### B) Wireless debugging (Wi-Fi)

The phone and the computer must be on the same Wi-Fi network.

1. Developer options → **Wireless debugging** → turn it on.
2. Android Studio: device picker dropdown at the top → **Pair Devices Using Wi-Fi**.
3. On the phone: Wireless debugging → **Pair device with QR code** → scan the code Android Studio
   shows.

### 4. Run on the phone

1. In the device picker at the top of Android Studio, select your phone.
2. The run configuration next to it should be **app**.
3. Click the green **▶ Run** button (or `Shift+F10`).
4. The first build takes a few minutes. Then the app installs and starts on the phone.

The app stays on the phone afterwards; you can unplug the cable. After changing the code, press ▶
again to update it. Your thoughts are kept, because the same app gets updated.

## Making a release

Release builds are signed with a key that lives outside the repo. `app/build.gradle.kts` reads it
from `~/.gradle/gradle.properties`:

```properties
boomerangReleaseStoreFile=/path/to/boomerang-release.jks
boomerangReleaseStorePassword=...
boomerangReleaseKeyAlias=boomerang
boomerangReleaseKeyPassword=...
```

Without these properties `assembleRelease` still works but produces an unsigned APK.

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
3. Create a GitHub release with a `vX.Y` tag and attach the APK as `boomerang-X.Y.apk`.

Never lose the keystore: an app can only be updated with the key it was first installed with.

## Permissions and battery in detail

### Notifications

On first launch the app asks for notification permission: tap **Allow**. If you declined by
accident, a banner at the top of the list takes you to the right setting.

On OnePlus, also check that notifications can appear as **pop-ups** and on the **lock screen**:
**Settings → Notifications & status bar → Manage notifications → Boomerang → Returning
thoughts**. Make sure **Banners / Floating notifications**, **Lock screen**, **Sound** and
**Vibration** are on.

### Battery optimization (OxygenOS)

OxygenOS aggressively kills background apps, which can delay or even drop notifications. If the
app is being optimized, a banner at the top of the list says so, and its button turns optimization
off in one tap.

To be safe, also set it manually:

1. **Settings → Apps → App management → Boomerang**.
2. **Battery usage**:
   - choose **Unrestricted** / **Allow background activity**;
   - turn on **Allow auto launch**.
3. Optional: in Recents, lock the app's card (pull it down or use its menu) so "close all" doesn't
   kill it either.

Menu names vary a little between OxygenOS versions. If you can't find them, search Settings for
"auto launch" or "battery optimization".

## OxygenOS notes

Ways of opening the capture box that were tried on a OnePlus 15 and ruled out: third-party lock screen widgets (only
OnePlus's own widgets are allowed), custom lock screen shortcuts (system ones only), the Snap Key
(the system intercepts it even when set to "Nothing", so apps never see it), the Android "notes"
role (disabled by OnePlus) and large Quick Settings tiles (reserved for system tiles).

## Manual test checklist

Set "Back every" to 1 minute so you don't have to wait 15 (it's worth trying the real 15
minutes once at the end).

- [ ] **Capture from the lock screen**: lock the phone, turn the screen on, pull down the shade and
      tap the Boomerang tile. The window opens (the system may ask you to unlock, that's fine) and
      the keyboard comes up. Type something and press Enter: the window closes and there is **no**
      immediate notification.
- [ ] **Empty input**: Enter with empty text → nothing happens.
- [ ] **Close without saving**: Back, or tapping the dimmed background → it closes and nothing is
      added to the list.
- [ ] **Return**: after the return delay a pop-up notification arrives with sound and vibration,
      showing the thought. It's visible on the lock screen too.
- [ ] **Dismiss → comes back**: swipe the notification away. It shows up again after the return
      delay. Try "Clear all" as well.
- [ ] **Done on the notification**: tap "✓ Done". The notification disappears, the thought shows
      up struck through in the list and never comes back.
- [ ] **Done in the list**: tapping an open thought in the list checks it off; if its notification
      was showing, that disappears too. It never comes back.
- [ ] **Reopen**: tap a checked-off thought in the list. It moves back to the open ones and comes
      back after the return delay.
- [ ] **Time code**: capture `test +2`. It's saved as "test" and comes back after 2 minutes, whatever
      the return delay is.
- [ ] **Confirmation**: after Enter the box shows "✓ Back in 15 min" (or the `+` time) for a moment,
      then closes.
- [ ] **Recurring**: capture `test +1 -2`. The box confirms "✓ Back in 1 min · ↻ every 2 min" and it
      appears under **Recurring**. When it arrives, tap ✓ Done: it stays in the list checked off
      (not struck through), shows "in 1 min"/"in 2 min", and comes back on the 2-minute rhythm.
      Swiping it away instead brings it back after the return delay.
- [ ] **Recurrence from the menu**: long-press an ordinary thought → "Repeat…" → type 1, pick
      "hours", Save: it moves to Recurring. "Turn off" makes it ordinary again (a checked-off one
      moves to Done).
- [ ] **Duration picker**: 0 or an empty number can't be saved; neither can more than 365 days.
- [ ] **Clear done items** leaves recurring thoughts alone.
- [ ] **Delete**: long-press any thought (recurring too) → "Delete". It disappears with its
      notification; "Undo" in the bar at the bottom brings it back as it was.
- [ ] **Edit**: long-press a thought → "Edit text", change the text, save. The list (and its notification, if
      visible) shows the new text without ringing again.
- [ ] **Several thoughts**: capture 3 thoughts in a row. Each comes back as its own notification,
      grouped together. They can be checked off and dismissed one by one.
- [ ] **Reboot**: capture a thought and restart the phone before it comes back. After unlocking it
      arrives on time (or right away if its time has passed). A notification that was showing
      before the reboot comes back too.
- [ ] **Clear done items**: the button at the bottom of the list asks for confirmation, then only
      the checked-off thoughts are deleted; open ones stay.
- [ ] **List order**: open thoughts on top, checked-off ones below a divider line, both newest
      first, each with its capture time.

---

## Technical decisions (short version)

- **Exact timing permission: `USE_EXACT_ALARM`.** Granted at install time and can't be revoked by
  accident. `SCHEDULE_EXACT_ALARM` has been denied by default since Android 14, so it would need a
  separate runtime grant. Play Store only allows `USE_EXACT_ALARM` for alarm/calendar apps, but
  this app never goes there. WorkManager is not suitable because it isn't exact.
- **`setAlarmClock` instead of `setExactAndAllowWhileIdle`.** Measured on a OnePlus 15, OxygenOS
  deferred even "exact" alarms (45 s for a 1-minute delay, which would be up to 11 minutes for a
  15-minute one). Alarm-clock alarms are never deferred. Side effect: while a thought is on its way
  back, a small alarm-clock icon shows in the status bar.
- **A single alarm.** Instead of one alarm per thought, there is only one, for the next thought that
  is due. When it fires it shows every due thought and sets the next alarm. In Doze, Android
  rate-limits exact alarms per app, so many separate alarms could be late.
- **Self-healing.** On reboot, app update and when the list is opened, the app goes through the
  open thoughts: anything due but not visible is shown right away, the rest get their alarm set
  again.
- **Capture window position.** The input box sits at a fixed spot in the upper part of the screen
  instead of following the keyboard, so it doesn't jump when the keyboard appears late (as it does
  on the lock screen).
- **Assistant entry point.** `CaptureActivity` handles `android.intent.action.ASSIST`, which makes
  the app eligible as the default digital assistant. That is the only way found to put the capture
  box on a hardware button (power long press) on OxygenOS. Because of this the activity is
  exported; it only opens an empty input box.
- **Background blur.** On Android 12+ the capture window blurs whatever is behind it
  (`windowBlurBehindRadius`, set by `capture_blur_radius` in `res/values/dimens.xml`). If the system
  has blur turned off (e.g. in battery saver), the window falls back to a slightly darker dim.
- **Time codes** are parsed in `core/TimeCode.kt` and covered by unit tests
  (`./gradlew testDebugUnitTest`).
- **Data:** a Room database with a single `thoughts` table (`id`, `text`, `createdAt`, `done`,
  `doneAt`, `nextFireAt`, `timeCodeMinutes`, `repeatMinutes`, `occurrenceAt`). Recurring thoughts
  keep `occurrenceAt` (the current/next occurrence); their rhythm is counted from it in
  `core/Recurrence.kt` (unit tested; whole days follow the calendar across daylight saving).
- **Icons:** the Android resources are in `app/src/main/res/`, the editable SVG sources in
  `docs/icon-src/`.
