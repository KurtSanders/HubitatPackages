# 🔊 HA Alexa Devices Bridge for Hubitat Elevation

`🟢 Platform: Hubitat Elevation` · `🔵 Backend: Home Assistant alexa_devices` · `🟣 Script: script.hubitat_alexa_bridge [v1.2.1]` · `📦 Package: v1.5.2` · `⚪ License: Apache 2.0`

> **Local-first, cookie-free Alexa TTS, announcements, voice commands, info skills, sounds, sequence commands, volume control, two-way state sync, and physical Do Not Disturb sync for Hubitat Elevation** — powered by Home Assistant's native `alexa_devices` integration. No Echo Speaks server, no Raspberry Pi cookie renewals, and zero external TTS dependencies.

---

## ✨ Highlights

- 🟢 **Zero Echo Speaks / Cookie Churn** — Replaces legacy Echo Speaks servers with Home Assistant's native `alexa_devices` integration.
- ⚡ **Zero-Manual-YAML Onboarding & Structural Verification** — The two-page **HA Alexa Devices Manager** verifies HA connectivity, confirms `alexa_devices` is installed with at least one Echo speaker, and live-checks `script.hubitat_alexa_bridge [v1.2.0]` on launch (all 7 modes & 9 fields), auto-installs/updates synchronously when missing or outdated, and blocks **Next** with a red warning banner on version/structure mismatch.
- 🔄 **Two-Way WebSocket & REST State Sync** — The parent bridge maintains a single shared Home Assistant WebSocket (`subscribe_entities`) connection with automatic reconnect backoff and optional REST `/api/states` fallback polling, pushing live `volume`, `level`, `mute`, `status`, `doNotDisturb`, and `onlineStatus` changes back to child Echo devices.
- 🔵 **Two-Page Manager App** — Styled Hubitat setup UI with split host/port fields, **Test HA Connection** pre-checks, opt-in auto-install/update (default **ON**) plus manual **Install / Update HA Script (v1.2.0)** button, optional Hubitat login-security cleanup toggle, one-click `/api/template` export, and child speaker selection synced on **Done**.
- 🟣 **Single Unified HA Script** — Routes **7 modes** (`speak`, `announce`, `info_skill`, `text_command`, `set_volume`, `set_dnd`, `send_sound`) through one Home Assistant script (`script.hubitat_alexa_bridge [v1.2.0]`).
- 🟠 **Echo Speaks-Compatible Child Driver** — Implements `SpeechSynthesis`, `Notification`, `AudioNotification`, `AudioVolume`, and `MusicPlayer` capabilities plus Rule Machine parity commands (`voiceCmdAsText`, `playWeather`, `playAnnouncementAll`, `setVolumeSpeakAndRestore`, `playSoundByName`, `executeSequenceCommand`, `doNotDisturbOn`/`Off`, and more).
- 🔔 **Chime-Free Speak vs. Chime Announce** — Individual speakers store both `notify.*_speak` (chime-free TTS) and `notify.*_announce` (plays the Alexa "da-ding" chime before speaking). Whole-house `playAnnouncementAll()` uses `notify.everywhere_announce`.
- 📢 **Group-Wide Volume, DND & Custom Zones** — Auto-discovers **Everywhere** (`notify.everywhere_announce`) and custom Alexa speaker groups/zones (any standalone `notify.*_announce` without a `*_speak` sibling) for announcements. Group-wide `set_volume` and `set_dnd` fan out across all `alexa_devices` entities (syncing sibling child `level`/`volume`/`mute` and DND) when called on **Everywhere**.
- 🧼 **Clean Naming, Clear Debug Logs & Uninstall Hygiene** — Strips `(notify.*)` suffixes and `[Existing]`/`[Available]` tags automatically, preserves DNIs on speaker renames, logs the exact wrapper command invoked (`playTextAndResume`, `playTextAndRestore`, `setVolumeSpeakAndRestore`, etc.), auto-disables debug logging after 30 minutes, and deletes `ha_alexa_speakers.json` from File Manager on uninstall.

---

## 🏗️ Architecture & Command Flow

