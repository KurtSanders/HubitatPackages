/**
 *  HA Alexa Devices Child (Driver)
 *
 *  Copyright 2026 Kurt Sanders (SanderSoft)
 *
 *  Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License. You may obtain a copy of the License at:
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */

import groovy.transform.Field

@Field static final String DRIVER_VERSION = "1.5.2"

@Field static final Map<String, String> VOICE_CMD_MAP = [
    playWeather         : "what is the weather",
    playTraffic         : "how is the traffic",
    playFlashBrief      : "play my flash briefing",
    playFunFact         : "tell me a fun fact",
    playGoodNews        : "tell me the good news",
    playJoke            : "tell me a joke",
    playSingASong       : "sing a song",
    playTellStory       : "tell me a story",
    playCalendarToday   : "what is on my calendar today",
    playCalendarTomorrow: "what is on my calendar tomorrow",
    playCalendarNext    : "what is my next calendar event"
]

@Field static final Map<String, String> INFO_SKILL_MAP = [
    playWeather   : "weather",
    playTraffic   : "traffic",
    playFlashBrief: "flash_briefing",
    playFunFact   : "fun_fact",
    playGoodNews  : "national_news"
]

// Friendly shorthand -> verified alexa_devices.send_sound IDs.
// Raw amzn_sfx_* IDs and unmapped names are passed straight through to alexa_devices.send_sound.
@Field static final Map<String, String> SOUND_MAP = [
    doorbell      : "amzn_sfx_doorbell_chime_01",
    doorbell_chime: "amzn_sfx_doorbell_chime_01"
]

// SSML soundbank URIs played via notify.send_message <audio src="..."/>.
@Field static final Map<String, String> SSML_SOUND_MAP = [
    laser_battle: "soundbank://soundlibrary/scifi/amzn_sfx_scifi_laser_gun_battle_01"
]

metadata {
    definition(
        name: "HA Alexa Devices Child",
        namespace: "kurtsanders",
        author: "SanderSoft",
        description: "Echo Speaks-compatible child speaker driver backed by Home Assistant alexa_devices bridge."
    ) {
        capability "AudioNotification"
        capability "AudioVolume"
        capability "MusicPlayer"
        capability "Notification"
        capability "Refresh"
        capability "Sensor"
        capability "SpeechSynthesis"

        attribute "alarmVolume", "number"
        attribute "doNotDisturb", "string"
        attribute "lastAnnouncement", "string"
        attribute "lastSpeakCmd", "string"
        attribute "lastUpdated", "string"
        attribute "mediaSource", "string"
        attribute "nextAlarm", "string"
        attribute "nextReminder", "string"
        attribute "nextTimer", "string"
        attribute "onlineStatus", "string"
        attribute "status", "string"
        attribute "version", "string"
        attribute "volume", "number"

        // Core & speech/announce parity commands
        command "replayText"
        command "doNotDisturbOn"
        command "doNotDisturbOff"
        command "setAlarmVolume", [[name: "Alarm Volume*", type: "NUMBER", description: "Sets alarm volume state"]]
        command "renameDevice", [[name: "New Device Name*", type: "STRING", description: "Updates device label"]]

        command "playWeather", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playSingASong", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playFlashBrief", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playFunFact", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playGoodNews", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playTraffic", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playJoke", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playTellStory", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]

        command "sayGoodbye", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "sayGoodNight", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "sayBirthday", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "sayCompliment", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "sayGoodMorning", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "sayWelcomeHome", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]

        command "parallelPlayAnnouncement", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"]]
        command "playAnnouncement", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"], [name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playAnnouncementIgnore", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"], [name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playAnnouncementAll", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"]]

        command "playCalendarToday", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playCalendarTomorrow", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]
        command "playCalendarNext", [[name: "Set Volume", type: "NUMBER"], [name: "Restore Volume", type: "NUMBER"]]

        command "storeCurrentVolume"
        command "restoreLastVolume"
        command "togglePlayback"
        command "setVolumeAndSpeak", [[name: "Volume*", type: "NUMBER"], [name: "Message to Speak*", type: "STRING"]]
        command "setVolumeSpeakAndRestore", [[name: "Volume*", type: "NUMBER"], [name: "Message to Speak*", type: "STRING"], [name: "Restore Volume", type: "NUMBER"]]
        command "speechTest"
        command "speakIgnoreDnd", [[name: "Message to Speak (Ignores Do Not Disturb)*", type: "STRING"], [name: "Set Volume", type: "NUMBER"], [name: "Voice", type: "STRING"]]
        command "sendTestAnnouncement"
        command "sendTestAnnouncementAll"

        command "parallelSpeak", [[name: "Message to Speak*", type: "STRING"]]
        command "parallelSpeakIgnoreDnd", [[name: "Message to Speak (Ignores Do Not Disturb)*", type: "STRING"]]
        command "voiceCmdAsText", [[name: "Voice Command as Text*", type: "STRING"]]
        command "playSoundByName", [[name: "Sound Name or ID*", type: "STRING", description: "e.g. doorbell or amzn_sfx_doorbell_chime_01"]]
        command "executeSequenceCommand", [[name: "Sequence Command*", type: "STRING", description: "e.g. sound::doorbell, volume::50, whisper::Hello"]]
        command "speakLastCalled", [[name: "Message to Speak*", type: "STRING"], [name: "Set Volume", type: "NUMBER"]]
        command "announceLastCalled", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"]]
        command "whisperSpeak", [[name: "Message to Whisper*", type: "STRING"], [name: "Set Volume", type: "NUMBER"]]
        command "speakWithEmotion", [
            [name: "Message*", type: "STRING"],
            [name: "Emotion*", type: "ENUM", constraints: ["excited", "disappointed"]],
            [name: "Intensity", type: "ENUM", constraints: ["low", "medium", "high"]],
            [name: "Set Volume", type: "NUMBER"]
        ]
        command "speakSsml", [[name: "SSML Markup (inner or wrapped)*", type: "STRING"], [name: "Set Volume", type: "NUMBER"]]
    }

    preferences {
        input "logEnable", "bool", title: "Enable debug logging", defaultValue: true
        input "sendDevNotifAsAnnouncement", "bool", title: "Send deviceNotification as Announcement", defaultValue: false
        input "quietHoursAction", "enum", title: "Quiet-Hours behavior for speak()", options: [
            "off"    : "Disabled",
            "whisper": "Automatically whisper",
            "block"  : "Block speech (unless ignoreDnd)"
        ], defaultValue: "off", required: false
        input "quietHoursStart", "time", title: "Quiet-Hours start time (optional)", required: false
        input "quietHoursEnd", "time", title: "Quiet-Hours end time (optional)", required: false
        input "quietModes", "string", title: "Quiet Hubitat modes (optional, comma-separated e.g. Night, Sleep)", required: false
    }
}

