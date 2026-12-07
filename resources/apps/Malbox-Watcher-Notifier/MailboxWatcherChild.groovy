/**
 * Mailbox Watcher Child Driver
 *
 * Child device driver created by Mailbox Watcher & Notifier.
 * Toggles between "You have mail" (switch: on) and "No mail" (switch: off).
 *
 * Author: Kurt Sanders (SanderSoft)
 */

import groovy.transform.Field

@Field static final String VERSION         = '1.0.0'
@Field static final String STATUS_HAS_MAIL = 'You have mail'
@Field static final String STATUS_NO_MAIL  = 'No mail'

metadata {
    definition(
        name     : 'Mailbox Watcher Child',
        namespace: 'kurtsanders',
        author   : 'Kurt Sanders',
        importUrl: 'https://raw.githubusercontent.com/KurtSanders/HubitatPackages/master/resources/apps/Malbox-Watcher-Notifier/MailboxWatcherChild.groovy'
    ) {
        capability 'Actuator'
        capability 'Sensor'
        capability 'Switch'

        attribute 'mailStatus', 'string'
        attribute 'lastDelivered', 'string'
        attribute 'lastCollected', 'string'
        attribute 'htmlTile', 'string'

        command 'setYouHaveMail', [[name: 'Reason', type: 'STRING']]
        command 'setNoMail', [[name: 'Reason', type: 'STRING']]
        command 'resetMail'
    }

    preferences {
        input name: 'logEnable', type: 'bool', title: 'Enable debug logging', defaultValue: true
    }
}

void installed() {
    logInfo "Installed Mailbox Watcher Child v${VERSION}"
    setNoMail('Device installed')
}

void updated() {
    logInfo 'Preferences updated'
    if (logEnable) runIn(1800, 'logsOff')
}

void logsOff() {
    log.info "${device.displayName}: Debug logging disabled"
    device.updateSetting('logEnable', [value: 'false', type: 'bool'])
}

void on() {
    setYouHaveMail('Switch turned ON')
}

void off() {
    setNoMail('Switch turned OFF')
}

void resetMail() {
    setNoMail('Manual reset')
}

void setYouHaveMail(String reason = 'Mail delivered') {
    String ts = nowFormatted()
    sendEvent(name: 'switch', value: 'on', descriptionText: "${device.displayName}: ${STATUS_HAS_MAIL} (${reason})")
    sendEvent(name: 'mailStatus', value: STATUS_HAS_MAIL, descriptionText: "${device.displayName} mailStatus is '${STATUS_HAS_MAIL}'")
    sendEvent(name: 'lastDelivered', value: ts)
    updateHtmlTile(STATUS_HAS_MAIL, ts, device.currentValue('lastCollected') ?: 'Never')
    logDebug "setYouHaveMail(): ${reason}"
}

void setNoMail(String reason = 'Mail collected') {
    String ts = nowFormatted()
    sendEvent(name: 'switch', value: 'off', descriptionText: "${device.displayName}: ${STATUS_NO_MAIL} (${reason})")
    sendEvent(name: 'mailStatus', value: STATUS_NO_MAIL, descriptionText: "${device.displayName} mailStatus is '${STATUS_NO_MAIL}'")
    sendEvent(name: 'lastCollected', value: ts)
    updateHtmlTile(STATUS_NO_MAIL, device.currentValue('lastDelivered') ?: 'Never', ts)
    logDebug "setNoMail(): ${reason}"
}

private void updateHtmlTile(String status, String deliveredTs, String collectedTs) {
    boolean hasMail = (status == STATUS_HAS_MAIL)
    String bgColor  = hasMail ? '#c62828' : '#2e7d32'
    String icon     = hasMail ? '&#128236;' : '&#128237;'
    String subLabel = hasMail ? "Delivered: ${deliveredTs}" : "Collected: ${collectedTs}"

    String html = "<div style='font-family:sans-serif;text-align:center;padding:8px;border-radius:6px;background:${bgColor};color:#ffffff;'>" +
                  "<div style='font-size:1.6em;line-height:1.2;'>${icon}</div>" +
                  "<div style='font-size:1.05em;font-weight:700;margin-top:2px;'>${status}</div>" +
                  "<div style='font-size:0.75em;opacity:0.9;margin-top:4px;'>${subLabel}</div>" +
                  '</div>'
    sendEvent(name: 'htmlTile', value: html)
}

private String nowFormatted() {
    TimeZone tz = location?.timeZone ?: TimeZone.getDefault()
    return new Date().format('MMM d, h:mm a', tz)
}

private void logInfo(String msg) {
    log.info "${device.displayName}: ${msg}"
}

private void logDebug(String msg) {
    if (logEnable) log.debug "${device.displayName}: ${msg}"
}