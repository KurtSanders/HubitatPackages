/**
 * Date & Time Utilities
 *
 * Virtual Hubitat Elevation driver providing rich date, time, calendar,
 * timezone, progress, and dashboard tile attributes for Rule Machine,
 * WebCoRE, and Hubitat Dashboards.
 *
 * Author: Kurt Sanders (SanderSoft)
 */

#include kurtsanders.SanderSoft-Library

import groovy.transform.Field
import java.text.SimpleDateFormat

static String version() { return '1.1.0' }
static String timeStamp() { return '2026/12/06 05:57 AM' }

@Field static final List<Integer> VALID_INTERVALS = [1, 2, 5, 10, 15, 20, 30, 60]

static String getOrdinal(int n) {
    int mod100 = n % 100
    if (mod100 >= 11 && mod100 <= 13) return 'th'
    switch (n % 10) {
        case 1:  return 'st'
        case 2:  return 'nd'
        case 3:  return 'rd'
        default: return 'th'
    }
}

static String pad2(int n) {
    return n < 10 ? "0${n}" : "${n}"
}

metadata {
    definition(
        name: 'Date & Time Utilities',
        namespace: 'kurtsanders',
        author: 'Kurt Sanders',
        importUrl: 'https://raw.githubusercontent.com/KurtSanders/HubitatPackages/main/resources/apps/Date-Time-Utilities/Date-Time-Utilities.groovy'
    ) {
        capability 'Actuator'
        capability 'Configuration'
        capability 'Refresh'

        // Driver Tracking Attributes
        attribute 'driverVersion', 'string'
        attribute 'lastUpdate', 'string'

        // Core Date & Time Attributes
        attribute 'DayName', 'string'
        attribute 'DayNameText3', 'string'
        attribute 'DayOfMonNum', 'string'
        attribute 'DayOfMonNumNoLead', 'number'
        attribute 'DayOfWeekNum', 'number'
        attribute 'DayOfYearNum', 'number'
        attribute 'DayOfYearOrd', 'string'
        attribute 'DaysInMonthNum', 'number'
        attribute 'DaysInYearNum', 'number'
        attribute 'DaysRemainingInMonth', 'number'
        attribute 'DaysRemainingInYear', 'number'
        attribute 'DayOfMonOrd', 'string'
        attribute 'DayOfMonSuf', 'string'
        attribute 'DayProgressPct', 'number'
        attribute 'EpochSeconds', 'number'
        attribute 'FormattedDate', 'string'
        attribute 'FormattedTime', 'string'
        attribute 'GMTDiffHours', 'string'
        attribute 'IsDayOfMonNumEven', 'string'
        attribute 'IsDayOfMonNumOdd', 'string'
        attribute 'IsDayOfYearNumEven', 'string'
        attribute 'IsDayOfYearNumOdd', 'string'
        attribute 'IsDSTActive', 'string'
        attribute 'IsLeapYear', 'string'
        attribute 'IsObservesDST', 'string'
        attribute 'IsWeekday', 'string'
        attribute 'IsWeekend', 'string'
        attribute 'IsWeekOfMonNumEven', 'string'
        attribute 'IsWeekOfMonNumOdd', 'string'
        attribute 'IsWeekOfYearNumEven', 'string'
        attribute 'IsWeekOfYearNumOdd', 'string'
        attribute 'MonthName', 'string'
        attribute 'MonthNameText3', 'string'
        attribute 'MonthNum', 'string'
        attribute 'MonthNumNoLead', 'number'
        attribute 'QuarterOfYear', 'number'
        attribute 'Season', 'string'
        attribute 'TZID', 'string'
        attribute 'TZIDText3', 'string'
        attribute 'TimeAntePostLower', 'string'
        attribute 'TimeAntePostUpper', 'string'
        attribute 'TimeHour12Num', 'string'
        attribute 'TimeHour12NumNoLead', 'number'
        attribute 'TimeHour24Num', 'string'
        attribute 'TimeHour24NumNoLead', 'number'
        attribute 'TimeMinNum', 'string'
        attribute 'TimeMinNumNoLead', 'number'
        attribute 'TimeOfDay', 'string'
        attribute 'WeekOfMonNum', 'number'
        attribute 'WeekOfYearNum', 'number'
        attribute 'YearNum2Dig', 'string'
        attribute 'YearNum4Dig', 'number'
        attribute 'YearProgressPct', 'number'
        attribute 'comparisonDate', 'number'
        attribute 'comparisonDateStr', 'string'
        attribute 'comparisonDateTime', 'number'
        attribute 'comparisonDateTimeStr', 'string'
        attribute 'comparisonTime', 'number'
        attribute 'comparisonTimeStr', 'string'
        attribute 'htmlTile', 'string'

        // Custom Commands
        command 'refreshScheduler'
        command 'clearAllStates'
        command 'setRefreshInterval', [[
            name: 'Interval (minutes)*',
            type: 'ENUM',
            constraints: ['1', '2', '5', '10', '15', '20', '30', '60']
        ]]
        command 'setLogLevel', [
            [name: 'Level*', type: 'ENUM', constraints: LOG_LEVELS.values() as List<String>],
            [name: 'Duration', type: 'ENUM', constraints: LOG_TIMES.values() as List<String>]
        ]
    }

    preferences {
        input name: 'autoUpdate', type: 'bool', title: fmtTitle('Enable Automatic Refresh?'), defaultValue: true, required: true
        input name: 'autoUpdateInterval', type: 'enum', options: [
            [1: '1 minute'],
            [2: '2 minutes'],
            [5: '5 minutes'],
            [10: '10 minutes'],
            [15: '15 minutes'],
            [20: '20 minutes'],
            [30: '30 minutes'],
            [60: '60 minutes (Hourly)']
        ], title: fmtTitle('Auto Refresh Interval'), defaultValue: 5, required: true

        input name: 'use24HourTile', type: 'bool', title: fmtTitle('Use 24-Hour Format for FormattedTime & HTML Tile?'), defaultValue: false, required: true
        input name: 'enableHtmlTile', type: 'bool', title: fmtTitle('Generate HTML Dashboard Tile (htmlTile)?'), description: fmtDesc('Disable to reduce hub events if not used on a Hubitat Dashboard.'), defaultValue: true, required: true

        // SanderSoft-Library Standardized Logging
        input name: 'logLevel', type: 'enum', title: fmtTitle('Logging Level'), description: fmtDesc('Select the verbosity level for Hubitat logs.'), options: LOG_LEVELS, defaultValue: 3, required: true
        input name: 'logLevelTime', type: 'enum', title: fmtTitle('Logging Duration'), description: fmtDesc('Automatically disable logging after the selected duration.'), options: LOG_TIMES, defaultValue: 0, required: true
    }
}