void installed() {
    sendEvent(name: "status", value: "stopped")
    sendEvent(name: "onlineStatus", value: "online")
    sendEvent(name: "doNotDisturb", value: "false")
    sendEvent(name: "mute", value: "unmuted")
    if (device.currentValue("level") == null) sendEvent(name: "level", value: 30)
    if (device.currentValue("volume") == null) sendEvent(name: "volume", value: 30)
    if (device.currentValue("alarmVolume") == null) sendEvent(name: "alarmVolume", value: 30)
    initialize()
}

void updated() {
    initialize()
}

void initialize() {
    if (settings?.logEnable) runIn(1800, "logsOff")
    sendEvent(name: "version", value: DRIVER_VERSION)
    sendEvent(name: "lastUpdated", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
}

void logsOff() {
    device.updateSetting("logEnable", [value: "false", type: "bool"])
    log.debug "${device.displayName}: Debug logging auto-disabled"
}

private String speakerEntityId() {
    String dni = device.deviceNetworkId ?: ""
    int idx = dni.indexOf("-ha-alexa-")
    return (idx >= 0) ? dni.substring(idx + 10) : (state.entityId ?: "")
}

private String announceEntityId() {
    String speakId = speakerEntityId()
    if (!speakId) return ""
    if (speakId.endsWith("_announce")) return speakId
    String stored = device.getDataValue("announceEntityId")?.toString()?.trim()
    if (stored) return stored
    // Fallback for existing child devices prior to re-export: swap _speak -> _announce
    return speakId.endsWith("_speak") ? speakId.replaceFirst(/_speak$/, "_announce") : speakId
}

void refresh() {
    sendEvent(name: "lastUpdated", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
    parent?.childInitiatedRefresh()
}

void syncStateFromHA(Map updates) {
    if (!updates) return
    boolean changed = false
    ["level", "volume", "mute", "status", "doNotDisturb", "onlineStatus", "nextAlarm", "nextTimer", "nextReminder"].each { attr ->
        if (updates.containsKey(attr) && updates[attr] != null) {
            def nextVal = updates[attr]
            def curVal = device.currentValue(attr)
            if (curVal?.toString() != nextVal.toString()) {
                sendEvent(name: attr, value: nextVal)
                changed = true
            }
        }
    }
    if (changed) {
        sendEvent(name: "lastUpdated", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
    }
}

private boolean isQuietHours() {
    String action = settings?.quietHoursAction?.toString() ?: "off"
    if (action == "off") return false

    if (settings?.quietModes) {
        List<String> modes = settings.quietModes.toString().split(',').collect { it.trim().toLowerCase() }.findAll { it }
        if (modes && location?.mode && modes.contains(location.mode.toLowerCase())) {
            return true
        }
    }

    if (settings?.quietHoursStart && settings?.quietHoursEnd) {
        try {
            def tz = location.timeZone ?: TimeZone.getDefault()
            Date startDt = toDateTime(settings.quietHoursStart.toString())
            Date endDt = toDateTime(settings.quietHoursEnd.toString())
            Date nowDt = new Date()
            int startMin = (startDt.format("HH", tz) as int) * 60 + (startDt.format("mm", tz) as int)
            int endMin   = (endDt.format("HH", tz) as int) * 60 + (endDt.format("mm", tz) as int)
            int nowMin   = (nowDt.format("HH", tz) as int) * 60 + (nowDt.format("mm", tz) as int)
            if (startMin == endMin) return false
            return (startMin < endMin)
                ? (nowMin >= startMin && nowMin < endMin)
                : (nowMin >= startMin || nowMin < endMin)
        } catch (Exception e) {
            if (settings?.logEnable) log.debug "${device.displayName}: Quiet-Hours time check failed: ${e.message}"
        }
    }
    return false
}

// --- Speech & Notifications ---
void speak(String msg, volume = null, String voice = null, Boolean ignoreDnd = false) {
    if (!msg) return
    if (!ignoreDnd && device.currentValue("doNotDisturb") == "true") {
        if (settings?.logEnable) log.debug "${device.displayName}: speak blocked by doNotDisturb"
        return
    }

    String outMsg = msg
    if (!ignoreDnd && isQuietHours()) {
        String qAction = settings?.quietHoursAction?.toString() ?: "off"
        if (qAction == "block") {
            if (settings?.logEnable) log.debug "${device.displayName}: speak blocked by Quiet-Hours guardrail"
            return
        } else if (qAction == "whisper" && !outMsg.contains('name="whispered"')) {
            outMsg = "<amazon:effect name=\"whispered\">${outMsg}</amazon:effect>"
            if (settings?.logEnable) log.debug "${device.displayName}: Quiet-Hours auto-whisper applied"
        }
    }

    if (volume != null) setVolume(volume)

    sendEvent(name: "lastSpeakCmd", value: outMsg, isStateChange: true)
    if (parent) {
        if (settings?.logEnable) {
            String dndTag = ignoreDnd ? ", ignoreDnd=true" : ""
            log.debug "${device.displayName}: speak('${outMsg}'${dndTag}) -> ${speakerEntityId()}"
        }
        parent.childSpeak(speakerEntityId(), outMsg, voice)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for speak()"
    }

    if (state.restoreAfterSpeak != null) {
        Integer rVol = state.restoreAfterSpeak as Integer
        state.remove("restoreAfterSpeak")
        if (settings?.logEnable) log.debug "${device.displayName}: Scheduling restoreVolumeDelayed(vol=${rVol}) in 2s"
        runIn(2, "restoreVolumeDelayed", [data: [vol: rVol]])
    }
}

void restoreVolumeDelayed(Map data) {
    if (data?.vol != null) {
        if (settings?.logEnable) log.debug "${device.displayName}: restoreVolumeDelayed(vol=${data.vol})"
        setVolume(data.vol)
    }
}

void speakIgnoreDnd(String msg, volume = null, String voice = null) {
    if (settings?.logEnable) log.debug "${device.displayName}: speakIgnoreDnd('${msg}', volume=${volume})"
    speak(msg, volume, voice, true)
}

void parallelSpeak(String msg) {
    if (settings?.logEnable) log.debug "${device.displayName}: parallelSpeak('${msg}')"
    speak(msg, null, null, false)
}

void parallelSpeakIgnoreDnd(String msg) {
    if (settings?.logEnable) log.debug "${device.displayName}: parallelSpeakIgnoreDnd('${msg}')"
    speak(msg, null, null, true)
}

void setVolumeAndSpeak(volume, String msg) {
    if (settings?.logEnable) log.debug "${device.displayName}: setVolumeAndSpeak(volume=${volume}, msg='${msg}')"
    speak(msg, volume, null, false)
}

void setVolumeSpeakAndRestore(volume, String msg, restoreVolume = null) {
    Integer targetRestore = (restoreVolume != null)
        ? (restoreVolume as Integer)
        : (device.currentValue("level") != null ? device.currentValue("level").toInteger() : null)
    if (settings?.logEnable) {
        log.debug "${device.displayName}: setVolumeSpeakAndRestore(volume=${volume}, msg='${msg}', restoreVolume=${targetRestore})"
    }
    if (targetRestore != null) state.restoreAfterSpeak = targetRestore
    speak(msg, volume, null, false)
}

void replayText() {
    String lastMsg = device.currentValue("lastSpeakCmd")?.toString()
    if (settings?.logEnable) log.debug "${device.displayName}: replayText() -> '${lastMsg}'"
    if (lastMsg) speak(lastMsg)
}

void speechTest(String ttsMsg = null) {
    speak(ttsMsg ?: "Testing Home Assistant Alexa bridge on ${device.displayName}.")
}

void deviceNotification(String msg) {
    if (!msg) return
    if (settings?.sendDevNotifAsAnnouncement) {
        if (settings?.logEnable) log.debug "${device.displayName}: deviceNotification('${msg}') -> playAnnouncement()"
        playAnnouncement(msg)
    } else {
        if (settings?.logEnable) log.debug "${device.displayName}: deviceNotification('${msg}') -> speak()"
        speak(msg)
    }
}

void playText(String msg, volume = null) {
    if (settings?.logEnable) log.debug "${device.displayName}: playText('${msg}', volume=${volume})"
    speak(msg, volume, null, false)
}

void playTextAndResume(String text, volume = null) {
    if (settings?.logEnable) log.debug "${device.displayName}: playTextAndResume('${text}', volume=${volume})"
    if (volume != null) setVolumeSpeakAndRestore(volume, text, null)
    else speak(text)
}

void playTextAndRestore(String text, volume = null) {
    if (settings?.logEnable) log.debug "${device.displayName}: playTextAndRestore('${text}', volume=${volume})"
    if (volume != null) setVolumeSpeakAndRestore(volume, text, null)
    else speak(text)
}

// --- Announcements ---
void playAnnouncement(String msg, String title = null, volume = null, restoreVolume = null) {
    if (!msg) return
    if (volume != null) setVolume(volume)
    String formatted = title ? "${title}: ${msg}" : msg
    String targetEid = announceEntityId()
    sendEvent(name: "lastAnnouncement", value: formatted, isStateChange: true)
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: playAnnouncement('${formatted}', volume=${volume}, restoreVolume=${restoreVolume}) -> ${targetEid}"
        parent.childAnnounce(targetEid, msg, title, false)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for playAnnouncement()"
    }
    if (restoreVolume != null) {
        if (settings?.logEnable) log.debug "${device.displayName}: Scheduling restoreVolumeDelayed(vol=${restoreVolume}) in 2s"
        runIn(2, "restoreVolumeDelayed", [data: [vol: (restoreVolume as Integer)]])
    }
}

void playAnnouncementIgnore(String msg, String title = null, volume = null, restoreVolume = null) {
    playAnnouncement(msg, title, volume, restoreVolume)
}

void parallelPlayAnnouncement(String msg, String title = null) {
    playAnnouncement(msg, title, null, null)
}

void playAnnouncementAll(String msg, String title = null) {
    if (!msg) return
    String formatted = title ? "${title}: ${msg}" : msg
    sendEvent(name: "lastAnnouncement", value: formatted, isStateChange: true)
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: playAnnouncementAll('${formatted}') -> notify.everywhere_announce"
        parent.childAnnounce("notify.everywhere_announce", msg, title, true)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for playAnnouncementAll()"
    }
}

void sendTestAnnouncement() {
    playAnnouncement("Bridge announcement test on ${device.displayName}", "Hubitat")
}

void sendTestAnnouncementAll() {
    playAnnouncementAll("Bridge announcement test across all speakers", "Hubitat")
}

void speakLastCalled(String msg, volume = null) {
    if (!msg) return
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: speakLastCalled('${msg}', volume=${volume}) -> delegating to parent bridge"
        parent.speakLastCalled(msg, volume)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for speakLastCalled()"
    }
}

