/**
 * Mailbox Watcher & Notifier
 *
 * Watches a mailbox contact sensor and manages a child device that toggles
 * between "You have mail" and "No mail" using a configurable expected mail
 * delivery time window and debounce cooldown.
 *
 * Author: Kurt Sanders (SanderSoft)
 */

#include kurtsanders.SanderSoft-Library

import groovy.transform.Field

@Field static final String APP_NAME        = 'Mailbox Watcher & Notifier'
@Field static final String NAMESPACE       = 'kurtsanders'
@Field static final String AUTHOR_NAME     = 'Kurt Sanders'
@Field static final String VERSION         = '1.1.0'
@Field static final String CHILD_DRIVER    = 'Mailbox Watcher Child'
@Field static final String STATUS_HAS_MAIL = 'You have mail'
@Field static final String STATUS_NO_MAIL  = 'No mail'

definition(
    name          : APP_NAME,
    namespace     : NAMESPACE,
    author        : AUTHOR_NAME,
    description   : 'Watches a mailbox contact sensor within an expected delivery time window, updates a child device between "You have mail" and "No mail", and handles push/TTS notifications, reminders, and arrival announcements.',
    importUrl     : 'https://raw.githubusercontent.com/KurtSanders/HubitatPackages/master/resources/apps/Malbox-Watcher-Notifier/MailboxWatcherNotifier.groovy',
    category      : 'Convenience',
    iconUrl       : '',
    iconX2Url     : '',
    singleInstance: false,
    menu          : 'Integrations'
)

preferences {
    page(name: 'pageMain')
    page(name: 'pageConfigure')
    page(name: 'pageNotifications')
}

/* =========================================================================================
   UI PAGES
   ========================================================================================= */

def pageMain() {
    dynamicPage(
        name     : 'pageMain',
        title    : getFormat('title', "${APP_NAME} (v${VERSION})"),
        install  : true,
        uninstall: true
    ) {
        def child = getMailboxChildDevice()
        String currentStatus = child?.currentValue('mailStatus') ?: STATUS_NO_MAIL
        String statusColor   = (currentStatus == STATUS_HAS_MAIL) ? '#d9534f' : '#2e7d32'
        String lastDelivered = child?.currentValue('lastDelivered') ?: 'Never'
        String lastCollected = child?.currentValue('lastCollected') ?: 'Never'

        section(sectionHeader('Current Mailbox Status')) {
            if (!settings.mailboxContact) {
                paragraph getFormat('text-red', 'Please open <b>Application Configuration</b> below to select your mailbox contact sensor and delivery window.')
            } else {
                String windowText = (settings.deliveryStartTime && settings.deliveryEndTime)
                    ? "${formatTimeSetting(settings.deliveryStartTime)} – ${formatTimeSetting(settings.deliveryEndTime)}"
                    : 'Not configured'
                String notifySummary = buildNotificationSummary()
                String html = """
                    <div style='padding:10px;border:1px solid #ccc;border-radius:6px;background:#f9f9f9;'>
                        <div style='font-size:1.3em;font-weight:bold;color:${statusColor};'>${currentStatus}</div>
                        <div style='margin-top:6px;font-size:0.95em;'>
                            <b>Contact Sensor:</b> ${settings.mailboxContact.displayName} (${settings.mailboxContact.currentValue('contact') ?: 'unknown'})<br>
                            <b>Expected Delivery Window:</b> ${windowText}<br>
                            <b>Last Mail Delivered:</b> ${lastDelivered}<br>
                            <b>Last Mail Collected:</b> ${lastCollected}<br>
                            <b>Notifications:</b> ${notifySummary}
                        </div>
                    </div>
                """
                paragraph html
                input name: 'btnToggleMail', type: 'button', title: (currentStatus == STATUS_HAS_MAIL) ? 'Reset to "No mail"' : 'Set to "You have mail"'
            }
        }

        section(sectionHeader('Setup & Configuration')) {
            href 'pageConfigure', title: 'Application Configuration', description: 'Select mailbox contact sensor, delivery time window, and child device name'
            href 'pageNotifications', title: 'Notification & Reminder Settings', description: 'Configure push/TTS alerts, uncollected mail reminders, arrival announcements, and quiet hours'
            input name: 'logLevel', type: 'enum', title: fmtTitle('Logging Level'), submitOnChange: true,
                description: fmtDesc('Logs selected level and above'), defaultValue: 3, options: LOG_LEVELS
            input name: 'logLevelTime', type: 'enum', title: fmtTitle('Logging Level Duration'), submitOnChange: true,
                description: fmtDesc('Automatically disable Debug/Trace logging after duration'), defaultValue: 30, options: LOG_TIMES
        }

        displayPaypal()
    }
}