```mermaid
flowchart LR
    classDef hubitat fill:#ecfdf5,stroke:#059669,stroke-width:2px,color:#064e3b
    classDef ha fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#1e3a8a
    classDef echo fill:#fef3c7,stroke:#d97706,stroke-width:2px,color:#78350f
    classDef file fill:#f1f5f9,stroke:#475569,stroke-width:2px,color:#0f172a

    subgraph HUB["Hubitat Elevation"]
        APP["HA Alexa Devices Manager\n(Two-Page App)"]:::hubitat
        JSON[("ha_alexa_speakers.json\n(File Manager)")]:::file
        CHILD["HA Alexa Devices Child\n(Echo Speaker Devices)"]:::hubitat
        BRIDGE["HA Alexa Devices Bridge\n(Parent Driver)"]:::hubitat
    end

    subgraph HASS["Home Assistant (LAN :8123)"]
        API["GET /api/ & Script Config\n(Verify 7 modes/9 fields + v1.2.0)"]:::ha
        TMPL["POST /api/template\n(Verify alexa_devices + Export)"]:::ha
        SCRIPT["script.hubitat_alexa_bridge\n(7-Mode Dispatcher v1.2.0)"]:::ha
        NOTIFY["notify.send_message\n(speak / announce)"]:::ha
        ALEXA["alexa_devices\n(info_skill / text_command / send_sound)"]:::ha
        MP["media_player.volume_set\n(set_volume & Everywhere)"]:::ha
        DND["switch.turn_on / turn_off\n(set_dnd & Everywhere)"]:::ha
    end

    ECHO(("Amazon Echo\nSpeakers & Groups")):::echo

    APP -->|"Live Launch Check /\nSync Push Script"| API
    APP -->|"Check & Export Jinja2"| TMPL
    TMPL -->|"Save JSON"| JSON
    APP -->|"Create / Clean / Remove"| BRIDGE
    BRIDGE -->|"Sync Children"| CHILD
    CHILD -->|"childSpeak / childAnnounce\nchildInfoSkill / childVoiceCmd\nchildSetVolume / childSetDnd\nchildSendSound"| BRIDGE
    BRIDGE -->|"POST /api/services/\nscript/hubitat_alexa_bridge"| SCRIPT
    SCRIPT -->|"mode: speak / announce"| NOTIFY
    SCRIPT -->|"mode: info_skill / text_command / send_sound"| ALEXA
    SCRIPT -->|"mode: set_volume"| MP
    SCRIPT -->|"mode: set_dnd"| DND
    NOTIFY --> ECHO
    ALEXA --> ECHO
    MP --> ECHO
    DND --> ECHO
```

---

## 📦 Components in This Folder

| File | Role | Notes |
| :--- | :--- | :--- |
| **`HA_Alexa_Devices_Manager.groovy`** | Hubitat **App** | Two-page setup UI, live launch & `Test HA Connection` structural verification (`[v1.2.0]`, 7 modes, 9 fields), red mismatch gate blocking **Next**, synchronous auto-install/update, `/api/template` export (incl. `announce_entity_id`), uninstall cleanup |
| **`HA_Alexa_Devices_Bridge.groovy`** | Hubitat **Parent Driver** | Stores HA credentials, syncs child speakers (incl. `announceEntityId`), maintains shared HA WebSocket (`subscribe_entities`) & REST `/api/states` fallback sync, calls `script.hubitat_alexa_bridge`, routes `childSendSound`, syncs group volume & DND state |
| **`HA_Alexa_Devices_Child.groovy`** | Hubitat **Child Driver** | Echo Speaks-compatible commands, capabilities, info skills, voice commands, `playSoundByName()`, `executeSequenceCommand()`, `notify.*_announce` routing, `syncStateFromHA()`, exact command debug logging, physical DND sync |
| **`Hubitat Alexa Bridge.script`** | Home Assistant **Script** | Reference YAML for the unified 7-mode dispatcher (`[v1.2.0]`) — auto-installed by the Manager app |
| **`packageManifest.json`** | **HPM** Manifest | Hubitat Package Manager metadata (`v1.5.1`) for the 1 app + 2 drivers suite |
| **`Jinja2 Helper Template.txt`** | HA **Template** | Optional manual export template matching the app's built-in discovery query (includes `announce_entity_id`) |

