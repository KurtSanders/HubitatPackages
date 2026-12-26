# 🔊 HA Alexa Devices Bridge for Hubitat Elevation

`🟢 Platform: Hubitat Elevation` · `🔵 Backend: Home Assistant alexa_devices` · `🟣 Script: script.hubitat_alexa_bridge [v1.0.0]` · `⚪ License: Apache 2.0`

> **Local-first, cookie-free Alexa TTS, announcements, voice commands, info skills, volume control, and physical Do Not Disturb sync for Hubitat Elevation** — powered by Home Assistant's native `alexa_devices` integration. No Echo Speaks server, no Raspberry Pi cookie renewals, and zero external TTS dependencies.

---

## ✨ Highlights

- 🟢 **Zero Echo Speaks / Cookie Churn** — Replaces legacy Echo Speaks servers with Home Assistant's native `alexa_devices` integration.
- ⚡ **Zero-Manual-YAML Onboarding** — The two-page **HA Alexa Devices Manager** verifies Home Assistant connectivity, confirms `alexa_devices` is installed with at least one Echo speaker, and automatically installs or updates `script.hubitat_alexa_bridge` `[v1.0.0]` when missing or outdated (while honoring any existing `[v1.0.0]` script untouched).
- 🔵 **Two-Page Manager App** — Styled Hubitat setup UI with split host/port fields, **Test HA Connection** pre-checks, opt-in auto-install/update (default **ON**) plus manual **Install / Update HA Script (v1.0.0)** button, optional Hubitat login-security cleanup toggle, one-click `/api/template` export, and child speaker selection synced on **Done**.
- 🟣 **Single Unified HA Script** — Routes **6 modes** (`speak`, `announce`, `info_skill`, `text_command`, `set_volume`, `set_dnd`) through one Home Assistant script (`script.hubitat_alexa_bridge`).
- 🟠 **Echo Speaks-Compatible Child Driver** — Implements `SpeechSynthesis`, `Notification`, `AudioNotification`, `AudioVolume`, and `MusicPlayer` capabilities plus Rule Machine parity commands (`voiceCmdAsText`, `playWeather`, `playAnnouncementAll`, `setVolumeSpeakAndRestore`, `doNotDisturbOn`/`Off`, and more).
- 📢 **Group-Wide DND & Announcements** — Supports `notify.everywhere_announce` for whole-house announcements and toggles `switch.*_do_not_disturb` across all Echo devices in the integration when DND is called on the Everywhere group.
- 🧼 **Clean Naming & Uninstall Hygiene** — Strips `(notify.*)` suffixes and `[Existing]`/`[Available]` tags automatically, preserves DNIs on speaker renames, auto-disables debug logging after 30 minutes, and deletes `ha_alexa_speakers.json` from File Manager on uninstall.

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
        API["GET /api/ & Script Config\n(Verify + Auto-Install v1.0.0)"]:::ha
        TMPL["POST /api/template\n(Verify alexa_devices + Export)"]:::ha
        SCRIPT["script.hubitat_alexa_bridge\n(6-Mode Dispatcher v1.0.0)"]:::ha
        NOTIFY["notify.send_message\n(speak / announce)"]:::ha
        ALEXA["alexa_devices\n(info_skill / text_command)"]:::ha
        MP["media_player.volume_set\n(set_volume)"]:::ha
        DND["switch.turn_on / turn_off\n(set_dnd & Everywhere)"]:::ha
    end

    ECHO(("Amazon Echo\nSpeakers & Groups")):::echo

    APP -->|"Test Connection /\nPush Script"| API
    APP -->|"Check & Export Jinja2"| TMPL
    TMPL -->|"Save JSON"| JSON
    APP -->|"Create / Clean / Remove"| BRIDGE
    BRIDGE -->|"Sync Children"| CHILD
    CHILD -->|"childSpeak / childAnnounce\nchildInfoSkill / childVoiceCmd\nchildSetVolume / childSetDnd"| BRIDGE
    BRIDGE -->|"POST /api/services/\nscript/hubitat_alexa_bridge"| SCRIPT
    SCRIPT -->|"mode: speak / announce"| NOTIFY
    SCRIPT -->|"mode: info_skill / text_command"| ALEXA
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
| **`HA_Alexa_Devices_Manager.groovy`** | Hubitat **App** | Two-page setup UI, HA/script/`alexa_devices` pre-checks, auto-install/update `[v1.0.0]` script, `/api/template` export, speaker selector, uninstall File Manager cleanup |
| **`HA_Alexa_Devices_Bridge.groovy`** | Hubitat **Parent Driver** | Stores HA credentials, syncs child speakers, calls `script.hubitat_alexa_bridge`, syncs group DND state |
| **`HA_Alexa_Devices_Child.groovy`** | Hubitat **Child Driver** | Echo Speaks-compatible commands, capabilities, info skills, voice commands, and physical DND sync |
| **`Hubitat Alexa Bridge.script`** | Home Assistant **Script** | Reference YAML for the unified 6-mode dispatcher (`[v1.0.0]`) — auto-installed by the Manager app |
| **`packageManifest.json`** | **HPM** Manifest | Hubitat Package Manager metadata for the 1 app + 2 drivers suite |
| **`Jinja2 Helper Template.txt`** | HA **Template** | Optional manual export template matching the app's built-in discovery query |