private void checkAndLogVersionDemarcation() {
    String currentVer = version()
    if (state.driverVersion != currentVer) {
        logTrace "=================== DRIVER VERSION UPDATE: v${currentVer} (${timeStamp()}) ==================="
        state.driverVersion = currentVer
    }
}

void parse(String description) {
    logDebug "parse(): ${description}"
}

/* =========================================================================================
   HUBITAT LIFECYCLE ROUTINES
   ========================================================================================= */

void installed() {
    logInfo "Installing driver v${version()} (${timeStamp()})..."
    initialize(true)
    manageSchedules(true)
    runCmd()
}

void updated() {
    logInfo 'Preferences updated'
    initialize(false)
    manageSchedules(false)
    runCmd()
}

void configure() {
    logInfo 'Configuring device...'
    initialize(false)
    manageSchedules(true)
    runCmd()
}

void refresh() {
    logDebug 'refresh() requested'
    runCmd()
}

void dailyRefresh() {
    logDebug 'dailyRefresh() executing...'
    runCmd()
}

void refreshScheduler() {
    logDebug 'refreshScheduler() requested manually.'
    manageSchedules(true)
}

void clearAllStates() {
    logInfo 'Clearing all current device states...'
    device.currentStates?.each { st ->
        device.deleteCurrentState(st.name)
    }
    updateAttribute('driverVersion', version())
    runCmd()
}

