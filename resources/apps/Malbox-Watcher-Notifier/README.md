# Mailbox Watcher & Notifier

A Hubitat Elevation Groovy app and child device driver that monitors a mailbox contact sensor and toggles a child device between **`You have mail`** and **`No mail`**.

## How It Works

1. **Mail Delivery Window**: Configure the expected daily time range (and optional days of the week) when your mail carrier normally delivers mail.
2. **Delivery Detection**: When the child device is in the **`No mail`** state and the mailbox contact sensor opens **within** the delivery window, the child device switches to **`You have mail`** (`switch: on`) and optionally sends push/TTS notifications.
3. **Outside Window Protection**: Opening an empty mailbox (`No mail`) outside the delivery window (e.g., an early morning check) leaves the state as **`No mail`**.
4. **Mail Collection Reset**: Whenever the child device is in the **`You have mail`** state and the mailbox is opened again (whether later that afternoon or the next morning outside the delivery window), it resets to **`No mail`** (`switch: off`).
5. **Debounce Cooldown**: A configurable cooldown (default: `30` seconds) prevents a mail carrier opening the door twice in quick succession from immediately resetting the state.
6. **Built-in Notifications & Reminders**: Configure push, speech (TTS), and audio (`playText`) alerts on delivery or collection, repeating reminders, a daily uncollected mail check, presence-based arrival announcements, quiet hours, mode restrictions, a pause switch, and a test button—no Rule Machine rule required.

## Files

- `MailboxWatcherNotifier.groovy` — Parent Hubitat App (requires `kurtsanders.SanderSoft-Library`)
- `MailboxWatcherChild.groovy` — Child Device Driver (`Switch`, `mailStatus`, `lastDelivered`, `lastCollected`, and `htmlTile` for Hubitat Dashboards)
- `packageManifest.json` — Hubitat Package Manager (HPM) manifest

## Installation

1. Install **SanderSoft-Library** (or the SanderSoft Bundle via HPM).
2. Add `MailboxWatcherChild.groovy` under **Drivers Code** in Hubitat.
3. Add `MailboxWatcherNotifier.groovy` under **Apps Code** in Hubitat.
4. Go to **Apps → Add User App → Mailbox Watcher & Notifier**, select your mailbox contact sensor, and set your expected delivery time window.