def pageConfigure() {
    dynamicPage(
        name     : 'pageConfigure',
        title    : getFormat('title', "${APP_NAME} Configuration"),
        nextPage : 'pageMain',
        install  : false,
        uninstall: true
    ) {
        section(sectionHeader('Mailbox Sensor & Child Device')) {
            input name: 'mailboxContact', type: 'capability.contactSensor', title: fmtTitle('Mailbox Contact Sensor'),
                description: fmtDesc('Select the contact sensor attached to your mailbox door.'), multiple: false, required: true
            input name: 'triggerOnEvent', type: 'enum', title: fmtTitle('Trigger Event'),
                description: fmtDesc('Which contact state indicates the mailbox was opened?'),
                options: ['open': 'Contact Opens (Default)', 'closed': 'Contact Closes'], defaultValue: 'open', required: true
            input name: 'childDeviceLabel', type: 'text', title: fmtTitle('Child Device Name'),
                description: fmtDesc('Display name for the virtual mailbox status child device.'), defaultValue: 'Mailbox Status', required: true
        }

        section(sectionHeader('Expected Mail Delivery Time Window')) {
            paragraph fmtDesc('When the mailbox is in "No mail" state, opening it during this time window marks it as "You have mail". Opening it when you already have mail resets it to "No mail" (even the next morning outside the window).')
            input name: 'deliveryStartTime', type: 'time', title: fmtTitle('Delivery Window Start Time'), required: true
            input name: 'deliveryEndTime', type: 'time', title: fmtTitle('Delivery Window End Time'), required: true
            input name: 'deliveryDays', type: 'enum', title: fmtTitle('Expected Delivery Days (Optional)'),
                description: fmtDesc('Leave blank to allow all days of the week.'),
                options: ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'],
                multiple: true, required: false
            input name: 'cooldownSeconds', type: 'number', title: fmtTitle('Debounce Cooldown (Seconds)'),
                description: fmtDesc('Minimum seconds after mail delivery before opening the mailbox again resets it to "No mail" (prevents double-open from the mailman).'),
                defaultValue: 30, range: '0..3600', required: true
        }

        section(sectionHeader('App Label')) {
            label title: 'Assign an app name (optional)', required: false
        }
    }
}

