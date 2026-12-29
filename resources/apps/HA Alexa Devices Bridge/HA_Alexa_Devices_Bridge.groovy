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
import groovy.transform.Field

@Field static final String DRIVER_VERSION = "1.5.2"

metadata {
    definition(
        name: "HA Alexa Devices Bridge",
        namespace: "kurtsanders",
        author: "SanderSoft",
        description: "Parent bridge driver routing Hubitat Alexa child speaker commands to Home Assistant's unified script.hubitat_alexa_bridge with two-way WebSocket/REST state sync."
    ) {
        capability "Refresh"

        attribute "childCount", "number"
        attribute "lastCalledDevice", "string"
        attribute "lastCalledEntityId", "string"
        attribute "lastCalledTimestamp", "string"
        attribute "lastError", "string"
        attribute "lastStatus", "string"
        attribute "lastSync", "string"
        attribute "lastVoiceCommand", "string"
        attribute "lastVoicePerson", "string"
        attribute "lastVoiceReply", "string"
        attribute "version", "string"
        attribute "wsStatus", "string"

        command "syncFromHubFile", [[name: "JSON Filename", type: "STRING", description: "Defaults to ha_alexa_speakers.json"]]
        command "createChildSpeaker", [
            [name: "Speaker Label*", type: "STRING", description: "Display label (e.g. HA Alexa - Papa Theater)"],
            [name: "Notify Entity ID*", type: "STRING", description: "e.g. notify.home_theater_papa_theater_speak"]
        ]
        command "reconnectWebSocket"
        command "syncStatesNow"
        command "speakLastCalled", [[name: "Message to Speak*", type: "STRING"], [name: "Set Volume", type: "NUMBER"]]
        command "announceLastCalled", [[name: "Message to Announce*", type: "STRING"], [name: "Announcement Title", type: "STRING"]]
    }

    preferences {
        input "haBaseUrl", "string", title: "Home Assistant Base URL", defaultValue: "http://10.0.0.87:8123", required: true
        input "haToken", "password", title: "Home Assistant Long-Lived Access Token", required: true
        input "haScriptEntity", "string", title: "HA Bridge Script Entity ID", defaultValue: "script.hubitat_alexa_bridge", required: true
        input "jsonFileName", "string", title: "Default File Manager JSON Filename", defaultValue: "ha_alexa_speakers.json", required: false
        input "enableWebSocketSync", "bool", title: "Enable real-time WebSocket state sync (volume, mute, status, DND)", defaultValue: true
        input "pollInterval", "enum", title: "Fallback REST polling interval (optional)", options: [
            "0": "Disabled (WebSocket / manual Refresh only)",
            "5": "Every 5 minutes",
            "15": "Every 15 minutes",
            "30": "Every 30 minutes"
        ], defaultValue: "0", required: false
        input "logEnable", "bool", title: "Enable debug logging (auto-disables in 30 min)", defaultValue: true
    }
}

void installed() {
    initialize()
}

void updated() {
    initialize()
}

void uninstalled() {
    unschedule()
    disconnectWebSocket()
}

void initialize() {
    unschedule("reconnectWebSocket")
    unschedule("pollStates")

    if (settings?.logEnable) {
        runIn(1800, "logsOff")
    } else {
        unschedule("logsOff")
    }

    updateChildCount()
    sendEvent(name: "version", value: DRIVER_VERSION)

    Integer pollMin = (settings?.pollInterval ?: "0").toString().toInteger()
    if (pollMin == 5) runEvery5Minutes("pollStates")
    else if (pollMin == 15) runEvery15Minutes("pollStates")
    else if (pollMin == 30) runEvery30Minutes("pollStates")

    if (settings?.enableWebSocketSync != false) {
        state.reconnectAttempt = 0
        connectWebSocket()
    } else {
        disconnectWebSocket()
        sendEvent(name: "wsStatus", value: "disabled")
    }
}

void logsOff() {
    log.warn "${device.displayName}: Debug logging auto-disabled after 30 minutes"
    device.updateSetting("logEnable", [value: "false", type: "bool"])
}