void announceLastCalled(String msg, String title = null) {
    if (!msg) return
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: announceLastCalled('${msg}', title='${title}') -> delegating to parent bridge"
        parent.announceLastCalled(msg, title)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for announceLastCalled()"
    }
}

// --- SSML & Whisper Helpers ---
void whisperSpeak(String msg, volume = null) {
    if (!msg) return
    String wrapped = "<amazon:effect name=\"whispered\">${msg}</amazon:effect>"
    if (settings?.logEnable) log.debug "${device.displayName}: whisperSpeak('${msg}', volume=${volume})"
    speak(wrapped, volume, null, false)
}

void speakWithEmotion(String msg, String emotion, String intensity = "medium", volume = null) {
    if (!msg || !emotion) return
    String cleanEmotion = emotion.toString().trim().toLowerCase()
    String cleanIntensity = (intensity ?: "medium").toString().trim().toLowerCase()
    String wrapped = "<amazon:emotion name=\"${cleanEmotion}\" intensity=\"${cleanIntensity}\">${msg}</amazon:emotion>"
    if (settings?.logEnable) log.debug "${device.displayName}: speakWithEmotion('${msg}', emotion=${cleanEmotion}, intensity=${cleanIntensity}, volume=${volume})"
    speak(wrapped, volume, null, false)
}