def pageNotifications() {
    dynamicPage(
        name     : 'pageNotifications',
        title    : getFormat('title', "${APP_NAME} Notifications"),
        nextPage : 'pageMain',
        install  : false,
        uninstall: false
    ) {
        section(sectionHeader('Notification Devices')) {
            input name: 'pushDevices', type: 'capability.notification', title: fmtTitle('Push Notification Devices'),
                description: fmtDesc('Mobile app, Pushover, or other notification devices.'), multiple: true, required: false
            input name: 'ttsDevices', type: 'capability.speechSynthesis', title: fmtTitle('Speech / TTS Devices'),
                description: fmtDesc('Echo Speaks, Google Home, Sonos, or other speech synthesis devices.'), multiple: true, required: false
            input name: 'audioDevices', type: 'capability.audioNotification', title: fmtTitle('Audio Notification Devices (Optional)'),
                description: fmtDesc('Devices supporting playText() audio notifications.'), multiple: true, required: false
            input name: 'ttsVolume', type: 'number', title: fmtTitle('TTS / Audio Volume Override (Optional)'),
                description: fmtDesc('Set volume (1-100) before speaking, if supported by the device.'), range: '1..100', required: false
            input name: 'includeHubName', type: 'bool', title: fmtTitle("Include Hub Name in Push Messages (${location.name})?"), defaultValue: false
        }

        section(sectionHeader('Delivery & Collection Alerts')) {
            paragraph fmtDesc('Supported message placeholders: <b>%time%</b>, <b>%date%</b>, <b>%device%</b>, <b>%deliveredTime%</b>')
            input name: 'notifyDelivered', type: 'bool', title: fmtTitle('Notify when mail is delivered?'), defaultValue: true, submitOnChange: true
            if (settings.notifyDelivered != false) {
                input name: 'deliveredMessage', type: 'text', title: fmtTitle('Mail Delivered Message'),
                    defaultValue: 'You have mail!', required: false
            }
            input name: 'notifyCollected', type: 'bool', title: fmtTitle('Notify when mail is collected?'), defaultValue: false, submitOnChange: true
            if (settings.notifyCollected == true) {
                input name: 'collectedMessage', type: 'text', title: fmtTitle('Mail Collected Message'),
                    defaultValue: 'Mailbox has been emptied.', required: false
            }
        }

        section(sectionHeader('Uncollected Mail Reminders')) {
            input name: 'enableReminders', type: 'bool', title: fmtTitle('Send repeat reminders while mail is uncollected?'),
                defaultValue: false, submitOnChange: true
            if (settings.enableReminders == true) {
                input name: 'reminderIntervalMinutes', type: 'enum', title: fmtTitle('Repeat Reminder Interval'),
                    options: [
                        '30' : 'Every 30 minutes',
                        '60' : 'Every 1 hour',
                        '120': 'Every 2 hours',
                        '180': 'Every 3 hours',
                        '240': 'Every 4 hours',
                        '360': 'Every 6 hours'
                    ], defaultValue: '120', required: true
                input name: 'maxReminders', type: 'number', title: fmtTitle('Maximum Repeat Reminders (0 = Unlimited)'),
                    defaultValue: 3, range: '0..50', required: true
                input name: 'reminderPush', type: 'bool', title: fmtTitle('Send reminders via Push?'), defaultValue: true
                input name: 'reminderTts', type: 'bool', title: fmtTitle('Send reminders via TTS / Audio?'), defaultValue: true
            }
            input name: 'dailyReminderTime', type: 'time', title: fmtTitle('Daily Uncollected Mail Check Time (Optional)'),
                description: fmtDesc('Send a reminder at this time each day if mail is still in the mailbox (e.g., next morning at 8:00 AM).'), required: false
            if (settings.enableReminders == true || settings.dailyReminderTime) {
                input name: 'reminderMessage', type: 'text', title: fmtTitle('Reminder Message'),
                    defaultValue: 'Reminder: You still have mail in the mailbox (delivered %deliveredTime%).', required: false
            }
        }

        section(sectionHeader('Arrival Announcement')) {
            input name: 'announceOnArrival', type: 'bool', title: fmtTitle('Announce uncollected mail when someone arrives home?'),
                defaultValue: false, submitOnChange: true
            if (settings.announceOnArrival == true) {
                input name: 'presenceSensors', type: 'capability.presenceSensor', title: fmtTitle('Presence Sensors to Watch'),
                    multiple: true, required: true
                input name: 'arrivalDelaySeconds', type: 'number', title: fmtTitle('Delay After Arrival (Seconds)'),
                    description: fmtDesc('Wait this many seconds after arrival before announcing.'), defaultValue: 15, range: '0..300', required: true
                input name: 'arrivalMessage', type: 'text', title: fmtTitle('Arrival Announcement Message'),
                    defaultValue: 'Welcome home! You have mail in the mailbox.', required: false
            }
        }

        section(sectionHeader('Restrictions & Quiet Hours')) {
            input name: 'allowedModes', type: 'mode', title: fmtTitle('Only send notifications in these modes (Optional)'),
                multiple: true, required: false
            input name: 'quietStartTime', type: 'time', title: fmtTitle('Quiet Hours Start (Optional)'),
                description: fmtDesc('Suppresses TTS/Audio alerts during quiet hours.'), required: false
            input name: 'quietEndTime', type: 'time', title: fmtTitle('Quiet Hours End (Optional)'), required: false
            input name: 'quietSuppressPush', type: 'bool', title: fmtTitle('Also suppress Push notifications during Quiet Hours?'), defaultValue: false
            input name: 'pauseSwitch', type: 'capability.switch', title: fmtTitle('Pause Notifications Switch (Optional)'),
                description: fmtDesc('When this switch is ON, all notifications are paused.'), multiple: false, required: false
        }

        section(sectionHeader('Test Notifications')) {
            input name: 'btnTestNotify', type: 'button', title: 'Send Test Notification Now'
        }
    }
}

