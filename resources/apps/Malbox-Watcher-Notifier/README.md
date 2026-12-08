# Mailbox Watcher & Notifier

A Hubitat Elevation Groovy parent app and child device driver that monitors a mailbox contact sensor, toggles a child device between **`You have mail`** and **`No mail`** using a configurable expected delivery time window, and handles all push, speech, reminder, and arrival notifications natively—no Rule Machine rules required.

## Screenshots

### Main Status Page
![Mailbox Watcher & Notifier Main Screen](images/Main-Screen.jpg)

### Notification & Reminder Settings
![Mailbox Watcher & Notifier Notifications](images/Main-Screen2.png)

### Hubitat Dashboard Tile (`htmlTile`)
![Mailbox Status Dashboard Tile](images/MailBox-Status-Tile.jpg)

## Features

- **Expected Mail Delivery Window**: Define the daily time range (and optional days of the week) when mail is normally delivered. Opening an empty mailbox (`No mail`) outside this window (such as an early-morning check) keeps the state as `No mail`.
- **Automatic Mail Collection Reset**: Opening the mailbox while in the `You have mail` state—whether later that afternoon or the next morning outside the delivery window—automatically resets the state to `No mail`.
- **Debounce Cooldown**: Configurable cooldown (default `30` seconds) prevents a mail carrier opening the door twice in quick succession from immediately clearing the alert.
- **Child Device (`Mailbox Watcher Child`)**:
  - Exposes `Switch` (`on` = `You have mail`, `off` = `No mail`), `mailStatus`, `lastDelivered`, `lastCollected`, and a color-coded `htmlTile` for Hubitat Dashboards.
  - Supports manual `on()`, `off()`, and `resetMail()` commands.
- **Built-in Notifications & Reminders**:
  - **Channels**: Push (`capability.notification`), Speech/TTS (`capability.speechSynthesis`), and Audio (`capability.audioNotification` via `playText()`), with optional volume override (`1–100`) and hub name prefix.
  - **Echo Speaks Integration**: Optional `playAnnouncementAll()` household broadcast (with optional Echo Show/Spot title) and built-in `playSoundByName()` pre-announcement chimes (`bells`, `doorbell1`–`3`, `church_bell`, `trumpet`, etc.), with automatic deduplication so speakers aren't triggered twice.
  - **Message Placeholders**: Supports `%time%`, `%date%`, `%device%`, and `%deliveredTime%`.
  - **Uncollected Mail Reminders**: Configurable repeat reminders (every 30 minutes to 6 hours with a max repeat cap) plus an optional daily check time (e.g., 8:00 AM the next morning).
  - **Arrival Announcements**: Optional presence-sensor trigger (`capability.presenceSensor`) with a configurable delay to announce uncollected mail when someone arrives home.
  - **Restrictions & Quiet Hours**: Mode filtering, Quiet Hours (suppresses TTS/Audio with an option to also suppress Push), a Pause Notifications switch, and a **Send Test Notification Now** button.
- **Integrations View Status & Status Card**: Appends color-coded `(You have mail)` (green) / `(No mail)` (red) status to the app's label in Hubitat's **Integrations** view, and displays a color-coded status card with a manual override button on the app's main page.

## Files

- `MailboxWatcherNotifier.groovy` — Parent Hubitat App (requires `kurtsanders.SanderSoft-Library`)
- `MailboxWatcherChild.groovy` — Child Device Driver (`Switch`, `mailStatus`, `lastDelivered`, `lastCollected`, and `htmlTile`)
- `packageManifest.json` — Hubitat Package Manager (HPM) manifest

## Installation

### Option 1: Hubitat Package Manager (Recommended)
1. Open **Hubitat Package Manager → Install → From a URL**.
2. Enter:
   `https://raw.githubusercontent.com/KurtSanders/HubitatPackages/master/resources/apps/Malbox-Watcher-Notifier/packageManifest.json`

### Option 2: Manual Installation
1. Import **SanderSoft-Library** (`https://raw.githubusercontent.com/KurtSanders/HubitatPackages/master/resources/libraries/SanderSoft-Library.groovy`) under **Libraries Code** (or import `SanderSoftBundle.zip` under **Bundles**).
2. Add `MailboxWatcherChild.groovy` under **Drivers Code**.
3. Add `MailboxWatcherNotifier.groovy` under **Apps Code**.
4. Go to **Apps → Add User App → Integrations → Mailbox Watcher & Notifier**, select your mailbox contact sensor, set your expected delivery time window, and configure your notifications.