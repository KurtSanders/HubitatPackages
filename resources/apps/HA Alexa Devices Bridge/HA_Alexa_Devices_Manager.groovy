/**
 *  HA Alexa Devices Manager (App)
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

@Field static final String APP_VERSION = "1.5.2"
@Field static final String REQUIRED_SCRIPT_VERSION = "1.2.1"
@Field static final List<String> REQUIRED_SCRIPT_FIELDS = [
    "mode", "entity_id", "message", "title", "info_skill", "text_command", "volume", "dnd_enabled", "sound"
]
@Field static final List<String> REQUIRED_SCRIPT_MODES = [
    "speak", "announce", "info_skill", "text_command", "set_volume", "set_dnd", "send_sound"
]

definition(
    name: "HA Alexa Devices Manager",
    namespace: "kurtsanders",
    author: "SanderSoft",
    description: "Two-page Hubitat app to commit HA credentials (with 30-min default debug logging), export Alexa Devices speaker entries, sync clean child devices on Done, and clean up the JSON file on uninstall.",
    category: "My Apps",
    iconUrl: "",
    iconX2Url: "",
    singleInstance: true
)

preferences {
    page(name: "setupPage")
    page(name: "speakersPage")
}

def setupPage() {
    // Default debug logging ON for 30 minutes and commit initial field defaults on first entry
    if (state.debugInitDone != true) {
        state.debugInitDone = true
        app.updateSetting("logEnable", [value: "true", type: "bool"])
        if (settings?.haHost == null) app.updateSetting("haHost", [value: "10.0.0.87", type: "text"])
        if (settings?.haPort == null) app.updateSetting("haPort", [value: "8123", type: "number"])
        if (settings?.haScriptEntity == null) app.updateSetting("haScriptEntity", [value: "script.hubitat_alexa_bridge", type: "text"])
        if (settings?.jsonFileName == null) app.updateSetting("jsonFileName", [value: "ha_alexa_speakers.json", type: "text"])
        if (settings?.autoUpdateHaScript == null) app.updateSetting("autoUpdateHaScript", [value: "true", type: "bool"])
        runIn(1800, "logsOff")
    }

    // Live-verify the HA script version on app launch (throttled to 10s so submitOnChange edits don't spam HA)
    long nowMs = now()
    if (hasCommittedCredentials() && (nowMs - ((state.lastScriptCheckMs ?: 0) as long)) > 10000L) {
        verifyHaScriptLive()
    }

    boolean hasBridge = (getBridgeDevice() != null)
    boolean ready = hasCommittedCredentials()
    boolean secEnabled = (settings?.hubSecurityEnabled == true)
    boolean scriptOk = isHaScriptVersionOk()
    int existingCount = getExistingSpeakerEntityIds().size()

    dynamicPage(
        name: "setupPage",
        title: badgeTitle("HA Alexa Devices Manager v${APP_VERSION}", "Connection Setup", scriptOk ? "#1e40af" : "#dc2626"),
        nextPage: (scriptOk ? "speakersPage" : null),
        install: false,
        uninstall: true
    ) {
        section(sectionHeader("1. Home Assistant Connection", "#0f766e")) {
            input "haHost", "text", title: "Home Assistant Base URL (eg. 10.0.0.87)", defaultValue: "10.0.0.87", required: true, submitOnChange: true
            input "haPort", "number", title: "Home Assistant Port", defaultValue: 8123, required: true, submitOnChange: true
            input "haToken", "password", title: "Home Assistant Long-Lived Access Token", required: true, submitOnChange: true
            input "haScriptEntity", "text", title: "Home Assistant Bridge Script Entity ID", defaultValue: "script.hubitat_alexa_bridge", required: true, submitOnChange: true
            input "jsonFileName", "text", title: "JSON Filename (optional)", defaultValue: "ha_alexa_speakers.json", required: false, submitOnChange: true
            input "testConnBtn", "button", title: "Test HA Connection"
            if (state.lastConnStatus) {
                String connText = state.lastConnStatus.toString()
                def connVerMatch = (connText =~ /\[v([0-9]+\.[0-9]+(?:\.[0-9]+)?)\]/)
                boolean connStale = connVerMatch.find() && !connText.contains("[v${REQUIRED_SCRIPT_VERSION}]")
                if (connStale) {
                    String oldVer = "v${connVerMatch.group(1)}"
                    connText = "HA script is outdated (${oldVer} installed; <b>v${REQUIRED_SCRIPT_VERSION} required</b>). Click <b>Test HA Connection</b> or <b>Install / Update HA Script (v${REQUIRED_SCRIPT_VERSION})</b> below to update before continuing."
                }
                String connLower = connText.toLowerCase()
                boolean isScriptIssue = connStale || connLower.contains("not found") || connLower.contains("outdated")
                boolean isErr = isScriptIssue || connLower.contains("failed") || connLower.contains("error") || connLower.contains("missing home")
                boolean isWarn = !isErr && (connLower.contains("warning") || connLower.contains("401"))
                String badgeLabel = connLower.contains("not found") ? "Script Missing"
                    : ((connStale || connLower.contains("outdated")) ? "Script Outdated"
                    : (isErr ? "Connection Failed"
                    : (isWarn ? "Check Token" : "Connection OK")))
                paragraph statusBanner(
                    isErr ? "#fef2f2" : (isWarn ? "#fffbeb" : "#ecfdf5"),
                    isErr ? "#dc2626" : (isWarn ? "#d97706" : "#059669"),
                    badgeLabel,
                    "${connText}"
                )
            }
            if (state.lastAlexaCheckStatus) {
                String alexaLower = state.lastAlexaCheckStatus.toString().toLowerCase()
                boolean alexaWarn = alexaLower.contains("warning") || alexaLower.contains("not installed") || alexaLower.contains("0 echo")
                String alexaBadge = alexaLower.contains("not installed") ? "Alexa Missing"
                    : (alexaLower.contains("0 echo") ? "No Speakers"
                    : (alexaWarn ? "Alexa Check" : "Alexa OK"))
                paragraph statusBanner(
                    alexaWarn ? "#fffbeb" : "#ecfdf5",
                    alexaWarn ? "#d97706" : "#059669",
                    alexaBadge,
                    "${state.lastAlexaCheckStatus}"
                )
            }
            input "autoUpdateHaScript", "bool",
                title: "Auto-install / auto-update HA script when missing or outdated (overwrites custom edits)",
                defaultValue: true,
                submitOnChange: true
            paragraph "<div style='padding:8px 12px;border-radius:6px;background:#fffbeb;border-left:4px solid #d97706;color:#78350f;margin-top:6px;'>" +
                      "<b>Warning:</b> Clicking <b>Install / Update HA Script</b> below (or enabling auto-update above) will overwrite any custom changes you made to " +
                      "<code style='background:#fef3c7;padding:1px 5px;border-radius:4px;'>${effectiveScriptEntity()}</code> in Home Assistant.</div>"
            input "installScriptBtn", "button", title: "Install / Update HA Script (v${REQUIRED_SCRIPT_VERSION})"
            if (state.lastScriptInstallStatus) {
                String instText = state.lastScriptInstallStatus.toString()
                def instVerMatch = (instText =~ /\[v([0-9]+\.[0-9]+(?:\.[0-9]+)?)\]/)
                boolean instStale = instVerMatch.find() && !instText.contains("[v${REQUIRED_SCRIPT_VERSION}]")
                if (instStale) {
                    String oldVer = "v${instVerMatch.group(1)}"
                    instText = "Last installed HA script was ${oldVer}; <b>v${REQUIRED_SCRIPT_VERSION} is required</b>. Click <b>Install / Update HA Script (v${REQUIRED_SCRIPT_VERSION})</b> above."
                }
                String instLower = instText.toLowerCase()
                boolean instErr = instStale || instLower.contains("failed") || instLower.contains("missing")
                paragraph statusBanner(
                    instErr ? "#fef2f2" : "#ecfdf5",
                    instErr ? "#dc2626" : "#059669",
                    instStale ? "Script Outdated" : (instErr ? "Update Failed" : "Script Updated"),
                    "${instText}"
                )
            }
        }

        section(sectionHeader("2. Hubitat Security (Optional, for File Manager Delete)", "#475569")) {
            input "hubSecurityEnabled", "bool",
                title: "Toggle On if Hubitat Login Security is set on this Hub.",
                defaultValue: false,
                submitOnChange: true
            if (secEnabled) {
                input "hubUsername", "text", title: "Hubitat Admin Username", required: true
                input "hubPassword", "password", title: "Hubitat Admin Password", required: true
            }
        }

        section(sectionHeader("3. Status & Navigation", "#1e40af")) {
            if (!scriptOk) {
                paragraph statusBanner(
                    "#fef2f2",
                    "#dc2626",
                    "Next Blocked",
                    "Cannot continue until <b>${effectiveScriptEntity()} [v${REQUIRED_SCRIPT_VERSION}]</b> is verified in Home Assistant. Click <b>Test HA Connection</b> or <b>Install / Update HA Script (v${REQUIRED_SCRIPT_VERSION})</b> above."
                )
            } else if (hasBridge) {
                paragraph statusBanner(
                    "#ecfdf5",
                    "#059669",
                    "Bridge Active",
                    "Found <b>${existingCount}</b> child speaker(s). Edit credentials above if needed, then press <b>Next</b>."
                )
            } else if (ready) {
                paragraph statusBanner(
                    "#eff6ff",
                    "#2563eb",
                    "Ready for Export",
                    "Credentials and HA script <b>[v${REQUIRED_SCRIPT_VERSION}]</b> are verified. Press <b>Next</b> to export speaker entries and select child devices."
                )
            } else {
                paragraph statusBanner(
                    "#fffbeb",
                    "#d97706",
                    "Setup Required",
                    "Enter your Home Assistant URL, Port, and Token, then click <b>Test HA Connection</b>."
                )
            }
            if (state.lastStatus) {
                paragraph statusBanner("#f8fafc", "#475569", "Last Status", "${state.lastStatus}")
            }
        }

        section(sectionHeader("4. Logging", "#64748b")) {
            input "logEnable", "bool", title: "Enable debug logging (auto-disables in 30 min)", defaultValue: true
        }
    }
}

def speakersPage() {
    // Commit any changes made on setupPage into persistent settings before exporting
    syncBridgeSettings()

    boolean ready = hasCommittedCredentials()
    Map options = buildMergedSpeakerOptions()
    List<String> existingIds = getExistingSpeakerEntityIds()

    // Handle native submitOnChange Select All toggle
    if (options && settings?.selectAllSpeakers) {
        app.updateSetting("selectedSpeakers", [value: options.keySet().toList(), type: "enum"])
        app.updateSetting("selectAllSpeakers", [value: "false", type: "bool"])
    }

    List<String> defaultSelection = (state.availableSpeakers != null) ? getEffectiveSelectedIds(options, existingIds) : existingIds

    dynamicPage(name: "speakersPage", title: badgeTitle("HA Alexa Devices Manager v${APP_VERSION}", "Export & Select Speakers", "#0f766e"), install: true, uninstall: true) {
        section(sectionHeader("1. Export HA Alexa Speakers Entries to Hubitat", "#0f766e")) {
            if (!ready) {
                paragraph statusBanner(
                    "#fef2f2",
                    "#dc2626",
                    "Missing Credentials",
                    "Missing Home Assistant Base URL or Token. Press <b>Previous</b> to enter and commit them."
                )
            } else {
                paragraph "<div style='padding:8px 12px;border-radius:6px;background:#f1f5f9;border-left:4px solid #0284c7;'>" +
                          "<b>Target:</b> <span style='color:#0f172a;'>${effectiveHaBaseUrl()}</span> " +
                          "<span style='color:#64748b;'>→</span> " +
                          "<code style='background:#e2e8f0;padding:2px 6px;border-radius:4px;'>${effectiveJsonFileName()}</code></div>"
                input "exportBtn", "button", title: "Export HA Alexa Speakers Entries to Hubitat"
                if (state.lastExportStatus) {
                    boolean isWarn = state.lastExportStatus.toString().toLowerCase().contains("warning") ||
                                     state.lastExportStatus.toString().toLowerCase().contains("failed") ||
                                     state.lastExportStatus.toString().toLowerCase().contains("error")
                    paragraph statusBanner(
                        isWarn ? "#fffbeb" : "#ecfdf5",
                        isWarn ? "#d97706" : "#059669",
                        isWarn ? "Export Notice" : "Export OK",
                        "${state.lastExportStatus}"
                    )
                }
            }
        }

        section(sectionHeader("2. Select Speakers (Synced on Done)", "#1e40af")) {
            if (!options) {
                paragraph statusBanner(
                    "#f8fafc",
                    "#64748b",
                    "No Speakers Yet",
                    "Click <b>Export HA Alexa Speakers Entries to Hubitat</b> above (or press <b>Previous</b> if you already have devices)."
                )
            } else {
                input "selectAllSpeakers", "bool",
                    title: "<span style='color:#0f766e;font-weight:600;'>Select all speakers</span>",
                    defaultValue: false,
                    submitOnChange: true
                input "selectedSpeakers", "enum",
                    title: "Speakers to keep/create as child devices <span style='color:#64748b;'>(unchecked existing children are removed on Done)</span>",
                    options: options,
                    multiple: true,
                    required: false,
                    defaultValue: defaultSelection
                paragraph "<div style='padding:8px 12px;border-radius:6px;background:#eff6ff;border-left:4px solid #2563eb;color:#1e3a8a;'>" +
                          "Click <b>Done</b> below to create newly selected speakers and remove deselected existing speakers.</div>"
                if (state.lastApplyStatus) {
                    paragraph statusBanner("#ecfdf5", "#059669", "Last Sync", "${state.lastApplyStatus}")
                }
            }
        }
    }
}

private String badgeTitle(String mainTitle, String badgeText, String badgeColor) {
    return "${mainTitle} <span style='display:inline-block;margin-left:8px;padding:2px 8px;border-radius:999px;" +
           "background:${badgeColor};color:#ffffff;font-size:12px;font-weight:600;vertical-align:middle;'>${badgeText}</span>"
}

private String sectionHeader(String title, String accentColor) {
    return "<span style='color:${accentColor};font-weight:700;'>${title}</span>"
}

private String statusBanner(String bgHex, String borderHex, String label, String message) {
    return "<div style='padding:10px 12px;border-radius:6px;background:${bgHex};border-left:4px solid ${borderHex};color:#0f172a;'>" +
           "<span style='display:inline-block;padding:1px 7px;border-radius:4px;background:${borderHex};color:#fff;font-size:11px;font-weight:700;margin-right:8px;'>${label}</span>" +
           "<span>${message}</span></div>"
}

private String cleanSpeakerLabel(String raw) {
    if (!raw) return ""
    return raw.toString()
        .replaceAll(/\s*\([^)]*\)/, "")
        .replaceAll(/\s*\[(Existing|Available)\]\s*/, "")
        .replaceAll(/\s+(Speak|Announce)$/, "")
        .replaceAll(/^HA Alexa\s*-\s*/, "")
        .trim()
}

