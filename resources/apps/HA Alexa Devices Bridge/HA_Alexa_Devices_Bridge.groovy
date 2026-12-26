/**
 *  HA Alexa Devices Bridge (Parent Driver)
 *
 *  Copyright 2026 Kurt Sanders (SanderSoft)
 *
 *  Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License. You may obtain a copy of the License at:
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */

import groovy.json.JsonOutput
import groovy.json.JsonSlurper

metadata {
    definition(
        name: "HA Alexa Devices Bridge",
        namespace: "kurtsanders",
        author: "SanderSoft",
        description: "Parent bridge driver routing Hubitat Alexa child speaker commands to Home Assistant's unified script.hubitat_alexa_bridge."
    ) {
        capability "Refresh"

        attribute "childCount", "number"
        attribute "lastError", "string"
        attribute "lastStatus", "string"
        attribute "lastSync", "string"

        command "syncFromHubFile", [[name: "JSON Filename", type: "STRING", description: "Defaults to ha_alexa_speakers.json"]]
        command "createChildSpeaker", [
            [name: "Speaker Label*", type: "STRING", description: "Display label (e.g. HA Alexa - Papa Theater)"],
            [name: "Notify Entity ID*", type: "STRING", description: "e.g. notify.home_theater_papa_theater_speak"]
        ]
    }

    preferences {
        input "haBaseUrl", "string", title: "Home Assistant Base URL", defaultValue: "http://10.0.0.87:8123", required: true
        input "haToken", "password", title: "Home Assistant Long-Lived Access Token", required: true
        input "haScriptEntity", "string", title: "HA Bridge Script Entity ID", defaultValue: "script.hubitat_alexa_bridge", required: true
        input "jsonFileName", "string", title: "Default File Manager JSON Filename", defaultValue: "ha_alexa_speakers.json", required: false
        input "logEnable", "bool", title: "Enable debug logging (auto-disables in 30 min)", defaultValue: true
    }
}

void installed() {
    initialize()
}

void updated() {
    initialize()
}

void initialize() {
    if (settings?.logEnable) {
        runIn(1800, "logsOff")
    } else {
        unschedule("logsOff")
    }
    updateChildCount()
}

void logsOff() {
    log.warn "${device.displayName}: Debug logging auto-disabled after 30 minutes"
    device.updateSetting("logEnable", [value: "false", type: "bool"])
}

void refresh() {
    updateChildCount()
    String ts = new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone)
    sendEvent(name: "lastSync", value: ts)
    if (settings?.logEnable) log.debug "${device.displayName}: Refreshed (${getChildDevices()?.size() ?: 0} child speakers)"
}

void childInitiatedRefresh() {
    refresh()
}

private void updateChildCount() {
    int count = getChildDevices()?.size() ?: 0
    sendEvent(name: "childCount", value: count)
}

private String effectiveJsonFileName(String overrideName = null) {
    String raw = (overrideName ?: settings?.jsonFileName ?: "ha_alexa_speakers.json").toString().trim()
    return raw.replaceAll('^/+', '')
}

private String scriptServiceSlug() {
    String raw = (settings?.haScriptEntity ?: "script.hubitat_alexa_bridge").toString().trim()
    return raw.startsWith("script.") ? raw.substring(7) : raw
}

private String buildDni(String entityId) {
    return "${device.id}-ha-alexa-${entityId.trim()}"
}

// --- Child Device Provisioning ---
void createChildSpeaker(String label, String entityId, Map meta = [:]) {
    if (!entityId) {
        log.warn "${device.displayName}: createChildSpeaker called without entityId"
        return
    }
    String cleanEid = entityId.toString().trim()
    String cleanLabel = (label ?: cleanEid).toString().trim()
    String dni = buildDni(cleanEid)

    def child = getChildDevice(dni)
    if (child) {
        if (settings?.logEnable) log.debug "${device.displayName}: Child already exists for ${cleanEid} (${child.displayName})"
    } else {
        child = addChildDevice("kurtsanders", "HA Alexa Devices Child", dni, [
            name: cleanLabel,
            label: cleanLabel,
            isComponent: false
        ])
        log.info "${device.displayName}: Created child speaker '${cleanLabel}' (${cleanEid})"
    }

    if (child) {
        child.updateDataValue("notifyEntityId", cleanEid)
        if (meta?.announce_entity_id) {
            child.updateDataValue("announceEntityId", meta.announce_entity_id.toString())
        }
        if (meta?.media_player_entity_id) {
            child.updateDataValue("mediaPlayerEntityId", meta.media_player_entity_id.toString())
        }
        if (meta?.dnd_switch_entity_id) {
            child.updateDataValue("dndSwitchEntityId", meta.dnd_switch_entity_id.toString())
        }
    }
    updateChildCount()
}