void speakSsml(String ssml, volume = null) {
    if (!ssml) return
    String inner = ssml.toString().trim().replaceAll(/(?is)^<speak>\s*/, "").replaceAll(/(?is)\s*<\/speak>$/, "")
    if (settings?.logEnable) log.debug "${device.displayName}: speakSsml(volume=${volume})"
    speak(inner, volume, null, false)
}

// --- Voice Commands ---
void voiceCmdAsText(String cmd) {
    if (!cmd) return
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: voiceCmdAsText('${cmd}') -> ${speakerEntityId()}"
        parent.childVoiceCmd(speakerEntityId(), cmd)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for voiceCmdAsText()"
    }
}

// --- Sounds & Echo Speaks Sequence Commands ---
void playSoundByName(String soundName) {
    if (!soundName) return
    String raw = soundName.toString().trim()
    String key = raw.toLowerCase()
    String ssmlUri = SSML_SOUND_MAP[key]
    if (ssmlUri) {
        String audioSsml = "<audio src=\"${ssmlUri}\"/>"
        if (settings?.logEnable) log.debug "${device.displayName}: playSoundByName('${raw}' -> SSML ${ssmlUri}) -> ${speakerEntityId()}"
        speak(audioSsml, null, null, false)
        return
    }
    String resolved = raw.startsWith("amzn_sfx_") ? raw : (SOUND_MAP[key] ?: raw)
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: playSoundByName('${raw}' -> '${resolved}') -> ${speakerEntityId()}"
        parent.childSendSound(speakerEntityId(), resolved)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for playSoundByName()"
    }
}