private String effectiveJsonFileName() {
    String raw = settings?.jsonFileName?.toString()?.trim()
    return raw ? raw.replaceAll('^/+', '') : "ha_alexa_speakers.json"
}

private String effectiveScriptEntity() {
    String raw = settings?.haScriptEntity?.toString()?.trim()
    if (!raw) return "script.hubitat_alexa_bridge"
    return raw.startsWith("script.") ? raw : "script.${raw}"
}

private String scriptServiceSlug() {
    String entity = effectiveScriptEntity()
    return entity.startsWith("script.") ? entity.substring(7) : entity
}

private String effectiveHaBaseUrl() {
    String rawHost = settings?.haHost?.toString()?.trim()
    if (rawHost) {
        String cleanHost = rawHost
            .replaceFirst(/^https?:\/\//, "")
            .replaceAll(/\/+$/, "")
        if (cleanHost.contains(":")) {
            cleanHost = cleanHost.split(":")[0]
        }
        Integer port = (settings?.haPort != null && settings.haPort.toString().trim())
            ? settings.haPort.toString().trim().toInteger()
            : 8123
        return "http://${cleanHost}:${port}"
    }
    String legacy = settings?.haBaseUrl?.toString()?.trim()
    return legacy ? legacy.replaceAll(/\/+$/, "") : ""
}

private boolean hasCommittedCredentials() {
    return (effectiveHaBaseUrl()?.length() ?: 0) > 0 &&
           (settings?.haToken?.toString()?.trim()?.length() ?: 0) > 0
}

private boolean isHaScriptVersionOk() {
    if (state.installedScriptVersion == REQUIRED_SCRIPT_VERSION) return true
    String expectedTag = "[v${REQUIRED_SCRIPT_VERSION}]"
    String conn = state.lastConnStatus?.toString() ?: ""
    String inst = state.lastScriptInstallStatus?.toString() ?: ""
    return (conn.contains("verified") && conn.contains(expectedTag)) ||
           (inst.contains("Installed/updated") && inst.contains(expectedTag))
}

private Map validateHaScriptConfig(def cfg) {
    String desc = cfg?.description?.toString() ?: ""
    String expectedTag = "[v${REQUIRED_SCRIPT_VERSION}]"
    def matcher = (desc =~ /\[v([0-9]+\.[0-9]+(?:\.[0-9]+)?)\]/)
    boolean hasVer = matcher.find()
    String foundVer = hasVer ? matcher.group(1) : "unversioned"
    boolean versionOk = desc.contains(expectedTag)

    Map fieldsMap = (cfg?.fields instanceof Map) ? (cfg.fields as Map) : [:]
    List<String> missingFields = REQUIRED_SCRIPT_FIELDS.findAll { !fieldsMap.containsKey(it) }

    String seqText = ""
    try {
        seqText = JsonOutput.toJson(cfg?.sequence ?: [])
    } catch (Exception e) {
        seqText = (cfg?.sequence ?: "").toString()
    }
    List<String> missingModes = REQUIRED_SCRIPT_MODES.findAll { mode ->
        !(seqText =~ /mode\s*==\s*['"]${mode}['"]/)
    }

    List<String> issues = []
    if (!versionOk) issues << "version ${foundVer == 'unversioned' ? 'unversioned' : 'v' + foundVer} installed; v${REQUIRED_SCRIPT_VERSION} required"
    if (missingFields) issues << "missing field(s): ${missingFields.join(', ')}"
    if (missingModes) issues << "missing mode(s): ${missingModes.join(', ')}"

    return [
        ok           : (issues.size() == 0),
        version      : foundVer,
        missingFields: missingFields,
        missingModes : missingModes,
        reason       : issues.join("; ")
    ]
}

private void verifyHaScriptLive() {
    state.lastScriptCheckMs = now()
    String base = effectiveHaBaseUrl()
    String token = settings?.haToken?.toString()?.trim()
    if (!base || !token) return

    String scriptEntity = effectiveScriptEntity()
    String slug = scriptServiceSlug()
    Map params = [
        uri        : "${base}/api/config/script/config/${slug}",
        headers    : [
            "Authorization": "Bearer ${token}",
            "Content-Type" : "application/json"
        ],
        contentType: "application/json",
        timeout    : 5
    ]

    try {
        httpGet(params) { resp ->
            int code = resp?.status ?: 0
            if (code in [200, 201]) {
                Map check = validateHaScriptConfig(resp?.data)
                if (check.ok) {
                    state.installedScriptVersion = REQUIRED_SCRIPT_VERSION
                    state.lastConnStatus = "Connected to Home Assistant at ${base} and verified ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] (all ${REQUIRED_SCRIPT_MODES.size()} modes & ${REQUIRED_SCRIPT_FIELDS.size()} fields) is loaded."
                } else {
                    state.installedScriptVersion = "invalid"
                    if (settings?.autoUpdateHaScript == true) {
                        log.info "${scriptEntity} failed verification (${check.reason}). Auto-updating on launch..."
                        installOrUpdateHaScript()
                    } else {
                        String msg = "HA script is outdated (${check.reason}). Click Install / Update HA Script below."
                        log.warn msg
                        state.lastConnStatus = msg
                        state.lastStatus = msg
                    }
                }
            }
        }
    } catch (groovyx.net.http.HttpResponseException e) {
        int code = e.statusCode ?: 0
        if (code == 404) {
            state.installedScriptVersion = null
            if (settings?.autoUpdateHaScript == true) {
                log.info "${scriptEntity} not found (HTTP 404). Auto-installing v${REQUIRED_SCRIPT_VERSION} on launch..."
                installOrUpdateHaScript()
            } else {
                String msg = "Connected to Home Assistant at ${base}, but ${scriptEntity} was not found (HTTP 404)."
                log.warn msg
                state.lastConnStatus = msg
                state.lastStatus = msg
            }
        } else if (code == 401) {
            state.lastConnStatus = "Warning: Home Assistant is reachable at ${base}, but token was rejected (HTTP 401)."
        } else {
            state.lastConnStatus = "Warning: Checking ${scriptEntity} returned HTTP ${code}."
        }
    } catch (Exception e) {
        state.lastConnStatus = "Failed connecting to ${base}: ${e.message}"
    }
}

private String getHubSecurityCookie() {
    if (!settings?.hubSecurityEnabled || !settings?.hubUsername || !settings?.hubPassword) {
        return null
    }
    String cookie = null
    try {
        httpPost([
            uri: "http://127.0.0.1:8080",
            path: "/login",
            query: [loginRedirect: "/"],
            body: [
                username: settings.hubUsername.toString().trim(),
                password: settings.hubPassword.toString(),
                submit: "Login"
            ],
            textParser: true,
            ignoreSSLIssues: true
        ]) { resp ->
            String text = resp?.data?.text?.toString() ?: ""
            if (!text.contains("The login information you supplied was incorrect.")) {
                cookie = resp?.headers?.'Set-Cookie'?.split(';')?.getAt(0)
            }
        }
    } catch (Exception e) {
        log.warn "Hubitat security login failed during uninstall cleanup: ${e.message}"
    }
    return cookie
}

void logsOff() {
    log.warn "Debug logging disabled automatically after 30 minutes."
    app.updateSetting("logEnable", [value: "false", type: "bool"])
}

void installed() {
    initialize()
}

void updated() {
    unsubscribe()
    if (settings?.logEnable) {
        runIn(1800, "logsOff")
    } else {
        unschedule("logsOff")
    }
    initialize()
}

void uninstalled() {
    unschedule()
    String fileName = effectiveJsonFileName()
    if (!fileName) return

    Map headers = [:]
    String cookie = getHubSecurityCookie()
    if (cookie) headers["Cookie"] = cookie

    Map params = [
        uri: "http://127.0.0.1:8080",
        path: "/hub/fileManager/delete",
        contentType: "text/plain",
        requestContentType: "application/json",
        headers: headers,
        body: JsonOutput.toJson([name: fileName, type: "file"]),
        timeout: 10,
        ignoreSSLIssues: true
    ]

    try {
        httpPost(params) { resp ->
            log.info "Deleted File Manager file '${fileName}' on uninstall (HTTP ${resp?.status} ${resp?.data})"
        }
    } catch (Exception e) {
        log.warn "Could not delete File Manager file '${fileName}' on uninstall: ${e.message}"
    }
}

void initialize() {
    if (!hasCommittedCredentials()) {
        log.warn "HA Alexa Devices Manager saved without HA Base URL/Port or Token."
        return
    }
    syncBridgeSettings()
    if (settings?.autoUpdateHaScript == true) {
        testHaConnection()
    }
    if (state.availableSpeakers != null || getBridgeDevice() != null) {
        applySelectedSpeakers()
    }
}

def getBridgeDevice() {
    String dni = "ha-alexa-devices-bridge-${app.id}"
    return getChildDevice(dni)
}

def getOrCreateBridgeDevice() {
    String dni = "ha-alexa-devices-bridge-${app.id}"
    def bridge = getChildDevice(dni)
    if (!bridge) {
        bridge = addChildDevice("kurtsanders", "HA Alexa Devices Bridge", dni, [
            name: "HA Alexa Bridge",
            label: "HA Alexa Bridge",
            isComponent: false
        ])
    }
    return bridge
}

private void syncBridgeSettings() {
    if (!hasCommittedCredentials()) return
    def bridge = getOrCreateBridgeDevice()
    if (bridge) {
        bridge.updateSetting("haBaseUrl", [value: effectiveHaBaseUrl(), type: "string"])
        bridge.updateSetting("haToken", [value: settings.haToken.toString().trim(), type: "password"])
        bridge.updateSetting("haScriptEntity", [value: effectiveScriptEntity(), type: "string"])
        bridge.updateSetting("jsonFileName", [value: effectiveJsonFileName(), type: "string"])
    }
}

private List<String> getExistingSpeakerEntityIds() {
    def bridge = getBridgeDevice()
    if (!bridge) return []
    String prefix = "${bridge.id}-ha-alexa-"
    List<String> ids = []
    bridge.getChildDevices()?.each { child ->
        String dni = child.deviceNetworkId ?: ""
        if (dni.startsWith(prefix)) {
            ids << dni.substring(prefix.length())
        }
    }
    return ids.sort()
}

private Map<String, String> buildMergedSpeakerOptions() {
    Map<String, String> merged = [:]
    def bridge = getBridgeDevice()
    String prefix = bridge ? "${bridge.id}-ha-alexa-" : ""

    // 1. Existing child devices first so they always appear on revisit
    bridge?.getChildDevices()?.each { child ->
        String dni = child.deviceNetworkId ?: ""
        if (dni.startsWith(prefix)) {
            String eid = dni.substring(prefix.length())
            String label = cleanSpeakerLabel(child.displayName ?: eid) ?: eid
            merged[eid] = "${label} [Existing]"
        }
    }

    // 2. Exported HA speakers (adds unimported speakers and refreshes labels)
    Map exported = state.availableSpeakers ?: [:]
    exported.each { eid, label ->
        boolean exists = merged.containsKey(eid)
        String cleanLabel = cleanSpeakerLabel(label?.toString()) ?: eid
        merged[eid] = exists ? "${cleanLabel} [Existing]" : "${cleanLabel} [Available]"
    }

    return merged.sort { a, b -> a.value <=> b.value }
}

private List<String> getEffectiveSelectedIds(Map options, List<String> existingIds) {
    if (settings?.selectedSpeakers instanceof List) {
        return (settings.selectedSpeakers as List<String>).findAll { options.containsKey(it) }
    }
    if (settings?.selectedSpeakers) {
        String single = settings.selectedSpeakers.toString()
        return options.containsKey(single) ? [single] : []
    }
    return existingIds
}

void appButtonHandler(String btn) {
    if (btn == "exportBtn") {
        exportSpeakersFromHA()
    } else if (btn == "testConnBtn") {
        testHaConnection()
    } else if (btn == "installScriptBtn") {
        installOrUpdateHaScript()
    }
}

void installOrUpdateHaScript() {
    String base = effectiveHaBaseUrl()
    String token = settings?.haToken?.toString()?.trim()
    if (!base || !token) {
        state.lastScriptInstallStatus = "Missing Home Assistant Base URL, Port, or Token."
        return
    }

    String scriptEntity = effectiveScriptEntity()
    String slug = scriptServiceSlug()
    Map scriptConfig = [
        alias      : "Hubitat Alexa Bridge",
        description: "Unified dispatcher for Hubitat HA Alexa Devices Bridge [v${REQUIRED_SCRIPT_VERSION}]",
        mode       : "queued",
        max        : 25,
        fields     : [
            mode        : [description: "speak | announce | info_skill | text_command | set_volume | set_dnd | send_sound", required: true],
            entity_id   : [description: "Target notify.*_speak (or notify.*_announce / notify.everywhere_announce) entity_id", required: true],
            message     : [description: "Text to speak or announce", required: false],
            title       : [description: "Optional announcement title", required: false],
            info_skill  : [description: "weather, date, time, traffic, national_news, flash_briefing, fun_fact, or tell_joke", required: false],
            text_command: [description: "Voice-style command text", required: false],
            volume      : [description: "Volume percentage (0-100)", required: false],
            dnd_enabled : [description: "Enable (true) or disable (false) physical Echo Do Not Disturb", required: false],
            sound       : [description: "Amazon built-in sound identifier (e.g. amzn_sfx_doorbell_chime_01)", required: false]
        ],
        sequence   : [
            [
                choose: [
                    [
                        conditions: "{{ mode == 'speak' }}",
                        sequence  : [
                            [
                                action: "notify.send_message",
                                target: [entity_id: "{{ entity_id }}"],
                                data  : [message: "{{ message }}"]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'announce' }}",
                        sequence  : [
                            [
                                action: "notify.send_message",
                                target: [entity_id: "{{ entity_id }}"],
                                data  : [
                                    message: "{{ message }}",
                                    title  : "{{ title | default('Hubitat', true) }}"
                                ]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'info_skill' }}",
                        sequence  : [
                            [
                                action: "alexa_devices.send_info_skill",
                                data  : [
                                    device_id : "{{ device_id(entity_id) }}",
                                    info_skill: "{{ info_skill }}"
                                ]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'text_command' }}",
                        sequence  : [
                            [
                                action: "alexa_devices.send_text_command",
                                data  : [
                                    device_id   : "{{ device_id(entity_id) }}",
                                    text_command: "{{ text_command }}"
                                ]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'set_volume' }}",
                        sequence  : [
                            [
                                variables: [
                                    dev_id  : "{{ device_id(entity_id) }}",
                                    is_group: "{{ entity_id == 'notify.everywhere_announce' }}",
                                    players : "{% if is_group %}{{ integration_entities('alexa_devices') | select('match', '^media_player\\.') | list }}{% else %}{{ device_entities(dev_id) | select('match', '^media_player\\.') | list }}{% endif %}"
                                ]
                            ],
                            [
                                condition     : "template",
                                value_template: "{{ (players | length) > 0 }}"
                            ],
                            [
                                action: "media_player.volume_set",
                                target: [entity_id: "{{ players if is_group else (players | first) }}"],
                                data  : [volume_level: "{{ (volume | float / 100) | round(2) }}"]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'set_dnd' }}",
                        sequence  : [
                            [
                                variables: [
                                    dev_id      : "{{ device_id(entity_id) }}",
                                    is_group    : "{{ entity_id == 'notify.everywhere_announce' }}",
                                    dnd_switches: "{% if is_group %}{{ integration_entities('alexa_devices') | select('match', '^switch\\..*_do_not_disturb\$') | list }}{% else %}{{ device_entities(dev_id) | select('match', '^switch\\..*_do_not_disturb\$') | list }}{% endif %}"
                                ]
                            ],
                            [
                                condition     : "template",
                                value_template: "{{ (dnd_switches | length) > 0 }}"
                            ],
                            [
                                action: "{{ 'switch.turn_on' if (dnd_enabled | bool(false)) else 'switch.turn_off' }}",
                                target: [entity_id: "{{ dnd_switches if is_group else (dnd_switches | first) }}"]
                            ]
                        ]
                    ],
                    [
                        conditions: "{{ mode == 'send_sound' }}",
                        sequence  : [
                            [
                                action: "alexa_devices.send_sound",
                                data  : [
                                    device_id: "{{ device_id(entity_id) }}",
                                    sound    : "{{ sound }}"
                                ]
                            ]
                        ]
                    ]
                ]
            ]
        ]
    ]

    Map params = [
        uri               : "${base}/api/config/script/config/${slug}",
        headers           : [
            "Authorization": "Bearer ${token}",
            "Content-Type" : "application/json"
        ],
        requestContentType: "application/json",
        contentType       : "application/json",
        body              : JsonOutput.toJson(scriptConfig),
        timeout           : 15
    ]
    if (settings?.logEnable) log.debug "Installing/updating HA script ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] at ${params.uri}"
    try {
        httpPost(params) { resp ->
            int code = resp?.status ?: 0
            if (code in [200, 201]) {
                String msg = "Installed/updated ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] in Home Assistant (HTTP ${code})."
                log.info msg
                state.installedScriptVersion = REQUIRED_SCRIPT_VERSION
                state.lastScriptInstallStatus = msg
                state.lastConnStatus = "Connected to Home Assistant at ${base} and verified ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] is loaded."
                state.lastStatus = msg
            } else {
                String msg = "Failed updating ${scriptEntity}: HTTP ${code}"
                log.warn msg
                state.lastScriptInstallStatus = msg
                state.lastStatus = msg
            }
        }
    } catch (Exception e) {
        String msg = "Failed updating ${scriptEntity}: ${e.message}"
        log.warn msg
        state.lastScriptInstallStatus = msg
        state.lastStatus = msg
    }
}

void handleScriptInstallResponse(resp, data) {
    int code = resp?.status ?: 0
    String base = data?.base ?: effectiveHaBaseUrl()
    String scriptEntity = data?.scriptEntity ?: effectiveScriptEntity()
    if (code in [200, 201]) {
        String msg = "Installed/updated ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] in Home Assistant (HTTP ${code})."
        log.info msg
        state.installedScriptVersion = REQUIRED_SCRIPT_VERSION
        state.lastScriptInstallStatus = msg
        state.lastConnStatus = "Connected to Home Assistant at ${base} and verified ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] is loaded."
        state.lastStatus = msg
    } else {
        String err = resp?.errorMessage ? " (${resp.errorMessage})" : ""
        String msg = "Failed updating ${scriptEntity}: HTTP ${code}${err}"
        log.warn msg
        state.lastScriptInstallStatus = msg
        state.lastStatus = msg
    }
}

void testHaConnection() {
    String base = effectiveHaBaseUrl()
    if (!base) {
        state.lastConnStatus = "Missing Home Assistant Base URL."
        return
    }
    String token = settings?.haToken?.toString()?.trim()
    Map headers = ["Content-Type": "application/json"]
    if (token) {
        headers["Authorization"] = "Bearer ${token}"
    }
    Map params = [
        uri        : "${base}/api/",
        headers    : headers,
        contentType: "application/json",
        timeout    : 10
    ]
    if (settings?.logEnable) log.debug "Testing Home Assistant connection at ${base}/api/"
    asynchttpGet("handleTestConnResponse", params, [base: base, hasToken: (token ? true : false)])
}

void handleTestConnResponse(resp, data) {
    int code = resp?.status ?: 0
    String base = data?.base ?: effectiveHaBaseUrl()
    boolean hasToken = (data?.hasToken == true)
    if (code in [200, 201]) {
        String scriptEntity = effectiveScriptEntity()
        String slug = scriptServiceSlug()
        String token = settings?.haToken?.toString()?.trim()
        Map params = [
            uri        : "${base}/api/config/script/config/${slug}",
            headers    : [
                "Authorization": "Bearer ${token}",
                "Content-Type" : "application/json"
            ],
            contentType: "application/json",
            timeout    : 10
        ]
        if (settings?.logEnable) log.debug "Checking HA script config ${scriptEntity} at ${params.uri}"
        asynchttpGet("handleScriptCheckResponse", params, [base: base, scriptEntity: scriptEntity, slug: slug])
        checkAlexaDevicesInHA(base, token)
    } else if (code == 401) {
        String msg = hasToken
            ? "Warning: Home Assistant is reachable at ${base}, but token was rejected (HTTP 401)."
            : "Warning: Home Assistant is reachable at ${base} (HTTP 401 - enter a Long-Lived Access Token)."
        log.warn msg
        state.lastConnStatus = msg
        state.lastStatus = msg
    } else {
        String err = resp?.errorMessage ? " (${resp.errorMessage})" : ""
        String msg = "Failed connecting to ${base}: HTTP ${code}${err}"
        log.warn msg
        state.lastConnStatus = msg
        state.lastStatus = msg
    }
}

void handleScriptCheckResponse(resp, data) {
    int code = resp?.status ?: 0
    String base = data?.base ?: effectiveHaBaseUrl()
    String scriptEntity = data?.scriptEntity ?: effectiveScriptEntity()
    if (code in [200, 201]) {
        def cfg = null
        try {
            cfg = resp?.data ? new JsonSlurper().parseText(resp.data.toString()) : null
        } catch (Exception e) {
            if (settings?.logEnable) log.debug "Could not parse script config JSON: ${e.message}"
        }
        Map check = validateHaScriptConfig(cfg)
        if (check.ok) {
            String msg = "Connected to Home Assistant at ${base} and verified ${scriptEntity} [v${REQUIRED_SCRIPT_VERSION}] (all ${REQUIRED_SCRIPT_MODES.size()} modes & ${REQUIRED_SCRIPT_FIELDS.size()} fields) is loaded."
            log.info msg
            state.installedScriptVersion = REQUIRED_SCRIPT_VERSION
            state.lastConnStatus = msg
            state.lastStatus = msg
        } else {
            state.installedScriptVersion = "invalid"
            if (settings?.autoUpdateHaScript == true) {
                String msg = "Warning: ${scriptEntity} failed verification (${check.reason}). Auto-updating..."
                log.info msg
                state.lastConnStatus = msg
                state.lastStatus = msg
                installOrUpdateHaScript()
            } else {
                String msg = "Warning: ${scriptEntity} is outdated (${check.reason}). Click Install / Update HA Script below."
                log.warn msg
                state.lastConnStatus = msg
                state.lastStatus = msg
            }
        }
    } else if (code == 404) {
        state.installedScriptVersion = null
        if (settings?.autoUpdateHaScript == true) {
            String msg = "Warning: ${scriptEntity} was not found (HTTP 404). Auto-installing v${REQUIRED_SCRIPT_VERSION}..."
            log.info msg
            state.lastConnStatus = msg
            state.lastStatus = msg
            installOrUpdateHaScript()
        } else {
            String msg = "Warning: Connected to Home Assistant at ${base}, but ${scriptEntity} was not found (HTTP 404)."
            log.warn msg
            state.lastConnStatus = msg
            state.lastStatus = msg
        }
    } else {
        String msg = "Warning: Connected to Home Assistant at ${base}, but checking ${scriptEntity} returned HTTP ${code}."
        log.warn msg
        state.lastConnStatus = msg
        state.lastStatus = msg
    }
}

void checkAlexaDevicesInHA(String base, String token) {
    String template = '''
{% set ents = integration_entities('alexa_devices') %}
{% set speakers = ents | select('match', '^notify\\..*_speak$') | list %}
{% set ns = namespace(groups=[]) %}
{% for eid in ents %}
  {% if eid.startswith('notify.') and eid.endswith('_announce') %}
    {% set base_name = eid | regex_replace('^notify\\.', '') | regex_replace('_announce$', '') %}
    {% if ('notify.' ~ base_name ~ '_speak') not in speakers %}
      {% set ns.groups = ns.groups + [eid] %}
    {% endif %}
  {% endif %}
{% endfor %}
{{ {'total': ents | length, 'speakers': speakers | length, 'groups': ns.groups | length} | tojson }}
'''.trim()

    Map params = [
        uri               : "${base}/api/template",
        headers           : [
            "Authorization": "Bearer ${token}",
            "Content-Type" : "application/json"
        ],
        body              : [template: template],
        requestContentType: "application/json",
        contentType       : "text/plain",
        timeout           : 10
    ]
    if (settings?.logEnable) log.debug "Checking Home Assistant 'alexa_devices' integration and speakers at ${params.uri}"
    asynchttpPost("handleAlexaCheckResponse", params)
}

void handleAlexaCheckResponse(resp, data) {
    int code = resp?.status ?: 0
    if (!(code in [200, 201])) {
        String msg = "Warning: Could not verify 'alexa_devices' integration in HA (HTTP ${code})."
        log.warn msg
        state.lastAlexaCheckStatus = msg
        return
    }
    try {
        def parsed = new JsonSlurper().parseText(resp?.data?.toString()?.trim() ?: "{}")
        int total = (parsed?.total ?: 0) as int
        int speakers = (parsed?.speakers ?: 0) as int
        int groups = (parsed?.groups ?: 0) as int
        if (total == 0) {
            String msg = "Warning: Home Assistant 'alexa_devices' integration is not installed or has no entities."
            log.warn msg
            state.lastAlexaCheckStatus = msg
        } else if (speakers == 0 && groups == 0) {
            String msg = "Warning: 'alexa_devices' is installed, but 0 Echo speak/announce entities were found."
            log.warn msg
            state.lastAlexaCheckStatus = msg
        } else {
            String groupNote = (groups > 0) ? " + ${groups} speaker group(s)" : ""
            String msg = "Found ${speakers} Echo speaker(s)${groupNote} via 'alexa_devices'."
            log.info msg
            state.lastAlexaCheckStatus = msg
        }
    } catch (Exception e) {
        String msg = "Warning: Could not parse 'alexa_devices' check response: ${e.message}"
        log.warn msg
        state.lastAlexaCheckStatus = msg
    }
}

void exportSpeakersFromHA() {
    if (!hasCommittedCredentials()) {
        state.lastExportStatus = "Missing HA Base URL or Token."
        return
    }
    syncBridgeSettings()

    String base = effectiveHaBaseUrl()
    String token = settings.haToken.toString().trim()
    String template = '''
{% set ents = integration_entities('alexa_devices') | sort %}
{% if (ents | length) == 0 %}
  {{ {'error': 'missing_integration', 'message': "Home Assistant 'alexa_devices' integration is not installed or has no entities."} | tojson }}
{% else %}
  {% set media_players = ents | select('match', '^media_player\\.') | list %}
  {% set dnd_switches = ents | select('match', '^switch\\..*_do_not_disturb$') | list %}
  {% set event_entities = ents | select('match', '^event\\.') | list %}
  {% set alarm_sensors = ents | select('match', '^sensor\\..*_next_alarm(_\\d+)?$') | list %}
  {% set timer_sensors = ents | select('match', '^sensor\\..*_next_timer(_\\d+)?$') | list %}
  {% set reminder_sensors = ents | select('match', '^sensor\\..*_next_reminder(_\\d+)?$') | list %}
  {% set speak_notifiers = ents | select('match', '^notify\\..*_speak$') | list %}
  {% set announce_notifiers = ents | select('match', '^notify\\..*_announce$') | list %}
  {% set ns = namespace(items=[]) %}
  {% for eid in ents %}
    {% set base_name = eid | regex_replace('^notify\\.', '') | regex_replace('_(speak|announce)$', '') %}
    {% set is_standalone_group = eid.endswith('_announce') and (('notify.' ~ base_name ~ '_speak') not in speak_notifiers) %}
    {% if eid.startswith('notify.') and (eid.endswith('_speak') or is_standalone_group) %}
      {% set mp_match = '' if is_standalone_group else (media_players | select('search', base_name) | first | default('')) %}
      {% set dnd_match = '' if is_standalone_group else (dnd_switches | select('search', base_name) | first | default('')) %}
      {% set evt_match = '' if is_standalone_group else (event_entities | select('search', base_name) | first | default('')) %}
      {% set alarm_match = '' if is_standalone_group else (alarm_sensors | select('search', base_name) | first | default('')) %}
      {% set timer_match = '' if is_standalone_group else (timer_sensors | select('search', base_name) | first | default('')) %}
      {% set reminder_match = '' if is_standalone_group else (reminder_sensors | select('search', base_name) | first | default('')) %}
      {% set ann_match = eid if eid.endswith('_announce') else (announce_notifiers | select('equalto', 'notify.' ~ base_name ~ '_announce') | first | default('')) %}
      {% set entry = {
        'name': state_attr(eid, 'friendly_name') or eid,
        'entity_id': eid
      } %}
      {% if ann_match %}
        {% set entry = entry | combine({'announce_entity_id': ann_match}) %}
      {% endif %}
      {% if mp_match %}
        {% set entry = entry | combine({'media_player_entity_id': mp_match}) %}
      {% endif %}
      {% if dnd_match %}
        {% set entry = entry | combine({'dnd_switch_entity_id': dnd_match}) %}
      {% endif %}
      {% if evt_match %}
        {% set entry = entry | combine({'event_entity_id': evt_match}) %}
      {% endif %}
      {% if alarm_match %}
        {% set entry = entry | combine({'next_alarm_entity_id': alarm_match}) %}
      {% endif %}
      {% if timer_match %}
        {% set entry = entry | combine({'next_timer_entity_id': timer_match}) %}
      {% endif %}
      {% if reminder_match %}
        {% set entry = entry | combine({'next_reminder_entity_id': reminder_match}) %}
      {% endif %}
      {% set ns.items = ns.items + [entry] %}
    {% endif %}
  {% endfor %}
  {{ ns.items | tojson(indent=2) }}
{% endif %}
'''.trim()

    Map params = [
        uri: "${base}/api/template",
        headers: [
            "Authorization": "Bearer ${token}",
            "Content-Type": "application/json"
        ],
        body: [template: template],
        requestContentType: "application/json",
        contentType: "text/plain",
        timeout: 15
    ]

    if (settings?.logEnable) log.debug "Exporting HA Alexa speaker entries from ${base}/api/template"
    asynchttpPost("handleTemplateExportResponse", params)
}

void handleTemplateExportResponse(resp, data) {
    int code = resp?.status ?: 0
    if (!(code in [200, 201])) {
        String msg = "HA /api/template failed: HTTP ${code}"
        log.warn msg
        state.lastExportStatus = msg
        state.lastStatus = msg
        return
    }

    String rawBody = resp?.data?.toString()?.trim()
    if (!rawBody) {
        String msg = "HA /api/template returned an empty response."
        log.warn msg
        state.lastExportStatus = msg
        return
    }

    String fileName = effectiveJsonFileName()
    try {
        def parsed = new JsonSlurper().parseText(rawBody)

        if (parsed instanceof Map && parsed?.error == "missing_integration") {
            String msg = parsed.message ?: "Home Assistant 'alexa_devices' integration not found."
            log.warn msg
            state.lastExportStatus = "Warning: ${msg}"
            return
        }

        if (!(parsed instanceof List)) {
            String msg = "Unexpected payload from HA /api/template."
            log.warn msg
            state.lastExportStatus = msg
            return
        }

        if (parsed.size() == 0) {
            String msg = "Found 'alexa_devices', but no notify.*_speak or speaker group notify.*_announce entities were exposed."
            log.warn msg
            state.lastExportStatus = msg
            return
        }

        uploadHubFile(fileName, rawBody.getBytes("UTF-8"))

        Map<String, String> speakerMap = [:]
        Map<String, Map> speakerMeta = [:]
        parsed.each { item ->
            String eid = item?.entity_id?.toString()?.trim()
            if (!eid) return
            String cleanName = cleanSpeakerLabel(item?.name?.toString()) ?: eid
            speakerMap[eid] = cleanName
            speakerMeta[eid] = [
                announce_entity_id      : item?.announce_entity_id?.toString()?.trim() ?: "",
                media_player_entity_id  : item?.media_player_entity_id?.toString()?.trim() ?: "",
                dnd_switch_entity_id    : item?.dnd_switch_entity_id?.toString()?.trim() ?: "",
                event_entity_id         : item?.event_entity_id?.toString()?.trim() ?: "",
                next_alarm_entity_id    : item?.next_alarm_entity_id?.toString()?.trim() ?: "",
                next_timer_entity_id    : item?.next_timer_entity_id?.toString()?.trim() ?: "",
                next_reminder_entity_id : item?.next_reminder_entity_id?.toString()?.trim() ?: ""
            ]
        }
        state.availableSpeakers = speakerMap
        state.speakerMeta = speakerMeta

        String msg = "Exported ${speakerMap.size()} speakers to ${fileName} (HTTP ${code}) at ${new Date().format('yyyy-MM-dd HH:mm:ss')}"
        log.info msg
        state.lastExportStatus = msg
        state.lastStatus = msg
    } catch (Exception e) {
        String msg = "Failed parsing/writing ${fileName}: ${e.message}"
        log.error msg
        state.lastExportStatus = msg
    }
}

void applySelectedSpeakers() {
    def bridge = getOrCreateBridgeDevice()
    syncBridgeSettings()

    List<String> selected = []
    if (settings?.selectedSpeakers instanceof List) {
        selected = (settings.selectedSpeakers as List<String>).collect { it.toString().trim() }
    } else if (settings?.selectedSpeakers) {
        selected = [settings.selectedSpeakers.toString().trim()]
    }

    Map options = buildMergedSpeakerOptions()
    Map metaMap = state.speakerMeta ?: [:]
    String prefix = "${bridge.id}-ha-alexa-"
    int created = 0
    int deleted = 0
    int renamed = 0

    // Remove deselected existing child devices; clean labels on kept ones
    bridge.getChildDevices()?.each { child ->
        String dni = child.deviceNetworkId ?: ""
        if (dni.startsWith(prefix)) {
            String eid = dni.substring(prefix.length())
            if (!selected.contains(eid)) {
                bridge.deleteChildDevice(dni)
                deleted++
            } else {
                String baseLabel = cleanSpeakerLabel(options[eid] ?: child.displayName ?: eid) ?: eid
                String targetLabel = "HA Alexa - ${baseLabel}"
                if (child.label != targetLabel || child.name != targetLabel) {
                    child.setLabel(targetLabel)
                    renamed++
                }
            }
        }
    }

    // Create newly selected child devices with clean names/labels and optional HA metadata
    selected.each { eid ->
        String dni = "${prefix}${eid}"
        def existing = bridge.getChildDevice(dni)
        if (!existing) {
            String baseLabel = cleanSpeakerLabel(options[eid] ?: eid) ?: eid
            bridge.createChildSpeaker("HA Alexa - ${baseLabel}", eid, metaMap[eid] ?: [:])
            created++
        } else if (metaMap[eid]) {
            Map m = metaMap[eid]
            if (m.announce_entity_id) existing.updateDataValue("announceEntityId", m.announce_entity_id)
            if (m.media_player_entity_id) existing.updateDataValue("mediaPlayerEntityId", m.media_player_entity_id)
            if (m.dnd_switch_entity_id) existing.updateDataValue("dndSwitchEntityId", m.dnd_switch_entity_id)
            if (m.event_entity_id) existing.updateDataValue("eventEntityId", m.event_entity_id)
            if (m.next_alarm_entity_id) existing.updateDataValue("nextAlarmEntityId", m.next_alarm_entity_id)
            if (m.next_timer_entity_id) existing.updateDataValue("nextTimerEntityId", m.next_timer_entity_id)
            if (m.next_reminder_entity_id) existing.updateDataValue("nextReminderEntityId", m.next_reminder_entity_id)
        }
    }

    String msg = "Synced on Done: ${created} created, ${deleted} removed, ${renamed} cleaned (${selected.size()} active)"
    log.info msg
    state.lastApplyStatus = msg
    state.lastStatus = msg

    try {
        bridge.refreshWebSocketSubscriptions()
    } catch (Exception e) {
        if (settings?.logEnable) log.debug "Could not refresh bridge WebSocket subscriptions: ${e.message}"
    }
}
