# Date & Time Utilities (Hubitat Elevation Driver)

A lightweight, high-performance virtual device driver for **Hubitat Elevation** that exposes granular date, time, calendar, timezone, progress, and dashboard tile attributes for use in **Rule Machine**, **WebCoRE**, and **Hubitat Dashboards**.

## Features

- **Granular Date & Time Attributes**: Day/month names (full & 3-letter), padded and unpadded numbers, ordinals (`1st`, `2nd`, `3rd`), ISO day of week (`1`–`7`), week of month/year, and 12h/24h time components.
- **Comparison Helpers**: Numeric and string `comparisonDate` (`yyyyMMdd`), `comparisonTime` (`HHmm`), and `comparisonDateTime` (`yyyyMMddHHmm`) attributes for effortless range checks in rules.
- **Calendar & Parity Flags**: `IsWeekend`, `IsWeekday`, `IsLeapYear`, `IsDSTActive`, `IsObservesDST`, and even/odd flags for day of month, day of year, week of month, and week of year.
- **Progress & Derived Context**: `QuarterOfYear`, `Season`, `TimeOfDay` (`Morning`/`Afternoon`/`Evening`/`Night`), `DaysRemainingInMonth`, `DaysRemainingInYear`, `DayProgressPct`, `YearProgressPct`, and `EpochSeconds`.
- **Dashboard HTML Tile (`htmlTile`)**: Compact formatted tile ready for Hubitat Dashboard Attribute tiles (toggleable in preferences).
- **Hub-Friendly Scheduling**: Configurable auto-refresh (`1`, `2`, `5`, `10`, `15`, `20`, `30`, or `60` minutes) plus automatic daily refreshes at midnight (`12:00 AM`) and post-DST (`3:15 AM`), with single-read state diffing to only emit events when values change.
- **SanderSoft Library Logging**: Standardized `logLevel` (`Off`, `Error`, `Warn`, `Info`, `Debug`, `Trace`) and `logLevelTime` auto-off timer via `kurtsanders.SanderSoft-Library`.

## Prerequisites

- **SanderSoft-Library** (`resources/libraries/SanderSoft-Library.groovy`) installed under **Libraries Code** in Hubitat (namespace `kurtsanders`, name `SanderSoft-Library`).

## Installation

### Option 1: Hubitat Package Manager (HPM)
1. Open **Hubitat Package Manager** on your hub.
2. Select **Install** → **From a URL** and paste the `packageManifest.json` raw URL.

### Option 2: Manual Installation
1. In your Hubitat UI, go to **Libraries Code** → **New Library** and import/paste `SanderSoft-Library.groovy`, then click **Save**.
2. Go to **Drivers Code** → **New Driver**, paste `Date-Time-Utilities.groovy` (or use **Import** with the raw GitHub URL), and click **Save**.
3. Go to **Devices** → **Add Device** → **Virtual**.
4. Enter a **Device Name**, set **Type** to `Date & Time Utilities`, and click **Save Device**.

## Preferences

| Preference | Default | Description |
|---|---|---|
| **Enable Automatic Refresh?** | `true` | Enables periodic scheduled updates. |
| **Auto Refresh Interval** | `5 minutes` | Interval in minutes (`1, 2, 5, 10, 15, 20, 30, 60`). |
| **Use 24-Hour Format** | `false` | Controls `FormattedTime` and `htmlTile` clock format. |
| **Generate HTML Dashboard Tile** | `true` | Enables/disables `htmlTile` attribute updates. |
| **Logging Level (`logLevel`)** | `Info (3)` | Standardized SanderSoft logging verbosity (`Off` through `Trace`). |
| **Logging Duration (`logLevelTime`)** | `Indefinitely (0)` | Optional auto-off timer for logging (`1 Minute` to `24 Hours`). |

## Custom Commands

- `refresh()` — Immediately recalculates and updates changed attributes.
- `refreshScheduler()` — Rebuilds the periodic and daily cron schedules.
- `clearAllStates()` — Clears all current device states and runs a fresh update.
- `setRefreshInterval(interval)` — Dynamically changes the auto-refresh interval (`1`, `2`, `5`, `10`, `15`, `20`, `30`, `60`) from Rule Machine or WebCoRE.
- `setLogLevel(levelName, timeName)` — Programmatically sets the SanderSoft logging level and auto-off duration.

## License

Maintained by **Kurt Sanders** ([SanderSoft](https://github.com/KurtSanders)).
