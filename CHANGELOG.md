# Changelog

## 1.0.6
- Shared update system (App-Template docs/UPDATE-SYSTEM.md): silent updates on Android 12+, a small notice elsewhere, "what's new" points, trial builds for test devices
- The screen stays open for weeks, so it also offers an update with a small notice once a day
- Prayer times are refused when the mosque's page redirects to another mosque or another site
- Encrypted settings backup in Download/MohApps that survives uninstalling (App-Template docs/BACKUP-SYSTEM.md); a visible focus frame for the remote
- Freezes, native crashes and system kills are reported at the next start (Android 11+)

## 1.0.5
- Prayer times load again from mosque pages in mawaqit.net's new encoded format; still only the mosque's own calendar
- The chosen language survives a restart before Android 13

## 1.0.4
- Prayer times only from the dated calendar of the mosque page; the calculated fallback (Aladhan) is gone

## 1.0.3
- Error reports to the shared dashboard (message, stack trace, last log lines, all redacted), so problems can be seen and fixed quickly
- Feature switches from the dashboard

## 1.0.2
- Shared dashboard of all apps: anonymous usage statistics (switchable in Settings → System), developer messages, forced update, device block
- Releases are published automatically after every merge that raises VERSION_NAME

## 1.0.0
- Custom-drawn prayer times screen for Google TV / Fire TV (Fire OS 6+, Android 7.0+)
- Times from your mosque page on mawaqit.net, calculated times (Aladhan) as fallback, offline cache
- Everything adjustable: layout, sizes, colors, spacing, corner radius, digits, language, themes
- Phone control and live log viewer on the home network (off by default)
- In-app updates via GitHub Releases (same signature = installs over the old version, data kept)
- Splash with progress, version ribbon, Arabic (RTL) / English / German