void executeSequenceCommand(String sequence) {
    if (!sequence) return
    if (settings?.logEnable) log.debug "${device.displayName}: executeSequenceCommand('${sequence}')"
    List<String> steps = sequence.toString().split(',,').collect { it?.trim() }.findAll { it }
    runSequenceSteps(steps)
}

void runDelayedSequenceSteps(Map data) {
    List<String> remaining = (data?.steps instanceof List) ? (data.steps as List<String>) : []
    if (remaining) runSequenceSteps(remaining)
}

private void runSequenceSteps(List<String> steps) {
    for (int i = 0; i < steps.size(); i++) {
        String step = steps[i]
        int sep = step.indexOf('::')
        String cmdType = (sep >= 0 ? step.substring(0, sep) : step).trim().toLowerCase()
        String cmdVal  = (sep >= 0 ? step.substring(sep + 2) : "").trim()
        switch (cmdType) {
            case "sound":
                if (!cmdVal) {
                    log.warn "${device.displayName}: executeSequenceCommand 'sound::' missing sound name"
                    break
                }
                String ssmlUri = SSML_SOUND_MAP[cmdVal.toLowerCase()]
                if (ssmlUri && (i + 1) < steps.size()) {
                    String nextStep = steps[i + 1]
                    int nSep = nextStep.indexOf('::')
                    String nextType = (nSep >= 0 ? nextStep.substring(0, nSep) : nextStep).trim().toLowerCase()
                    String nextVal  = (nSep >= 0 ? nextStep.substring(nSep + 2) : "").trim()
                    if (nextType in ["speak", "whisper"] && nextVal) {
                        String speechPart = (nextType == "whisper") ? "<amazon:effect name=\"whispered\">${nextVal}</amazon:effect>" : nextVal
                        speak("<audio src=\"${ssmlUri}\"/> ${speechPart}", null, null, false)
                        i++
                        break
                    }
                }
                playSoundByName(cmdVal)
                if ((i + 1) < steps.size()) {
                    List<String> rest = steps.subList(i + 1, steps.size()).collect { it }
                    if (settings?.logEnable) log.debug "${device.displayName}: Waiting 2s after sound before remaining sequence step(s)"
                    runIn(2, "runDelayedSequenceSteps", [data: [steps: rest]])
                    return
                }
                break
            case "speak":
                if (cmdVal) speak(cmdVal)
                break
            case "whisper":
                if (cmdVal) whisperSpeak(cmdVal)
                break
            case "announcement":
            case "announce":
                if (cmdVal) playAnnouncement(cmdVal)
                break
            case "volume":
                if (cmdVal.isNumber()) setVolume(cmdVal as BigDecimal)
                else log.warn "${device.displayName}: executeSequenceCommand invalid volume '${cmdVal}'"
                break
            case "textcommand":
            case "voicecmdastext":
                if (cmdVal) voiceCmdAsText(cmdVal)
                break
            case "dnd":
                if (cmdVal.toLowerCase() in ["on", "true", "1"]) doNotDisturbOn()
                else if (cmdVal.toLowerCase() in ["off", "false", "0"]) doNotDisturbOff()
                else log.warn "${device.displayName}: executeSequenceCommand invalid dnd value '${cmdVal}'"
                break
            case "weather":
                playWeather()
                break
            case "traffic":
                playTraffic()
                break
            case "flashbriefing":
            case "flashbrief":
                playFlashBrief()
                break
            case "funfact":
                playFunFact()
                break
            case "goodnews":
                playGoodNews()
                break
            case "joke":
                playJoke()
                break
            case "calendartoday":
            case "calendar":
                playCalendarToday()
                break
            case "calendartomorrow":
                playCalendarTomorrow()
                break
            case "calendarnext":
                playCalendarNext()
                break
            default:
                log.warn "${device.displayName}: Unsupported executeSequenceCommand step '${step}'"
                break
        }
    }
}