void refresh() {
    updateChildCount()
    syncStatesNow()
    String ts = new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone)
    sendEvent(name: "lastSync", value: ts)
    if (settings?.logEnable) log.debug "${device.displayName}: Refreshed (${getChildDevices()?.size() ?: 0} child speakers)"
}

void childInitiatedRefresh() {
    refresh()
}

void refreshWebSocketSubscriptions() {
    if (settings?.enableWebSocketSync != false) {
        state.reconnectAttempt = 0
        connectWebSocket()
    }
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

private String buildWsUrl() {
    String base = settings?.haBaseUrl?.toString()?.trim()?.replaceAll('/+$', '')
    if (!base) return null
    String wsBase = base
        .replaceFirst(/^https:\/\//, "wss://")
        .replaceFirst(/^http:\/\//, "ws://")
    if (!wsBase.startsWith("ws://") && !wsBase.startsWith("wss://")) {
        wsBase = "ws://${wsBase}"
    }
    return "${wsBase}/api/websocket"
}

private Map<String, List> buildEntityToChildMap() {
    Map<String, List> mapping = [:]
    getChildDevices()?.each { child ->
        [mediaPlayerEntityId: "media_player", dndSwitchEntityId: "dnd", eventEntityId: "event",
         nextAlarmEntityId: "alarm", nextTimerEntityId: "timer", nextReminderEntityId: "reminder"].each { key, type ->
            String eid = child.getDataValue(key)?.toString()?.trim()
            if (eid) {
                if (!mapping[eid]) mapping[eid] = []
                mapping[eid] << [child: child, type: type]
            }
        }
    }
    return mapping
}

// --- WebSocket Two-Way State Sync ---
void connectWebSocket() {
    if (settings?.enableWebSocketSync == false) {
        sendEvent(name: "wsStatus", value: "disabled")
        return
    }
    String wsUrl = buildWsUrl()
    String token = settings?.haToken?.toString()?.trim()
    if (!wsUrl || !token) {
        sendEvent(name: "wsStatus", value: "disconnected")
        if (settings?.logEnable) log.debug "${device.displayName}: Skipping WebSocket connect (missing HA URL or token)"
        return
    }

    state.wsIntentionalClose = true
    try {
        interfaces.webSocket.close()
    } catch (ignored) {}
    state.wsIntentionalClose = false

    sendEvent(name: "wsStatus", value: "connecting")
    if (settings?.logEnable) log.debug "${device.displayName}: Connecting WebSocket to ${wsUrl}"
    try {
        interfaces.webSocket.connect(wsUrl, pingInterval: 30)
    } catch (Exception e) {
        log.warn "${device.displayName}: WebSocket connect failed: ${e.message}"
        sendEvent(name: "wsStatus", value: "disconnected")
        scheduleReconnect()
    }
}

void disconnectWebSocket() {
    unschedule("reconnectWebSocket")
    state.wsIntentionalClose = true
    try {
        interfaces.webSocket.close()
    } catch (ignored) {}
    state.wsIntentionalClose = false
}

void reconnectWebSocket() {
    connectWebSocket()
}

private void scheduleReconnect() {
    if (settings?.enableWebSocketSync == false) return
    int attempt = ((state.reconnectAttempt ?: 0) as int) + 1
    state.reconnectAttempt = attempt
    int delaySec = (attempt == 1) ? 5 : ((attempt == 2) ? 15 : ((attempt == 3) ? 30 : 60))
    if (settings?.logEnable) log.debug "${device.displayName}: Scheduling WebSocket reconnect #${attempt} in ${delaySec}s"
    runIn(delaySec, "reconnectWebSocket")
}

void webSocketStatus(String status) {
    if (settings?.logEnable) log.debug "${device.displayName}: webSocketStatus -> ${status}"
    if (status?.startsWith("status: open")) {
        unschedule("reconnectWebSocket")
        state.reconnectAttempt = 0
        sendEvent(name: "wsStatus", value: "connected")
    } else if (status?.startsWith("status: closing") || status?.startsWith("failure:")) {
        if (state.wsIntentionalClose) return
        if (device.currentValue("wsStatus") != "auth_failed" && settings?.enableWebSocketSync != false) {
            sendEvent(name: "wsStatus", value: "disconnected")
            scheduleReconnect()
        }
    }
}

void parse(String message) {
    if (!message) return
    try {
        def json = new JsonSlurper().parseText(message)
        String msgType = json?.type?.toString()

        if (msgType == "auth_required") {
            String token = settings?.haToken?.toString()?.trim()
            if (settings?.logEnable) log.debug "${device.displayName}: WS auth_required -> sending token"
            interfaces.webSocket.sendMessage(JsonOutput.toJson([
                type        : "auth",
                access_token: token
            ]))
        } else if (msgType == "auth_ok") {
            state.reconnectAttempt = 0
            sendEvent(name: "wsStatus", value: "connected")
            subscribeToChildEntities()
        } else if (msgType == "auth_invalid") {
            log.warn "${device.displayName}: HA WebSocket auth_invalid — check Long-Lived Access Token"
            sendEvent(name: "wsStatus", value: "auth_failed")
            setError("WebSocket auth failed: invalid HA Long-Lived Access Token")
            disconnectWebSocket()
        } else if (msgType == "event" && json?.event) {
            handleWsEvent(json.event as Map)
        } else if (msgType == "result" && json?.success == false) {
            log.warn "${device.displayName}: HA WebSocket command error: ${json?.error}"
        }
    } catch (Exception e) {
        if (settings?.logEnable) log.debug "${device.displayName}: WS parse error: ${e.message}"
    }
}

private void subscribeToChildEntities() {
    Map<String, List> entityMap = buildEntityToChildMap()
    List<String> entityIds = entityMap.keySet().toList().sort()
    if (!entityIds) {
        if (settings?.logEnable) log.debug "${device.displayName}: No media_player/DND entities found on children to subscribe to"
        return
    }
    int subId = ((state.wsSubId ?: 0) as int) + 1
    state.wsSubId = subId
    Map subMsg = [
        id        : subId,
        type      : "subscribe_entities",
        entity_ids: entityIds
    ]
    if (settings?.logEnable) log.debug "${device.displayName}: Subscribing to ${entityIds.size()} HA entities via WebSocket"
    interfaces.webSocket.sendMessage(JsonOutput.toJson(subMsg))
}

private void handleWsEvent(Map event) {
    Map<String, List> entityMap = buildEntityToChildMap()
    if (!entityMap) return

    // Initial snapshot ("a" = add)
    if (event.a instanceof Map) {
        (event.a as Map).each { eid, data ->
            if (entityMap.containsKey(eid) && data instanceof Map) {
                applyEntityState(entityMap[eid], eid.toString(), data.s?.toString(), (data.a instanceof Map ? (data.a as Map) : [:]))
            }
        }
        sendEvent(name: "lastSync", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
    }

    // Incremental delta updates ("c" = change)
    if (event.c instanceof Map) {
        boolean anyApplied = false
        (event.c as Map).each { eid, diff ->
            if (entityMap.containsKey(eid) && diff instanceof Map && diff["+"] instanceof Map) {
                Map added = diff["+"] as Map
                String stateVal = added.containsKey("s") ? added.s?.toString() : null
                Map attrsVal = (added.a instanceof Map) ? (added.a as Map) : [:]
                applyEntityState(entityMap[eid], eid.toString(), stateVal, attrsVal)
                anyApplied = true
            }
        }
        if (anyApplied) {
            sendEvent(name: "lastSync", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
        }
    }
}

// --- Fallback REST State Polling ---
void pollStates() {
    syncStatesNow()
}

void syncStatesNow() {
    String base = settings?.haBaseUrl?.toString()?.trim()?.replaceAll('/+$', '')
    String token = settings?.haToken?.toString()?.trim()
    if (!base || !token) return

    Map<String, List> entityMap = buildEntityToChildMap()
    if (!entityMap) return

    Map params = [
        uri        : "${base}/api/states",
        headers    : [
            "Authorization": "Bearer ${token}",
            "Content-Type" : "application/json"
        ],
        contentType: "application/json",
        timeout    : 10
    ]
    if (settings?.logEnable) log.debug "${device.displayName}: Fetching HA /api/states for ${entityMap.size()} mapped entities"
    asynchttpGet("handleStatesPollResponse", params)
}

void handleStatesPollResponse(resp, data) {
    int code = resp?.status ?: 0
    if (!(code in [200, 201])) {
        if (settings?.logEnable) log.debug "${device.displayName}: REST state sync failed (HTTP ${code})"
        return
    }
    try {
        def list = new JsonSlurper().parseText(resp?.data?.toString() ?: "[]")
        if (!(list instanceof List)) return
        Map<String, List> entityMap = buildEntityToChildMap()
        int matched = 0
        list.each { item ->
            String eid = item?.entity_id?.toString()
            if (eid && entityMap.containsKey(eid)) {
                applyEntityState(entityMap[eid], eid, item?.state?.toString(), (item?.attributes instanceof Map ? (item.attributes as Map) : [:]))
                matched++
            }
        }
        sendEvent(name: "lastSync", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
        if (settings?.logEnable) log.debug "${device.displayName}: REST state sync updated ${matched} entities"
    } catch (Exception e) {
        if (settings?.logEnable) log.debug "${device.displayName}: REST state sync parse error: ${e.message}"
    }
}

private void applyEntityState(List targets, String entityId, String stateStr, Map attrs) {
    Map updates = [:]
    targets.each { entry ->
        def child = entry.child
        String kind = entry.type
        if (!child) return

        if (kind == "media_player") {
            if (stateStr != null) {
                String st = stateStr.toLowerCase()
                if (st in ["unavailable", "unknown"]) {
                    updates.onlineStatus = "offline"
                } else {
                    updates.onlineStatus = "online"
                    if (st == "playing") updates.status = "playing"
                    else if (st == "paused") updates.status = "paused"
                    else updates.status = "stopped"
                }
            }
            if (attrs?.containsKey("volume_level") && attrs.volume_level != null) {
                try {
                    Integer vol = Math.max(0, Math.min(100, Math.round((attrs.volume_level as BigDecimal) * 100) as int))
                    updates.volume = vol
                    updates.level = vol
                } catch (ignored) {}
            }
            if (attrs?.containsKey("is_volume_muted") && attrs.is_volume_muted != null) {
                updates.mute = (attrs.is_volume_muted == true) ? "muted" : "unmuted"
            }
        } else if (kind == "dnd" && stateStr != null) {
            String st = stateStr.toLowerCase()
            if (st == "on") updates.doNotDisturb = "true"
            else if (st == "off") updates.doNotDisturb = "false"
        } else if (kind == "event" && stateStr != null) {
            handleLastCalledEvent(child, entityId, stateStr, attrs)
        } else if (kind in ["alarm", "timer", "reminder"] && stateStr != null) {
            String clean = (stateStr.toLowerCase() in ["unavailable", "unknown", "none"]) ? "none" : stateStr
            String attrName = (kind == "alarm") ? "nextAlarm" : ((kind == "timer") ? "nextTimer" : "nextReminder")
            updates[attrName] = clean
        }

        if (updates) {
            if (settings?.logEnable) log.debug "${device.displayName}: Sync ${entityId} -> ${child.displayName}: ${updates}"
            child.syncStateFromHA(updates)
        }
        updates = [:]
    }
}

private void handleLastCalledEvent(def child, String eventEntityId, String tsStr, Map attrs) {
    if (!tsStr || tsStr.toLowerCase() in ["unknown", "unavailable", "none"]) return
    if (!(tsStr ==~ /^\d{4}-\d{2}-\d{2}T.*/)) return

    String prevTs = state.lastCalledTs?.toString() ?: ""
    if (prevTs && tsStr < prevTs) return

    String speakEid = child.getDataValue("notifyEntityId")?.toString()?.trim()
    if (!speakEid) return

    boolean isNewer = (tsStr > prevTs)
    if (isNewer || device.currentValue("lastCalledEntityId") != speakEid) {
        state.lastCalledTs = tsStr
        sendEvent(name: "lastCalledDevice", value: child.displayName)
        sendEvent(name: "lastCalledEntityId", value: speakEid)
        sendEvent(name: "lastCalledTimestamp", value: tsStr)
        if (attrs?.voice_command != null) sendEvent(name: "lastVoiceCommand", value: attrs.voice_command.toString())
        if (attrs?.voice_reply != null) sendEvent(name: "lastVoiceReply", value: attrs.voice_reply.toString())
        if (attrs?.person_first_name != null) sendEvent(name: "lastVoicePerson", value: attrs.person_first_name.toString())
        if (settings?.logEnable) {
            log.debug "${device.displayName}: Last-Called updated via ${eventEntityId} -> ${child.displayName} (${speakEid}) @ ${tsStr}"
        }
    }
}

void speakLastCalled(String msg, volume = null) {
    if (!msg) return
    String targetEid = device.currentValue("lastCalledEntityId")?.toString()?.trim()
    if (!targetEid) {
        log.warn "${device.displayName}: speakLastCalled called, but no last-called speaker has been recorded yet"
        return
    }
    def child = getChildDevice(buildDni(targetEid))
    if (child) {
        if (settings?.logEnable) log.debug "${device.displayName}: speakLastCalled('${msg}', volume=${volume}) -> ${child.displayName} (${targetEid})"
        child.speak(msg, volume, null, false)
    } else {
        if (settings?.logEnable) log.debug "${device.displayName}: speakLastCalled('${msg}') -> ${targetEid}"
        if (volume != null) childSetVolume(targetEid, (volume as BigDecimal).intValue())
        childSpeak(targetEid, msg)
    }
}

void announceLastCalled(String msg, String title = null) {
    if (!msg) return
    String targetEid = device.currentValue("lastCalledEntityId")?.toString()?.trim()
    if (!targetEid) {
        log.warn "${device.displayName}: announceLastCalled called, but no last-called speaker has been recorded yet"
        return
    }
    def child = getChildDevice(buildDni(targetEid))
    if (child) {
        if (settings?.logEnable) log.debug "${device.displayName}: announceLastCalled('${msg}', title='${title}') -> ${child.displayName} (${targetEid})"
        child.playAnnouncement(msg, title)
    } else {
        String annEid = targetEid.endsWith("_speak") ? targetEid.replaceFirst(/_speak$/, "_announce") : targetEid
        if (settings?.logEnable) log.debug "${device.displayName}: announceLastCalled('${msg}') -> ${annEid}"
        childAnnounce(annEid, msg, title, false)
    }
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
        if (meta?.event_entity_id) {
            child.updateDataValue("eventEntityId", meta.event_entity_id.toString())
        }
        if (meta?.next_alarm_entity_id) {
            child.updateDataValue("nextAlarmEntityId", meta.next_alarm_entity_id.toString())
        }
        if (meta?.next_timer_entity_id) {
            child.updateDataValue("nextTimerEntityId", meta.next_timer_entity_id.toString())
        }
        if (meta?.next_reminder_entity_id) {
            child.updateDataValue("nextReminderEntityId", meta.next_reminder_entity_id.toString())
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
                    if (item?.event_entity_id) existing.updateDataValue("eventEntityId", item.event_entity_id.toString())
                    if (item?.next_alarm_entity_id) existing.updateDataValue("nextAlarmEntityId", item.next_alarm_entity_id.toString())
                    if (item?.next_timer_entity_id) existing.updateDataValue("nextTimerEntityId", item.next_timer_entity_id.toString())
                    if (item?.next_reminder_entity_id) existing.updateDataValue("nextReminderEntityId", item.next_reminder_entity_id.toString())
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
                        announce_entity_id      : item?.announce_entity_id,
                        media_player_entity_id  : item?.media_player_entity_id,
                        dnd_switch_entity_id    : item?.dnd_switch_entity_id,
                        event_entity_id         : item?.event_entity_id,
                        next_alarm_entity_id    : item?.next_alarm_entity_id,
                        next_timer_entity_id    : item?.next_timer_entity_id,
                        next_reminder_entity_id : item?.next_reminder_entity_id
                    ])
                    created++
                }
            }

            String summary = "File sync complete: ${created} created, ${skipped} skipped (from '${target}')"
            log.info "${device.displayName}: ${summary}"
            sendEvent(name: "lastStatus", value: summary)
            sendEvent(name: "lastSync", value: new Date().format("MMM d, yyyy - h:mm:ss a", location.timeZone))
            updateChildCount()
            refreshWebSocketSubscriptions()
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