*(Note: `ha_alexa_speakers.json` is generated automatically in Hubitat File Manager at runtime and isn't committed to this repository.)*

---

## 🧭 Supported HA Script Modes (`script.hubitat_alexa_bridge`)

| Mode | Tag | Home Assistant Action | Required Fields | Optional Fields |
| :--- | :---: | :--- | :--- | :--- |
| **`speak`** | 🟢 No Chime | `notify.send_message` | `entity_id`, `message` | — |
| **`announce`** | 🔵 Chime / Group | `notify.send_message` | `entity_id`, `message` | `title` *(defaults to `Hubitat`)* |
| **`info_skill`** | 🟣 Built-in Skill | `alexa_devices.send_info_skill` | `entity_id`, `info_skill` | — |
| **`text_command`** | 🟠 Voice Cmd | `alexa_devices.send_text_command` | `entity_id`, `text_command` | — |
| **`set_volume`** | ⚪ Volume | `media_player.volume_set` | `entity_id`, `volume` *(0–100)* | — |
| **`set_dnd`** | 🔴 Physical DND | `switch.turn_on` / `switch.turn_off` | `entity_id`, `dnd_enabled` *(bool)* | — |

**Valid `info_skill` values:** `weather`, `date`, `time`, `traffic`, `national_news`, `flash_briefing`, `fun_fact`, `tell_joke`.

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
     - Click **Test HA Connection** — the app verifies HA connectivity, confirms `alexa_devices` is installed with at least one speaker, checks `script.hubitat_alexa_bridge` against `[v1.0.0]`, and **automatically installs or updates the script** when **Auto-install / auto-update HA script** is enabled (ON by default; existing `[v1.0.0]` scripts are left untouched).
     - Optionally enable **Toggle On if Hubitat Login Security is set on this Hub** (for File Manager cleanup on uninstall) and adjust debug logging under **4. Logging** (auto-off after 30 minutes).
   - **Page 2 (Export & Select Speakers):** Click **Export HA Alexa Speakers Entries to Hubitat**, select the Echo speakers you want to manage, and click **Done** to create/sync child devices.

---

## 🔧 Optional Manual Setup & Verification

If you prefer not to use HPM or automatic script installation, you can still install manually:

- **Manual Hubitat Code Install:**
  - **`Drivers Code`:** `HA_Alexa_Devices_Bridge.groovy` and `HA_Alexa_Devices_Child.groovy`
  - **`Apps Code`:** `HA_Alexa_Devices_Manager.groovy`
- **Manual HA Script Install:**
  Disable **Auto-install / auto-update HA script** on Page 1, then in Home Assistant go to **Settings → Automations & scenes → Scripts → + Add Script → ⋮ Edit in YAML**, paste **`Hubitat Alexa Bridge.script`**, and save. (Clicking **Install / Update HA Script (v1.0.0)** on Page 1 will overwrite any custom edits to that script.)
- **Manual Entity Discovery (`Jinja2 Helper Template.txt`):**
  Paste **`Jinja2 Helper Template.txt`** into **Developer Tools → Template** to inspect the exact JSON array the Manager app queries:
  ```json
  {
    "name": "Kitchen Echo Speak",
    "entity_id": "notify.kitchen_echo_speak",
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

## 🛠️ Troubleshooting

| Symptom | Status | Likely Cause & Fix |
| :--- | :---: | :--- |
| **`HTTP 401`** | 🔴 Auth | Invalid or expired Home Assistant Long-Lived Access Token. Regenerate under **Profile → Security**. |
| **Alexa Missing / No Speakers on Page 1** | 🔴 Setup | Install Home Assistant's `alexa_devices` integration and verify at least one `notify.*_speak` entity exists before advancing to Page 2. |
| **`HTTP 404` on commands** | 🔴 Missing | `script.hubitat_alexa_bridge` does not exist in HA (or doesn't match the **Bridge Script Entity ID** setting). Click **Install / Update HA Script (v1.0.0)** on Page 1. |
| **`Script Outdated` warning** | 🟡 Version | Existing script doesn't carry `[v1.0.0]` in its description. Click **Install / Update HA Script (v1.0.0)** (note: overwrites custom YAML edits) or add `[v1.0.0]` if customized. |
| **`HTTP 400` on commands** | 🟡 Payload | Verify the script YAML fields match `Hubitat Alexa Bridge.script`. |
| **`File Sync Error 401/403`** | 🟡 Local Auth | Hubitat login security blocked `http://127.0.0.1:8080/local/ha_alexa_speakers.json`. Enable **Toggle On if Hubitat Login Security is set on this Hub** on Page 1. |
| **Chime before speech** | 🟢 Normal | Expected on Multi-Room Music `_announce` groups (like `notify.everywhere_announce`). Individual `_speak` entities are chime-free. |
| **`set_volume` skips on `everywhere`** | 🟡 Group | Speaker groups don't always expose a `media_player.*` entity directly in HA Template Editor. *(Group-wide `set_dnd` on `notify.everywhere_announce` automatically targets all `switch.*_do_not_disturb` entities in `alexa_devices`.)* |

---

## 📄 License

Copyright © 2026 Kurt Sanders (SanderSoft). Licensed under the Apache License, Version 2.0.