void syncFromHubFile(String fileName = null) {
    String target = effectiveJsonFileName(fileName)
    String path = "/local/${target}"
    if (settings?.logEnable) log.debug "${device.displayName}: Reading speaker JSON from local file '${target}'"

    try {
        httpGet([uri: "http://127.0.0.1:8080", path: path, contentType: "text/plain", timeout: 10]) { resp ->
            String raw = resp?.data?.text?.toString()?.trim()
            if (!raw) {
                setError("File Sync Error: '${target}' is empty")
                return
            }
            def parsed = new JsonSlurper().parseText(raw)
            if (!(parsed instanceof List)) {
                setError("File Sync Error: '${target}' is not a JSON array")
                return
            }

            int created = 0
            int skipped = 0
            parsed.each { item ->
                String eid = item?.entity_id?.toString()?.trim()
                if (!eid) return
                String dni = buildDni(eid)
                def existing = getChildDevice(dni)
                if (existing) {
                    if (item?.announce_entity_id) existing.updateDataValue("announceEntityId", item.announce_entity_id.toString())
                    if (item?.media_player_entity_id) existing.updateDataValue("mediaPlayerEntityId", item.media_player_entity_id.toString())
                    if (item?.dnd_switch_entity_id) existing.updateDataValue("dndSwitchEntityId", item.dnd_switch_entity_id.toString())
                    skipped++
                } else {
                    String rawName = (item?.name ?: eid).toString()
                    String cleanLabel = rawName
                        .replaceAll(/\s*\([^)]*\)/, "")
                        .replaceAll(/\s*\[(Existing|Available)\]\s*/, "")
                        .replaceAll(/\s+(Speak|Announce)$/, "")
                        .replaceAll(/^HA Alexa\s*-\s*/, "")
                        .trim()
                    createChildSpeaker("HA Alexa - ${cleanLabel ?: eid}", eid, [
                        announce_entity_id    : item?.announce_entity_id,
                        media_player_entity_id: item?.media_player_entity_id,
                        dnd_switch_entity_id  : item?.dnd_switch_entity_id
                    ])
                    created++
                }
            }

            String summary = "File sync complete: ${created} created, ${skipped} skipped (from '${target}')"
            log.info "${device.displayName}: ${summary}"
            sendEvent(name: "lastStatus", value: summary)
            sendEvent(name: "lastSync", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
            updateChildCount()
        }
    } catch (Exception e) {
        setError("File Sync Error (${target}): ${e.message}")
    }
}

// --- Child Action Callbacks -> HA script.hubitat_alexa_bridge ---
void childSpeak(String entityId, String msg, String voice = null) {
    if (!entityId || !msg) return
    callHaBridgeScript([
        mode     : "speak",
        entity_id: entityId,
        message  : msg
    ], "speak")
}

void childAnnounce(String entityId, String msg, String title = null, Boolean isAll = false) {
    if (!entityId || !msg) return
    callHaBridgeScript([
        mode     : "announce",
        entity_id: entityId,
        message  : msg,
        title    : (title ?: "Hubitat")
    ], isAll ? "announce_all" : "announce")
}

void childInfoSkill(String entityId, String infoSkill) {
    if (!entityId || !infoSkill) return
    callHaBridgeScript([
        mode      : "info_skill",
        entity_id : entityId,
        info_skill: infoSkill
    ], "info_skill:${infoSkill}")
}