/* =========================================================================================
   LIFECYCLE & INITIALIZATION
   ========================================================================================= */

void installed() {
    logInfo "Installed ${APP_NAME} v${VERSION}"
    initialize()
}

void updated() {
    logInfo "Updated ${APP_NAME} v${VERSION}"
    unsubscribe()
    unschedule()
    initialize()
}

void initialize() {
    checkLogLevel()
    def child = ensureChildDevice()

    if (settings.mailboxContact) {
        String triggerEvt = settings.triggerOnEvent ?: 'open'
        subscribe(settings.mailboxContact, "contact.${triggerEvt}", 'mailboxOpenedHandler')
        logInfo "Subscribed to ${settings.mailboxContact.displayName} contact.${triggerEvt}"
    }

    if (settings.announceOnArrival == true && settings.presenceSensors) {
        subscribe(settings.presenceSensors, 'presence.present', 'presenceArrivalHandler')
        logInfo "Subscribed to presence arrival for ${settings.presenceSensors.size()} sensor(s)"
    }

    if (settings.dailyReminderTime) {
        schedule(settings.dailyReminderTime, 'dailyReminderHandler')
        logInfo "Scheduled daily uncollected mail check at ${formatTimeSetting(settings.dailyReminderTime)}"
    }

    if (child?.currentValue('mailStatus') == STATUS_HAS_MAIL && settings.enableReminders == true) {
        scheduleNextReminder()
    }
}

void appButtonHandler(String btn) {
    if (btn == 'btnToggleMail') {
        def child = getMailboxChildDevice()
        if (!child) return
        String currentStatus = child.currentValue('mailStatus') ?: STATUS_NO_MAIL
        if (currentStatus == STATUS_HAS_MAIL) {
            markMailCollected('Manual reset from app')
        } else {
            markMailDelivered('Manual trigger from app')
        }
    } else if (btn == 'btnTestNotify') {
        String msg = formatNotificationText(settings.deliveredMessage ?: 'You have mail!')
        sendNotifications(msg, true, true)
        logInfo "Sent test notification: '${msg}'"
    }
}

/* =========================================================================================
   CHILD DEVICE MANAGEMENT
   ========================================================================================= */

private String getChildDni() {
    return "mailbox-watcher-${app.id}"
}

private def getMailboxChildDevice() {
    return getChildDevice(getChildDni())
}