*(Note: `ha_alexa_speakers.json` is generated automatically in Hubitat File Manager at runtime and isn't committed to this repository.)*

---

## 🧭 Supported HA Script Modes (`script.hubitat_alexa_bridge [v1.2.0]`)

| Mode | Tag | Home Assistant Action | Required Fields | Optional Fields |
| :--- | :---: | :--- | :--- | :--- |
| **`speak`** | 🟢 No Chime | `notify.send_message` | `entity_id`, `message` | — |
| **`announce`** | 🔵 Chime / Group | `notify.send_message` | `entity_id`, `message` | `title` *(defaults to `Hubitat`)* |
| **`info_skill`** | 🟣 Built-in Skill | `alexa_devices.send_info_skill` | `entity_id`, `info_skill` | — |
| **`text_command`** | 🟠 Voice Cmd | `alexa_devices.send_text_command` | `entity_id`, `text_command` | — |
| **`set_volume`** | ⚪ Volume | `media_player.volume_set` | `entity_id`, `volume` *(0–100)* | — |
| **`set_dnd`** | 🔴 Physical DND | `switch.turn_on` / `switch.turn_off` | `entity_id`, `dnd_enabled` *(bool)* | — |
| **`send_sound`** | 🎵 Sound FX | `alexa_devices.send_sound` | `entity_id`, `sound` | — |

**Valid `info_skill` values:** `weather`, `date`, `time`, `traffic`, `national_news`, `flash_briefing`, `fun_fact`, `tell_joke`.

**`executeSequenceCommand()` & `playSoundByName()`:**
- Accepts Echo Speaks-style sequence strings (using `,,`-delimited multi-step chains): `sound::<name_or_id>`, `speak::<text>`, `whisper::<text>`, `announcement::<text>` / `announce::<text>`, `volume::<0-100>`, `textcommand::<cmd>` / `voicecmdastext::<cmd>`, `dnd::<on|off>`, plus `weather`, `traffic`, `flashbriefing`, `funfact`, `goodnews`, `joke`, and `calendar*`.
- `doorbell` / `doorbell_chime` (`amzn_sfx_doorbell_chime_01`) and raw `amzn_sfx_*` IDs route to `alexa_devices.send_sound`. `laser_battle` routes to SSML `<audio src="soundbank://soundlibrary/scifi/amzn_sfx_scifi_laser_gun_battle_01"/>` via `notify.send_message` *(note: `amzn_sfx_scifi_shields_up_01` is rejected by Amazon with a Simon Says error despite appearing in Home Assistant's docs and is not included)*.
- In sequences, SSML `sound::` + `speak::`/`whisper::` steps are combined into a single SSML message; `send_sound` `sound::` steps wait 2 seconds before firing remaining steps.

**SSML, Emotion & Quiet-Hours Notes:**
- `whisperSpeak()` and `speakSsml()` (`<break>`, `<amazon:effect name="whispered">`, `<audio src="..."/>`) work via `notify.send_message`. Hubitat Live Logs strips XML tags when displaying log lines, so wrapped tags may appear as plain text in logs even though they are sent to HA.
- `<amazon:emotion>` (`speakWithEmotion`) is transmitted properly, though Amazon's effect can be subtle on short phrases and may vary by Echo voice/locale.
- Quiet-Hours settings are strictly **per-device** (setting Quiet-Hours on a group device like **Everywhere** does not override individual speakers, and vice versa). Set **Quiet-Hours behavior for speak()** to **Disabled** to turn it off — no need to clear your saved start/end times or modes.

---

## 🚀 Quick Start (4 Steps)

1. **Have Home Assistant running** on your LAN (reachable by your Hubitat hub).
2. **Add the `alexa_devices` integration** in Home Assistant, sign in to Amazon, and confirm at least one Echo speaker is discovered.
3. **Create a Long-Lived Access Token** in Home Assistant (**Profile → Security → Long-lived access tokens → Create token**), name it (e.g., `hubitat-alexa-bridge`), and copy it immediately—Home Assistant only shows it once.
4. **Install HA Alexa Devices Bridge via Hubitat Package Manager (HPM)** and complete setup:
   - Open **Apps → + Add User App → HA Alexa Devices Manager**.
   - **Page 1 (Connection Setup):**
     - Enter **Home Assistant Base URL** (IP or hostname, e.g., `10.0.0.87`), **Home Assistant Port** (default `8123`), and your **Long-Lived Access Token**.
     - Keep **Home Assistant Bridge Script Entity ID** as `script.hubitat_alexa_bridge` (the `script.` prefix is added automatically if omitted).
     - Click **Test HA Connection** — the app verifies HA connectivity, confirms `alexa_devices` is installed with at least one speaker, checks `script.hubitat_alexa_bridge` structurally against `[v1.2.0]` (all 7 modes & 9 fields), and **automatically installs or updates the script** synchronously when **Auto-install / auto-update HA script** is enabled (ON by default).
     - Optionally enable **Toggle On if Hubitat Login Security is set on this Hub** (for File Manager cleanup on uninstall) and adjust debug logging under **4. Logging** (auto-off after 30 minutes).
   - **Page 2 (Export & Select Speakers):** Click **Export HA Alexa Speakers Entries to Hubitat**, select the Echo speakers you want to manage, and click **Done** to create/sync child devices.

---

## 🔧 Optional Manual Setup & Verification

If you prefer not to use HPM or automatic script installation, you can still install manually:

- **Manual Hubitat Code Install:**
  - **`Drivers Code`:** `HA_Alexa_Devices_Bridge.groovy` and `HA_Alexa_Devices_Child.groovy`
  - **`Apps Code`:** `HA_Alexa_Devices_Manager.groovy`
- **Manual HA Script Install:**
  Disable **Auto-install / auto-update HA script** on Page 1, then in Home Assistant go to **Settings → Automations & scenes → Scripts → + Add Script → ⋮ Edit in YAML**, paste **`Hubitat Alexa Bridge.script`**, and save. (Clicking **Install / Update HA Script (v1.2.0)** on Page 1 will overwrite any custom edits to that script.)
- **Manual Entity Discovery (`Jinja2 Helper Template.txt`):**
  Paste **`Jinja2 Helper Template.txt`** into **Developer Tools → Template** to inspect the exact JSON array the Manager app queries:
  ```json
  {
    "name": "Kitchen Echo Speak",
    "entity_id": "notify.kitchen_echo_speak",
    "announce_entity_id": "notify.kitchen_echo_announce",
    "media_player_entity_id": "media_player.kitchen_echo",
    "dnd_switch_entity_id": "switch.kitchen_echo_do_not_disturb"
  }
  ```
- **Test the Script Directly in HA** (**Developer Tools → Actions** → `script.hubitat_alexa_bridge`):
  ```yaml
  mode: speak
  entity_id: <your_notify_speak_entity_id>
  message: Bridge test from Home Assistant
  ```

---

## 📝 Release History

- **v1.5.2 (2026-12-29):** Updated `script.hubitat_alexa_bridge` to **`[v1.2.1]`** with **`mode: queued`** and **`max: 25`** so back-to-back Rule Machine commands (e.g., `doNotDisturbOff`, `voiceCmdAsText`, `setVolume`) queue in order instead of being silently dropped by Home Assistant's default `mode: single`. Also hardened `unmute()` in `HA_Alexa_Devices_Child.groovy` so calling it on an already-unmuted speaker does not reset volume to `30`. *(Requires opening **HA Alexa Devices Manager** once after updating to push script `[v1.2.1]` to Home Assistant.)*
- **v1.5.1 (2026-12-27):** Live-tested & hardened release: displayed `v1.5.1` in the Manager app title badge and as a `version` attribute on both parent and child drivers; fixed the 60-second WebSocket reconnect loop caused by async `status: closing` events on intentional reconnect; routed `laser_battle` via SSML `<audio src="soundbank://soundlibrary/scifi/amzn_sfx_scifi_laser_gun_battle_01"/>` (`notify.send_message`) and removed `amzn_sfx_scifi_shields_up_01` (rejected by Amazon with a Simon Says error); combined/paced `sound::` + `speak::`/`whisper::` sequence steps (single SSML call for SSML sounds, 2-second delay after `send_sound`); replaced `timeOfDayIsBetween()` with driver-safe `toDateTime()` minute-of-day Quiet-Hours window matching (supports overnight ranges). HA script stays at `[v1.2.0]` (no script update required).
- **v1.5.0 (2026-12-27):** Added SSML & Whisper helpers (`whisperSpeak`, `speakWithEmotion`, `speakSsml`, and `whisper::` sequence step), zero-YAML **Alarm, Timer & Reminder** attributes (`nextAlarm`, `nextTimer`, `nextReminder`) synced over the shared WebSocket, expanded `SOUND_MAP` (`laser_battle`, `shields_up` alongside `doorbell`), and opt-in **Quiet-Hours Guardrails** (`quietHoursAction`: `off` / `whisper` / `block`, `quietHoursStart`/`End`, and `quietModes`). HA script stays at `[v1.2.0]` (no script update required).
- **v1.4.0 (2026-12-27):** Added zero-YAML **Last-Called Speaker** tracking using Home Assistant's native `alexa_devices` `event.*` entities on the existing shared WebSocket (`lastCalledDevice`, `lastCalledEntityId`, `lastCalledTimestamp`, `lastVoiceCommand`, `lastVoiceReply`, and `lastVoicePerson` attributes on the parent bridge) plus `speakLastCalled` and `announceLastCalled` commands on both the parent bridge and child drivers. HA script stays at `[v1.2.0]` (no script update required).
- **v1.3.0 (2026-12-27):** Added two-way Home Assistant WebSocket state sync (`subscribe_entities`) with automatic reconnect backoff and optional REST `/api/states` fallback polling in `HA_Alexa_Devices_Bridge.groovy` (`wsStatus` attribute, `reconnectWebSocket` and `syncStatesNow` commands, `enableWebSocketSync` and `pollInterval` preferences), plus `syncStateFromHA()` on `HA_Alexa_Devices_Child.groovy` to sync `volume`, `level`, `mute`, `status`, `doNotDisturb`, and `onlineStatus` only when changed. HA script stays at `[v1.2.0]` (no script update required).
- **v1.2.1 (2026-12-26):** Updated speaker discovery and export (`HA_Alexa_Devices_Manager.groovy` & `Jinja2 Helper Template.txt`) to include custom Alexa speaker groups/zones (any standalone `notify.*_announce` entity without a matching `*_speak` sibling) for announcements, while skipping fuzzy `media_player`/`do_not_disturb` matching on standalone groups. Group-wide `set_volume` and `set_dnd` remain scoped to `notify.everywhere_announce`. HA script stays at `[v1.2.0]` (no script update required).
- **v1.2.0 (2026-12-26):** Updated `set_volume` in `script.hubitat_alexa_bridge [v1.2.0]` to fan out to all `media_player.*` entities exposed by `alexa_devices` when called on the **Everywhere** group (`notify.everywhere_announce`), matching `set_dnd`, and updated `HA_Alexa_Devices_Bridge.groovy` to sync sibling child `level`, `volume`, and `mute` attributes.
- **v1.1.1 (2026-12-26):** Fixed individual-speaker `playAnnouncement()` to target `notify.*_announce` (with automatic fallback from `_speak`) so the Alexa notification chime plays on single Echo devices. Added exact entry-point debug logging (including `volume`, `restoreVolume`, and resolved `announce` entity) for wrapper commands such as `playTextAndResume`, `playTextAndRestore`, `setVolumeSpeakAndRestore`, `setVolumeAndSpeak`, and `deviceNotification`.
- **v1.1.0 (2026-12-26):** Added `executeSequenceCommand()` and `playSoundByName()` plus the 7th `send_sound` mode (`alexa_devices.send_sound`) in `script.hubitat_alexa_bridge [v1.1.0]`. Added live launch verification, structural script validation (7 modes & 9 fields), red mismatch banners + hard **Next** gate, and synchronous script install/update.
- **v1.0.0 (2026-12-26):** Initial HPM release with two-page Manager app, parent bridge driver, Echo Speaks-compatible child driver, 6-mode HA script dispatcher, group-wide DND on Everywhere, and File Manager cleanup on uninstall.

---

## 🛠️ Troubleshooting

| Symptom | Status | Likely Cause & Fix |
| :--- | :---: | :--- |
| **`HTTP 401`** | 🔴 Auth | Invalid or expired Home Assistant Long-Lived Access Token. Regenerate under **Profile → Security**. |
| **Alexa Missing / No Speakers on Page 1** | 🔴 Setup | Install Home Assistant's `alexa_devices` integration and verify at least one `notify.*_speak` entity exists before advancing to Page 2. |
| **`Next Blocked` / `Script Outdated` (Red)** | 🔴 Version | Existing HA script is missing `[v1.2.0]` or is missing a required field/mode. Click **Test HA Connection** or **Install / Update HA Script (v1.2.0)** (note: overwrites custom YAML edits). |
| **`HTTP 404` on commands** | 🔴 Missing | `script.hubitat_alexa_bridge` does not exist in HA (or doesn't match the **Bridge Script Entity ID** setting). Click **Install / Update HA Script (v1.2.0)** on Page 1. |
| **`HTTP 400` on commands** | 🟡 Payload | Verify the script YAML fields match `Hubitat Alexa Bridge.script`. |
| **`File Sync Error 401/403`** | 🟡 Local Auth | Hubitat login security blocked `http://127.0.0.1:8080/local/ha_alexa_speakers.json`. Enable **Toggle On if Hubitat Login Security is set on this Hub** on Page 1. |
| **Chime before speech** | 🟢 Normal | Expected on `playAnnouncement()` / `playAnnouncementAll()` (`notify.*_announce`). `speak()` (`notify.*_speak`) is chime-free. |
| **`set_volume` on `everywhere`** | 🟢 Group | Calling `set_volume` on **Everywhere** (`notify.everywhere_announce`) automatically fans out to all `media_player.*` entities in `alexa_devices` and syncs sibling child `level`/`volume`/`mute` attributes. |

---

## 📄 License

Copyright © 2026 Kurt Sanders (SanderSoft). Licensed under the Apache License, Version 2.0.