void setRefreshInterval(String intervalStr) {
    Integer newInterval = intervalStr?.isInteger() ? intervalStr.toInteger() : null
    if (newInterval == null || !(newInterval in VALID_INTERVALS)) {
        logWarn "Invalid refresh interval '${intervalStr}'. Allowed values: ${VALID_INTERVALS.join(', ')}"
        return
    }
    logInfo "Setting auto-refresh interval to ${newInterval} minute(s)."
    device.updateSetting('autoUpdateInterval', [type: 'enum', value: "${newInterval}"])
    manageSchedules(true)
}

private void initialize(Boolean isInstall = false) {
    checkAndLogVersionDemarcation()
    updateAttribute('driverVersion', version())

    if (isInstall) {
        checkLogLevel(level: 4, time: 30)
        device.updateSetting('logLevel', [type: 'enum', value: '4'])
        device.updateSetting('logLevelTime', [type: 'enum', value: '30'])
    } else {
        checkLogLevel()
    }
}

/* =========================================================================================
   SCHEDULE MANAGEMENT
   ========================================================================================= */

private void manageSchedules(Boolean forceRebuild = false) {
    Boolean isAuto = getSettingBool('autoUpdate', true)
    int interval = settings.autoUpdateInterval ? settings.autoUpdateInterval.toInteger() : 5
    if (!(interval in VALID_INTERVALS)) {
        logWarn "Unexpected interval ${interval}; falling back to 5 minutes."
        interval = 5
    }

    String currentConfigKey = "${isAuto}_${interval}"
    if (!forceRebuild && state.activeScheduleConfig == currentConfigKey) {
        logDebug "Schedule configuration unchanged (${currentConfigKey}). Skipping schedule rebuild."
        return
    }

    unschedule('mySchedule')
    unschedule('midnightSchedule')
    unschedule('dailySchedule')
    logInfo 'Cleared existing schedules.'

    if (isAuto) {
        if (interval == 60) {
            schedule('0 0 * ? * * *', 'mySchedule')
            logInfo 'Set periodic scheduled refresh every 60 minutes (top of hour).'
        } else {
            schedule("0 0/${interval} * ? * * *", 'mySchedule')
            logInfo "Set periodic scheduled refresh with ${interval} minute interval."
        }
    } else {
        logInfo 'Automatic Update is DISABLED.'
    }

    schedule('0 0 0 ? * * *', 'midnightSchedule')
    schedule('0 15 3 ? * * *', 'dailySchedule')
    logInfo 'Set daily schedules at 12:00 AM (date rollover) and 3:15 AM (post-DST check).'

    state.activeScheduleConfig = currentConfigKey
}

void mySchedule()       { runCmd() }
void midnightSchedule() { dailyRefresh() }
void dailySchedule()    { dailyRefresh() }

/* =========================================================================================
   DATE & TIME PARSING CORE LOGIC
   ========================================================================================= */