private def ensureChildDevice() {
    String dni = getChildDni()
    def child = getChildDevice(dni)
    String desiredLabel = settings.childDeviceLabel?.trim() ?: 'Mailbox Status'

    if (!child) {
        try {
            child = addChildDevice(NAMESPACE, CHILD_DRIVER, dni, [
                name       : desiredLabel,
                label      : desiredLabel,
                isComponent: true
            ])
            logInfo "Created child device '${desiredLabel}' (${dni})"
            child.setNoMail('Initial setup')
        } catch (Exception e) {
            logErr "Failed to create child device '${CHILD_DRIVER}': ${e.message}"
        }
    } else if (child.label != desiredLabel) {
        child.setLabel(desiredLabel)
        logInfo "Updated child device label to '${desiredLabel}'"
    }
    return child
}

/* =========================================================================================
   MAILBOX EVENT & TIME WINDOW LOGIC
   ========================================================================================= */

void mailboxOpenedHandler(evt) {
    logDebug "mailboxOpenedHandler(): ${evt.device.displayName} ${evt.name} = ${evt.value}"

    def child = ensureChildDevice()
    if (!child) return

    String currentStatus = child.currentValue('mailStatus') ?: STATUS_NO_MAIL

    if (currentStatus == STATUS_HAS_MAIL) {
        long cooldownMs = ((settings.cooldownSeconds != null ? settings.cooldownSeconds : 30) as Long) * 1000L
        long lastDelivMs = (state.lastDeliveredEpochMs ?: 0L) as Long
        long elapsedMs = now() - lastDelivMs

        if (lastDelivMs > 0 && elapsedMs < cooldownMs) {
            logInfo "Ignoring mailbox open during ${cooldownSeconds}s debounce cooldown (${Math.round(elapsedMs / 1000.0)}s elapsed)."
            return
        }

        markMailCollected("Mailbox opened (${evt.device.displayName})")
    } else {
        if (isWithinDeliveryWindow()) {
            markMailDelivered("Mailbox opened during delivery window (${evt.device.displayName})")
        } else {
            logInfo "Mailbox opened while '${STATUS_NO_MAIL}' outside expected delivery window; keeping '${STATUS_NO_MAIL}'."
        }
    }
}

private void markMailDelivered(String reason) {
    def child = ensureChildDevice()
    if (!child) return

    state.lastDeliveredEpochMs = now()
    state.reminderCount = 0
    child.setYouHaveMail(reason)
    logInfo "State changed to '${STATUS_HAS_MAIL}' (${reason})"

    if (settings.notifyDelivered != false) {
        String msg = formatNotificationText(settings.deliveredMessage ?: 'You have mail!')
        sendNotifications(msg, true, true)
    }

    if (settings.enableReminders == true) {
        scheduleNextReminder()
    }
}

private void markMailCollected(String reason) {
    def child = ensureChildDevice()
    if (!child) return

    unschedule('repeatReminderHandler')
    unschedule('sendArrivalAnnouncement')
    state.reminderCount = 0

    child.setNoMail(reason)
    logInfo "State changed to '${STATUS_NO_MAIL}' (${reason})"

    if (settings.notifyCollected == true) {
        String msg = formatNotificationText(settings.collectedMessage ?: 'Mailbox has been emptied.')
        sendNotifications(msg, true, true)
    }
}

private Boolean isWithinDeliveryWindow() {
    if (!settings.deliveryStartTime || !settings.deliveryEndTime) {
        logWarn 'Delivery time window not configured; allowing delivery at any time.'
        return true
    }

    TimeZone tz = location?.timeZone ?: TimeZone.getDefault()
    Date nowDate = new Date()

    if (settings.deliveryDays && settings.deliveryDays.size() > 0) {
        String todayName = nowDate.format('EEEE', tz)
        if (!(todayName in settings.deliveryDays)) {
            logDebug "Today (${todayName}) is not in expected deliveryDays ${settings.deliveryDays}."
            return false
        }
    }

    return isTimeWithinRange(nowDate, settings.deliveryStartTime, settings.deliveryEndTime, tz)
}