// --- Volume & DND ---
void setVolume(vol) {
    if (vol == null) return
    Integer level = Math.max(0, Math.min(100, (vol as BigDecimal).intValue()))
    sendEvent(name: "level", value: level)
    sendEvent(name: "volume", value: level)
    sendEvent(name: "mute", value: (level == 0) ? "muted" : "unmuted")
    if (parent) {
        parent.childSetVolume(speakerEntityId(), level)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for setVolume()"
    }
}

void setLevel(level, duration = null) {
    setVolume(level)
}

void volumeUp() {
    Integer cur = (device.currentValue("level") ?: 30).toInteger()
    setVolume(Math.min(100, cur + 5))
}

void volumeDown() {
    Integer cur = (device.currentValue("level") ?: 30).toInteger()
    setVolume(Math.max(0, cur - 5))
}

void mute() {
    Integer cur = (device.currentValue("level") ?: 30).toInteger()
    if (cur > 0) state.muteLevel = cur
    setVolume(0)
}

void unmute() {
    if (device.currentValue("mute") != "muted" && state.muteLevel == null) return
    Integer target = (state.muteLevel != null) ? (state.muteLevel as Integer) : 30
    state.remove("muteLevel")
    setVolume(target)
}

void storeCurrentVolume() {
    if (device.currentValue("level") != null) {
        state.svVolume = device.currentValue("level").toInteger()
    }
}

void restoreLastVolume() {
    if (state.svVolume != null) {
        setVolume(state.svVolume as Integer)
    }
}

void setAlarmVolume(vol) {
    if (vol == null) return
    sendEvent(name: "alarmVolume", value: Math.max(0, Math.min(100, (vol as BigDecimal).intValue())))
}