void runCmd() {
    Date now = new Date()
    TimeZone tz = location?.timeZone ?: TimeZone.getDefault()

    Calendar cal = Calendar.getInstance(tz, Locale.US)
    cal.setTime(now)

    // Single-pass SimpleDateFormat for localized names and timezone strings
    SimpleDateFormat sdf = new SimpleDateFormat('EEEE|EEE|MMMM|MMM|zzzz|z|Z|yyyy-MM-dd HH:mm:ss', Locale.US)
    sdf.setTimeZone(tz)
    String[] formattedParts = sdf.format(now).split('\\|')

    String DayName             = formattedParts[0]
    String DayNameText3        = formattedParts[1]
    String MonthName           = formattedParts[2]
    String MonthNameText3      = formattedParts[3]
    String TZID                = formattedParts[4]
    String TZIDText3           = formattedParts[5]
    String GMTDiffHours        = formattedParts[6]
    String lastUpdateFormatted = formattedParts[7]

    // Fast integer extraction via Calendar (zero intermediate String parsing)
    int YearNum4Dig         = cal.get(Calendar.YEAR)
    String YearNum4DigStr   = YearNum4Dig.toString()
    String YearNum2Dig      = YearNum4DigStr.substring(2)

    int MonthNumNoLead      = cal.get(Calendar.MONTH) + 1
    String MonthNum         = pad2(MonthNumNoLead)

    int DayOfMonNumNoLead   = cal.get(Calendar.DAY_OF_MONTH)
    String DayOfMonNum      = pad2(DayOfMonNumNoLead)

    int calDow              = cal.get(Calendar.DAY_OF_WEEK)
    int DayOfWeekNum        = (calDow == Calendar.SUNDAY) ? 7 : (calDow - 1)
    boolean isWeekend       = (calDow == Calendar.SATURDAY || calDow == Calendar.SUNDAY)

    int DayOfYearNum        = cal.get(Calendar.DAY_OF_YEAR)
    int WeekOfMonNum        = cal.get(Calendar.WEEK_OF_MONTH)
    int WeekOfYearNum       = cal.get(Calendar.WEEK_OF_YEAR)

    int DaysInMonthNum       = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    int DaysInYearNum        = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
    int DaysRemainingInMonth = DaysInMonthNum - DayOfMonNumNoLead
    int DaysRemainingInYear  = DaysInYearNum - DayOfYearNum

    int TimeHour24NumNoLead = cal.get(Calendar.HOUR_OF_DAY)
    String TimeHour24Num    = pad2(TimeHour24NumNoLead)

    int rawHour12           = cal.get(Calendar.HOUR)
    int TimeHour12NumNoLead = (rawHour12 == 0) ? 12 : rawHour12
    String TimeHour12Num    = pad2(TimeHour12NumNoLead)

    int TimeMinNumNoLead    = cal.get(Calendar.MINUTE)
    String TimeMinNum       = pad2(TimeMinNumNoLead)

    String TimeAntePostUpper = (cal.get(Calendar.AM_PM) == Calendar.AM) ? 'AM' : 'PM'
    String TimeAntePostLower = TimeAntePostUpper.toLowerCase()

    String comparisonDateStr     = "${YearNum4DigStr}${MonthNum}${DayOfMonNum}"
    String comparisonTimeStr     = "${TimeHour24Num}${TimeMinNum}"
    String comparisonDateTimeStr = "${comparisonDateStr}${comparisonTimeStr}"

    boolean LeapYearBool  = ((YearNum4Dig % 4 == 0 && YearNum4Dig % 100 != 0) || (YearNum4Dig % 400 == 0))
    boolean ObservesDST   = tz.observesDaylightTime()
    boolean DSTActiveBool = tz.inDaylightTime(now)

    boolean DayOfMonNumEven   = (DayOfMonNumNoLead % 2 == 0)
    boolean DayOfYearNumEven  = (DayOfYearNum % 2 == 0)
    boolean WeekOfMonNumEven  = (WeekOfMonNum % 2 == 0)
    boolean WeekOfYearNumEven = (WeekOfYearNum % 2 == 0)

    String DayOfMonSuf  = getOrdinal(DayOfMonNumNoLead)
    String DayOfMonOrd  = "${DayOfMonNumNoLead}${DayOfMonSuf}"
    String DayOfYearOrd = "${DayOfYearNum}${getOrdinal(DayOfYearNum)}"

    // Extended derived attributes
    int QuarterOfYear  = ((MonthNumNoLead - 1) / 3) + 1
    String Season      = getMeteorologicalSeason(MonthNumNoLead)
    String TimeOfDay   = getTimeOfDay(TimeHour24NumNoLead)
    long EpochSeconds  = (long) (now.getTime() / 1000L)

    double dayPctRaw  = ((TimeHour24NumNoLead * 60 + TimeMinNumNoLead) * 100.0d) / 1440.0d
    double yearPctRaw = (DayOfYearNum * 100.0d) / DaysInYearNum
    BigDecimal DayProgressPct  = Math.round(dayPctRaw * 10.0d) / 10.0
    BigDecimal YearProgressPct = Math.round(yearPctRaw * 10.0d) / 10.0

    String FormattedDate = "${DayNameText3}, ${MonthNameText3} ${DayOfMonNumNoLead}, ${YearNum4DigStr}"
    Boolean use24h = getSettingBool('use24HourTile', false)
    String FormattedTime = use24h ? "${TimeHour24Num}:${TimeMinNum}" : "${TimeHour12NumNoLead}:${TimeMinNum} ${TimeAntePostUpper}"

    Map<String, Object> events = [
        'DayName'               : DayName,
        'DayNameText3'          : DayNameText3,
        'DayOfMonNum'           : DayOfMonNum,
        'DayOfMonNumNoLead'     : DayOfMonNumNoLead,
        'DayOfMonOrd'           : DayOfMonOrd,
        'DayOfMonSuf'           : DayOfMonSuf,
        'DayOfWeekNum'          : DayOfWeekNum,
        'DayOfYearNum'          : DayOfYearNum,
        'DayOfYearOrd'          : DayOfYearOrd,
        'DaysInMonthNum'        : DaysInMonthNum,
        'DaysInYearNum'         : DaysInYearNum,
        'DaysRemainingInMonth'  : DaysRemainingInMonth,
        'DaysRemainingInYear'   : DaysRemainingInYear,
        'DayProgressPct'        : DayProgressPct,
        'EpochSeconds'          : EpochSeconds,
        'FormattedDate'         : FormattedDate,
        'FormattedTime'         : FormattedTime,
        'GMTDiffHours'          : GMTDiffHours,
        'IsDayOfMonNumEven'     : DayOfMonNumEven.toString(),
        'IsDayOfMonNumOdd'      : (!DayOfMonNumEven).toString(),
        'IsDayOfYearNumEven'    : DayOfYearNumEven.toString(),
        'IsDayOfYearNumOdd'     : (!DayOfYearNumEven).toString(),
        'IsDSTActive'           : DSTActiveBool.toString(),
        'IsLeapYear'            : LeapYearBool.toString(),
        'IsObservesDST'         : ObservesDST.toString(),
        'IsWeekday'             : (!isWeekend).toString(),
        'IsWeekend'             : isWeekend.toString(),
        'IsWeekOfMonNumEven'    : WeekOfMonNumEven.toString(),
        'IsWeekOfMonNumOdd'     : (!WeekOfMonNumEven).toString(),
        'IsWeekOfYearNumEven'   : WeekOfYearNumEven.toString(),
        'IsWeekOfYearNumOdd'    : (!WeekOfYearNumEven).toString(),
        'MonthName'             : MonthName,
        'MonthNameText3'        : MonthNameText3,
        'MonthNum'              : MonthNum,
        'MonthNumNoLead'        : MonthNumNoLead,
        'QuarterOfYear'         : QuarterOfYear,
        'Season'                : Season,
        'TZID'                  : TZID,
        'TZIDText3'             : TZIDText3,
        'TimeAntePostLower'     : TimeAntePostLower,
        'TimeAntePostUpper'     : TimeAntePostUpper,
        'TimeHour12Num'         : TimeHour12Num,
        'TimeHour12NumNoLead'   : TimeHour12NumNoLead,
        'TimeHour24Num'         : TimeHour24Num,
        'TimeHour24NumNoLead'   : TimeHour24NumNoLead,
        'TimeMinNum'            : TimeMinNum,
        'TimeMinNumNoLead'      : TimeMinNumNoLead,
        'TimeOfDay'             : TimeOfDay,
        'WeekOfMonNum'          : WeekOfMonNum,
        'WeekOfYearNum'         : WeekOfYearNum,
        'YearNum2Dig'           : YearNum2Dig,
        'YearNum4Dig'           : YearNum4Dig,
        'YearProgressPct'       : YearProgressPct,
        'comparisonDate'        : comparisonDateStr.toInteger(),
        'comparisonDateStr'     : comparisonDateStr,
        'comparisonDateTime'    : comparisonDateTimeStr.toLong(),
        'comparisonDateTimeStr' : comparisonDateTimeStr,
        'comparisonTime'        : comparisonTimeStr.toInteger(),
        'comparisonTimeStr'     : comparisonTimeStr,
        'lastUpdate'            : lastUpdateFormatted
    ]

    // Single read of all current states to avoid N separate DB/cache lookups
    Map<String, String> currentMap = [:]
    device.currentStates?.each { st ->
        currentMap[st.name] = st.value?.toString()
    }

    if (getSettingBool('enableHtmlTile', true)) {
        events['htmlTile'] = buildHtmlTile(
            FormattedTime, DayName, "${MonthName} ${DayOfMonOrd}, ${YearNum4DigStr}",
            TimeOfDay, Season, WeekOfYearNum, DayOfYearNum, DaysInYearNum,
            TZIDText3, DSTActiveBool
        )
    } else if (currentMap.containsKey('htmlTile')) {
        device.deleteCurrentState('htmlTile')
    }

    boolean debugEnabled = (getLogLevelInfo().level >= 4)
    events.each { String name, Object val ->
        String valStr = val?.toString()
        if (currentMap[name] != valStr) {
            String desc = "${device.displayName} - ${name} was set to ${valStr}"
            if (debugEnabled) logDebug desc
            sendEvent(name: name, value: val, descriptionText: desc)
        }
    }
}