private Boolean isTimeWithinRange(Date targetDate, String startTimeStr, String endTimeStr, TimeZone tz) {
    Date startToday = timeToday(startTimeStr, tz)
    Date endToday   = timeToday(endTimeStr, tz)

    if (endToday.after(startToday)) {
        return !targetDate.before(startToday) && !targetDate.after(endToday)
    }
    return !targetDate.before(startToday) || !targetDate.after(endToday)
}

private String formatTimeSetting(String timeStr) {
    if (!timeStr) return ''
    try {
        TimeZone tz = location?.timeZone ?: TimeZone.getDefault()
        return timeToday(timeStr, tz).format('h:mm a', tz)
    } catch (Exception ignored) {
        return timeStr
    }
}

/* =========================================================================================
   REMINDERS & ARRIVAL ANNOUNCEMENTS
   ========================================================================================= */

private void scheduleNextReminder() {
    unschedule('repeatReminderHandler')
    if (settings.enableReminders != true) return

    int maxCount = (settings.maxReminders != null ? settings.maxReminders : 3) as Integer
    int currentCount = (state.reminderCount ?: 0) as Integer
    if (maxCount > 0 && currentCount >= maxCount) {
        logDebug "Max reminder count (${maxCount}) reached; stopping repeat reminders."
        return
    }

    int intervalMins = (settings.reminderIntervalMinutes ?: '120') as Integer
    runIn(intervalMins * 60, 'repeatReminderHandler', [overwrite: true])
    logDebug "Scheduled next uncollected mail reminder in ${intervalMins} minute(s)."
}

void repeatReminderHandler() {
    def child = getMailboxChildDevice()
    if (!child || child.currentValue('mailStatus') != STATUS_HAS_MAIL) {
        logDebug 'repeatReminderHandler(): Mail already collected; stopping reminders.'
        return
    }

    state.reminderCount = ((state.reminderCount ?: 0) as Integer) + 1
    String msg = formatNotificationText(settings.reminderMessage ?: 'Reminder: You still have mail in the mailbox (delivered %deliveredTime%).')
    sendNotifications(msg, settings.reminderPush != false, settings.reminderTts != false)
    logInfo "Sent repeat reminder #${state.reminderCount}: '${msg}'"

    scheduleNextReminder()
}

void dailyReminderHandler() {
    def child = getMailboxChildDevice()
    if (!child || child.currentValue('mailStatus') != STATUS_HAS_MAIL) {
        logDebug 'dailyReminderHandler(): No uncollected mail.'
        return
    }

    String msg = formatNotificationText(settings.reminderMessage ?: 'Reminder: You still have mail in the mailbox (delivered %deliveredTime%).')
    sendNotifications(msg, settings.reminderPush != false, settings.reminderTts != false)
    logInfo "Sent daily uncollected mail reminder: '${msg}'"
}

void presenceArrivalHandler(evt) {
    logDebug "presenceArrivalHandler(): ${evt.device.displayName} arrived"
    def child = getMailboxChildDevice()
    if (!child || child.currentValue('mailStatus') != STATUS_HAS_MAIL) return

    int delaySec = (settings.arrivalDelaySeconds != null ? settings.arrivalDelaySeconds : 15) as Integer
    if (delaySec > 0) {
        runIn(delaySec, 'sendArrivalAnnouncement', [overwrite: true])
    } else {
        sendArrivalAnnouncement()
    }
}

void sendArrivalAnnouncement() {
    def child = getMailboxChildDevice()
    if (!child || child.currentValue('mailStatus') != STATUS_HAS_MAIL) return

    String msg = formatNotificationText(settings.arrivalMessage ?: 'Welcome home! You have mail in the mailbox.')
    sendNotifications(msg, false, true)
    logInfo "Sent arrival announcement: '${msg}'"
}

/* =========================================================================================
   NOTIFICATIONS & LOGGING
   ========================================================================================= */

