# Adaptive UI foundation — stage 1

Base: CI build 87, commit `991dfe96cd178576335caf26beba2dd938a58dc8` on draft PR #19. No production release, signing changes, prayer data changes or permission changes.

## User-observed baseline (21–22 Dec 2026)

- Android 17/API 37 phone AVD: boot and install OK after WHPX and graphics adjustments; small 320×640 and standard 360×800 dp screens scroll, with date/settings overlap observed at narrow width. At approximately 411×914 dp three columns. At 600×960 and 800×1280 dp portrait, three columns and underused space.
- 1280×800 dp landscape tablet: existing wide board distributes five prayer tiles horizontally.
- Android TV API 25, 1920×1080 at 320 dpi: install, launch, mosque setup and remote access to settings succeeded; focus indicator unclear. This is a legacy compatibility check, not modern Google TV qualification.
- Device clock/timezone updated after switching GMT to Europe/Berlin; alarm rescheduling not verified.
- Weather off by default, header/occasion cycling and sunrise placement are existing policies, not evidence of missing prayer data.

## Stage 1 behavior

- Classify current window width at 600/840/1200/1600 dp; independently identify landscape, short height (<480 dp), and TV system features.
- Keep existing bounded wide board for TV and tall landscape; use existing scrollable board on portrait and short handheld landscape.
- Add Automatic prayer layout as schema default. Preserve valid persisted row/grid/list choices. Unstored historical defaults cannot be distinguished from an unrecorded user choice of that same value.
- In automatic scrollable layouts use measured available width, font scale and gaps; balance incomplete rows, fill the row without empty trailing cells, and retain every verified prayer tile/index. Existing explicit layout modes retain their geometry.
- Keep language=system default, weather opt-in, mosque URL unset by default, and all prayer repository/parser/time-selection code unchanged.

## Before acceptance

Rebuild test APK with the existing isolated test signing process. Compare identical mosque and settings on the same display profiles, including RTL, long German text, font scale 1.5/2, rotation, missing data and legacy/modern TV. Verify custom layout persistence across restart/update. Focus indicator, first-launch wizard, ribbon/heading overlap, full per-profile settings resolver, and full screenshot automation remain follow-up tasks. No production merge until CI/signing and physical checks pass.

## CI signing verification (22 Dec 2026)

- Build 89 compiled successfully, passed unit tests and lint. Persistent test signing failed on the invalid Base64 secret in the initial run and its retry.
- The owner verified that the local `alathan-test` certificate matches the installed-test-lineage APK from build 87, and updated only `ALATHAN_TEST_KEYSTORE_B64` through GitHub CLI. A fresh workflow run is needed to verify the updated secret; no signing checks are disabled and no production key is involved.

- Fresh build 90 still rejected the Base64 format, although compilation, tests and lint passed. The owner then re-uploaded the existing key using raw ASCII stdin, avoiding PowerShell pipeline encoding. Queue fresh CI; prepare local re-signing of build 90 using the same verified certificate in parallel.

## Build 90 visual checks (23 Dec 2026)

Owner confirmed the locally verified Test 90 installed over Test 87 with settings retained. Automatic layout on phone AVD: ~411×914 (3+2), 320×640 (2+2+1; scroll reaches all prayers/occasions), 600×960 (3+2; scroll needed), 800×1280 (one row; unused vertical space), 1280×800 landscape (five cards visible; unconfigured weather placeholder), Android TV API 25 at 960×540 dp (five cards visible, settings gear shown). ADB size overrides are simulated windows, not physical tablets. Remote focus, modern TV, German, font scaling and real hardware remain pending. Compact fixed settings gear and corner ribbon overlapped scrolling content on the smallest profile. Build 91 automatic signing still failed at Base64 preflight; local signing remains the test path.

## Stage 2 candidate

- Separate compact controls (device/status/title and accessible settings action) from the scrolling board, and reserve an independent bottom ribbon region; the bounded landscape board retains its existing version label. The extra fixed areas reduce the available scroll viewport, especially on very small screens; inspect after build.
- Visible settings focus ring with localized accessibility label; remote verification still required.
- Hide only empty weather location placeholder on the board; preserve real configured weather and failure states, and location controls in Settings. Wide board retains symmetric side zones and centered clock.
- Automatic tablet portrait uses the available vertical viewport; a single prayer row gets bounded minimum card heights when no explicit height is requested. Preserve manually chosen card height and row geometry. UI acceptance pending.
- No changes to prayer source/rows, scheduling, persisted settings, production signing, or release version.

## Test 92 visual acceptance (23–24 Dec 2026) and stage 3 candidate

- Owner locally signed Test 92 with the verified test certificate; CI compilation, unit tests and lint passed, but automatic signing still rejected Base64. API 25 TV: clear focus ring in dashboard and Arabic settings, retained prayer times, no empty weather card. Back via emulator remote failed, but injected KEYCODE_BACK returned from sections and correctly hid the keyboard before dismissing its editor. Physical remote and modern TV remain pending.
- Seven simulated profiles inspected: TV 960×540 dp; portrait 320×640, 411×914, 480×960, 600×960, 800×1280; landscape 1280×800. Fixed header works; compact diagonal label clipped and footer consumes space. Prayer rows remain accessible by scrolling; medium-phone and small-tablet screens need less vertical overhead. Large portrait tablet uses one row and fills the viewport better; landscape shows all prayer cards and smaller seconds.
- Stage 3: reuse the existing measured single-run small-tail clock on portrait; compact end-aligned horizontal version label replaces clipped diagonal canvas; reduce normal automatic default gaps/card sizes only, preserve non-default values and enlarged font/zoom layouts; enlarge tablet headings, pills and occasion labels. These are candidates, not visual acceptance. No source, scheduling or release/signing changes.