private static String getMeteorologicalSeason(int month) {
    switch (month) {
        case 12: case 1: case 2:  return 'Winter'
        case 3:  case 4: case 5:  return 'Spring'
        case 6:  case 7: case 8:  return 'Summer'
        default:                  return 'Fall'
    }
}

private static String getTimeOfDay(int hour24) {
    if (hour24 >= 5 && hour24 < 12)  return 'Morning'
    if (hour24 >= 12 && hour24 < 17) return 'Afternoon'
    if (hour24 >= 17 && hour24 < 21) return 'Evening'
    return 'Night'
}

private static String buildHtmlTile(
    String formattedTime, String dayName, String fullDate,
    String timeOfDay, String season, int weekOfYear, int dayOfYear, int daysInYear,
    String tzShort, boolean dstActive
) {
    String dstBadge = dstActive ? 'DST' : 'STD'
    return "<div style='font-family:sans-serif;text-align:center;padding:6px;line-height:1.35;'>" +
           "<div style='font-size:1.5em;font-weight:700;'>${formattedTime}</div>" +
           "<div style='font-size:1.0em;font-weight:600;margin-top:2px;'>${dayName}</div>" +
           "<div style='font-size:0.9em;opacity:0.85;'>${fullDate}</div>" +
           "<div style='font-size:0.78em;opacity:0.75;margin-top:4px;'>" +
           "${timeOfDay} &bull; ${season} &bull; Wk ${weekOfYear} &bull; Day ${dayOfYear}/${daysInYear} &bull; ${tzShort} (${dstBadge})" +
           '</div></div>'
}