private Boolean isNotificationsPaused() {
    return settings.pauseSwitch && settings.pauseSwitch.currentValue('switch') == 'on'
}

private Boolean isModeAllowed() {
    return !settings.allowedModes || settings.allowedModes.contains(location.mode)
}

private Boolean isQuietHours() {
    if (!settings.quietStartTime || !settings.quietEndTime) return false
    TimeZone tz = location?.timeZone ?: TimeZone.getDefault()
    return isTimeWithinRange(new Date(), settings.quietStartTime, settings.quietEndTime, tz)
}

private String formatNotificationText(String template) {
    if (!template) return ''
    TimeZone tz = location?.timeZone ?: TimeZone.getDefault()
    Date nowDate = new Date()
    def child = getMailboxChildDevice()
    String deliveredTs = child?.currentValue('lastDelivered') ?: 'earlier'
    String sensorName = settings.mailboxContact?.displayName ?: 'Mailbox'

    return template
        .replace('%time%', nowDate.format('h:mm a', tz))
        .replace('%date%', nowDate.format('MMM d, yyyy', tz))
        .replace('%device%', sensorName)
        .replace('%deliveredTime%', deliveredTs)
}

private void sendNotifications(String msg, Boolean sendPush = true, Boolean sendSpeech = true) {
    if (!msg) return
    if (isNotificationsPaused()) {
        logInfo 'Notifications are paused via pause switch.'
        return
    }
    if (!isModeAllowed()) {
        logDebug "Current mode (${location.mode}) not in allowedModes; skipping notification."
        return
    }

    Boolean quiet = isQuietHours()

    if (sendPush && settings.pushDevices) {
        if (quiet && settings.quietSuppressPush == true) {
            logDebug 'Suppressing Push notification during Quiet Hours.'
        } else {
            String pushMsg = (settings.includeHubName == true) ? "[${location.name}] ${msg}" : msg
            settings.pushDevices.each { it.deviceNotification(pushMsg) }
        }
    }

    if (sendSpeech && (settings.ttsDevices || settings.audioDevices)) {
        if (quiet) {
            logDebug 'Suppressing TTS/Audio notification during Quiet Hours.'
        } else {
            Integer vol = settings.ttsVolume as Integer
            settings.ttsDevices?.each { dev ->
                if (vol != null && dev.hasCommand('setVolume')) dev.setVolume(vol)
                dev.speak(msg)
            }
            settings.audioDevices?.each { dev ->
                if (vol != null && dev.hasCommand('setVolume')) dev.setVolume(vol)
                dev.playText(msg)
            }
        }
    }
}

private String buildNotificationSummary() {
    List<String> parts = []
    if (settings.pushDevices) parts << "Push (${settings.pushDevices.size()})"
    if (settings.ttsDevices) parts << "TTS (${settings.ttsDevices.size()})"
    if (settings.audioDevices) parts << "Audio (${settings.audioDevices.size()})"
    if (!parts) return 'None configured'
    if (settings.enableReminders == true) parts << 'Repeat Reminders'
    if (settings.dailyReminderTime) parts << "Daily Check (${formatTimeSetting(settings.dailyReminderTime)})"
    if (settings.announceOnArrival == true) parts << 'Arrival Alert'
    return parts.join(', ')
}

private void logErr(String msg)   { if (getLogLevelInfo().level >= 1) log.error "${app.label ?: app.name}: ${msg}" }
private void logWarn(String msg)  { if (getLogLevelInfo().level >= 2) log.warn  "${app.label ?: app.name}: ${msg}" }
private void logInfo(String msg)  { if (getLogLevelInfo().level >= 3) log.info  "${app.label ?: app.name}: ${msg}" }
private void logDebug(String msg) { if (getLogLevelInfo().level >= 4) log.debug "${app.label ?: app.name}: ${msg}" }
private void logTrace(String msg) { if (getLogLevelInfo().level >= 5) log.trace "${app.label ?: app.name}: ${msg}" }