void childVoiceCmd(String entityId, String textCommand) {
    if (!entityId || !textCommand) return
    callHaBridgeScript([
        mode        : "text_command",
        entity_id   : entityId,
        text_command: textCommand
    ], "text_command")
}

void childSetVolume(String entityId, Integer level) {
    if (!entityId || level == null) return
    Integer clamped = Math.max(0, Math.min(100, level))
    callHaBridgeScript([
        mode     : "set_volume",
        entity_id: entityId,
        volume   : clamped
    ], "set_volume:${clamped}")

    // Keep sibling Hubitat child volume attributes in sync when adjusting the Everywhere group
    if (entityId == "notify.everywhere_announce") {
        String muteVal = (clamped == 0) ? "muted" : "unmuted"
        getChildDevices()?.each { child ->
            if (child.currentValue("level") != clamped) child.sendEvent(name: "level", value: clamped)
            if (child.currentValue("volume") != clamped) child.sendEvent(name: "volume", value: clamped)
            if (child.currentValue("mute") != muteVal) child.sendEvent(name: "mute", value: muteVal)
        }
    }
}

void childSetDnd(String entityId, Boolean enabled) {
    if (!entityId || enabled == null) return
    callHaBridgeScript([
        mode       : "set_dnd",
        entity_id  : entityId,
        dnd_enabled: enabled
    ], "set_dnd:${enabled}")

    // Keep sibling Hubitat child DND attributes in sync when toggling the Everywhere group
    if (entityId == "notify.everywhere_announce") {
        String val = enabled.toString()
        getChildDevices()?.each { child ->
            if (child.currentValue("doNotDisturb") != val) {
                child.sendEvent(name: "doNotDisturb", value: val)
            }
        }
    }
}

void childSendSound(String entityId, String sound) {
    if (!entityId || !sound) return
    callHaBridgeScript([
        mode     : "send_sound",
        entity_id: entityId,
        sound    : sound
    ], "send_sound:${sound}")
}

private void callHaBridgeScript(Map payload, String actionLabel) {
    String base = settings?.haBaseUrl?.toString()?.trim()?.replaceAll('/+$', '')
    String token = settings?.haToken?.toString()?.trim()
    if (!base || !token) {
        setError("Missing HA Base URL or Long-Lived Access Token")
        return
    }

    String slug = scriptServiceSlug()
    String uri = "${base}/api/services/script/${slug}"
    String bodyJson = JsonOutput.toJson(payload)

    Map params = [
        uri               : uri,
        headers           : [
            "Authorization": "Bearer ${token}",
            "Content-Type" : "application/json"
        ],
        requestContentType: "application/json",
        contentType       : "application/json",
        body              : bodyJson,
        timeout           : 15
    ]

    if (settings?.logEnable) {
        log.debug "${device.displayName}: POST ${uri} [${actionLabel}] -> ${bodyJson}"
    }
    asynchttpPost("handleHaScriptResponse", params, [action: actionLabel, entity_id: payload.entity_id, slug: slug])
}

void handleHaScriptResponse(resp, data) {
    int code = resp?.status ?: 0
    String actionLabel = data?.action ?: "command"
    String target = data?.entity_id ?: "unknown"
    String slug = data?.slug ?: scriptServiceSlug()

    if (code in [200, 201]) {
        String okMsg = "OK (${code}) ${actionLabel} -> ${target}"
        if (settings?.logEnable) log.debug "${device.displayName}: ${okMsg}"
        sendEvent(name: "lastStatus", value: okMsg)
        sendEvent(name: "lastError", value: "")
        return
    }

    String hint = ""
    if (code == 401) hint = " (check HA Long-Lived Access Token)"
    else if (code == 404) hint = " (script.${slug} not found in HA)"
    else if (code == 400) hint = " (check script fields/payload)"

    setError("HTTP ${code} on ${actionLabel} -> ${target}${hint}")
}

private void setError(String msg) {
    log.warn "${device.displayName}: ${msg}"
    sendEvent(name: "lastError", value: msg)
    sendEvent(name: "lastStatus", value: msg)
}