/* =========================================================================================
   UTILITY & SANDERSOFT LOGGING BRIDGE
   ========================================================================================= */

private void updateAttribute(final String attribute, final Object value, final String unit = null, final String type = null) {
    final String currentVal = device.currentValue(attribute)?.toString()
    if (currentVal == value?.toString()) return

    final String descriptionText = "${device.displayName} - ${attribute} was set to ${value}${unit ?: ''}"
    logDebug descriptionText
    sendEvent(name: attribute, value: value, unit: unit, type: type, descriptionText: descriptionText)
}

private Boolean getSettingBool(String key, Boolean defaultVal = false) {
    return settings[key] != null ? settings[key] as Boolean : defaultVal
}

private String logPrefix() {
    return "${device?.displayName ?: 'Date & Time Utilities'}:"
}

private void logError(String msg) { if (getLogLevelInfo().level >= 1) log.error "${logPrefix()} ${msg}" }
private void logWarn(String msg)  { if (getLogLevelInfo().level >= 2) log.warn  "${logPrefix()} ${msg}" }
private void logInfo(String msg)  { if (getLogLevelInfo().level >= 3) log.info  "${logPrefix()} ${msg}" }
private void logDebug(String msg) { if (getLogLevelInfo().level >= 4) log.debug "${logPrefix()} ${msg}" }
private void logTrace(String msg) { if (getLogLevelInfo().level >= 5) log.trace "${logPrefix()} ${msg}" }