void doNotDisturbOn() {
    sendEvent(name: "doNotDisturb", value: "true")
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: setDnd(true) -> ${speakerEntityId()}"
        parent.childSetDnd(speakerEntityId(), true)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for doNotDisturbOn()"
    }
}

void doNotDisturbOff() {
    sendEvent(name: "doNotDisturb", value: "false")
    if (parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: setDnd(false) -> ${speakerEntityId()}"
        parent.childSetDnd(speakerEntityId(), false)
    } else {
        log.warn "${device.displayName}: No parent bridge device found for doNotDisturbOff()"
    }
}

void renameDevice(String name) {
    if (name) device.setLabel(name)
}

// --- Media Capability Stubs (for Rule Machine compatibility) ---
void play() { sendEvent(name: "status", value: "playing") }
void pause() { sendEvent(name: "status", value: "paused") }
void stop() { sendEvent(name: "status", value: "stopped") }
void togglePlayback() { (device.currentValue("status") == "playing") ? pause() : play() }
void previousTrack() {}
void nextTrack() {}
void setTrack(String uri, String metaData = null) {}
void resumeTrack(uri = null) {}
void restoreTrack(uri = null) {}
void playTrack(String uri, volume = null) { if (volume != null) setVolume(volume) }
void playTrackAndResume(String uri, volume = null) { playTrack(uri, volume) }
void playTrackAndRestore(String uri, volume = null) { playTrack(uri, volume) }

// --- Info Skills & Voice Routes ---
private void execMappedRoute(String cmdName, volume = null, restoreVolume = null) {
    Integer prevVol = (restoreVolume != null) ? (restoreVolume as Integer)
        : (volume != null && device.currentValue("level") != null ? device.currentValue("level").toInteger() : null)
    if (volume != null) setVolume(volume)

    String skill = INFO_SKILL_MAP[cmdName]
    if (skill && parent) {
        if (settings?.logEnable) log.debug "${device.displayName}: infoSkill('${skill}') -> ${speakerEntityId()}"
        parent.childInfoSkill(speakerEntityId(), skill)
    } else if (VOICE_CMD_MAP[cmdName]) {
        voiceCmdAsText(VOICE_CMD_MAP[cmdName])
    } else if (settings?.logEnable) {
        log.warn "${device.displayName}: no route mapped for ${cmdName}"
    }

    if (prevVol != null) runIn(3, "restoreVolumeDelayed", [data: [vol: prevVol]])
}

void playWeather(volume = null, restoreVolume = null) { execMappedRoute("playWeather", volume, restoreVolume) }
void playTraffic(volume = null, restoreVolume = null) { execMappedRoute("playTraffic", volume, restoreVolume) }
void playFlashBrief(volume = null, restoreVolume = null) { execMappedRoute("playFlashBrief", volume, restoreVolume) }
void playFunFact(volume = null, restoreVolume = null) { execMappedRoute("playFunFact", volume, restoreVolume) }
void playGoodNews(volume = null, restoreVolume = null) { execMappedRoute("playGoodNews", volume, restoreVolume) }
void playJoke(volume = null, restoreVolume = null) { execMappedRoute("playJoke", volume, restoreVolume) }
void playSingASong(volume = null, restoreVolume = null) { execMappedRoute("playSingASong", volume, restoreVolume) }
void playTellStory(volume = null, restoreVolume = null) { execMappedRoute("playTellStory", volume, restoreVolume) }
void playCalendarToday(volume = null, restoreVolume = null) { execMappedRoute("playCalendarToday", volume, restoreVolume) }
void playCalendarTomorrow(volume = null, restoreVolume = null) { execMappedRoute("playCalendarTomorrow", volume, restoreVolume) }
void playCalendarNext(volume = null, restoreVolume = null) { execMappedRoute("playCalendarNext", volume, restoreVolume) }

void sayGoodbye(volume = null, restoreVolume = null) { speak("Goodbye.", volume, null, false) }
void sayGoodNight(volume = null, restoreVolume = null) { speak("Good night.", volume, null, false) }
void sayBirthday(volume = null, restoreVolume = null) { speak("Happy birthday!", volume, null, false) }
void sayCompliment(volume = null, restoreVolume = null) { speak("You're doing great!", volume, null, false) }
void sayGoodMorning(volume = null, restoreVolume = null) { speak("Good morning!", volume, null, false) }
void sayWelcomeHome(volume = null, restoreVolume = null) { speak("Welcome home!", volume, null, false) }
