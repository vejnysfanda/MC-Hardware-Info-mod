# Dualboot Hardware Info (DBHW)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE) [![Alpha release](https://img.shields.io/github/v/release/vejnysfanda/MC-Hardware-Info-mod?include_prereleases)](https://github.com/vejnysfanda/MC-Hardware-Info-mod/releases) [![Modrinth](https://img.shields.io/badge/Modrinth-HW%20Info-1BD96A?logo=modrinth&logoColor=white)](https://modrinth.com/mod/hw-info)

**0.1.0-alpha.7 · Fabric · Minecraft Java 26.2 · dedicated server**

Server-side hardware diagnostics. Players do not need a mod. Reads the server's visible hardware, not the client's. No external telemetry and no new listening port.

Project page: [HW Info on Modrinth](https://modrinth.com/mod/hw-info) · [GitHub Releases](https://github.com/vejnysfanda/MC-Hardware-Info-mod/releases)

## Privacy warning for Alpha 1

> [!WARNING]
> The first alpha release is still available on GitHub for historical purposes, but use it at your own risk. Alpha 1 uses OSHI to enumerate network interfaces, which may access MAC addresses internally and cause permission-denied warnings on Android/Termux. Its hardware report includes interface names, link speeds and traffic counters; the released source does not explicitly print MAC addresses. The `/hw all` command is restricted to server operators/gamemasters.
>
> Starting with Alpha 2, HW Info no longer intentionally queries MAC addresses, IP addresses, SSIDs or BSSIDs. Since Alpha 3, the network report has been limited to connection type (Wi-Fi, Ethernet, both, or N/A).
>
> **Using the latest available release is strongly recommended.**

## Build and installation

### GitHub Actions (recommended)
1. Open **Actions → Build DBHW → Run workflow** (pushes also trigger the workflow).
2. Once green, download artifact `DBHW-Fabric-26.2`, extract it, and use `dualboot-hardware-info-0.1.0-alpha.7.jar` (not the `-sources.jar`).
3. Stop your Minecraft 26.2 Fabric server, put the JAR in `mods/`, keep Fabric API installed, start the server. Use Java 25.
4. Run `/hw`, `/hw CPU`, `/hw help` and (as operator) `/hw all`, `/hw html`.

### Local build
Install JDK 25 and Gradle 9.5.1, then in the project directory run `gradle build`. Output in `build/libs/`. Gradle wrapper is not bundled; optionally generate it with `gradle wrapper --gradle-version 9.5.1`. Build requires network access to Minecraft/Fabric/Maven repositories.

Versions: Minecraft 26.2, Fabric Loader 0.19.3, Fabric API 0.155.2+26.2, Loom 1.17.2, Gradle 9.5.1. DBHW optionally reuses Minecraft's bundled OSHI for selected desktop CPU, memory, GPU and temperature queries; no additional native library is bundled. DBHW never initializes OSHI on Android/Termux. JVM metrics, Linux/Android `/proc`, selected `/sys` files, Android `getprop` and bounded local Windows CIM queries provide fallbacks. Network type is detected separately and never via OSHI. Minecraft and other mods may make their own queries.

## Changes in alpha 7 – The Potato Upgrade

- Three new HTML history graphs: first reported battery charge and temperature, and CPU temperature. They reuse the existing 60 in-memory timestamped samples; missing values are gaps, not zero. Cached battery readings can repeat. The graphs are visible in private reports and only when their respective battery/temp section is enabled in public reports.
- Device uptime: validated /proc/uptime, /proc/stat boot-time fallback, and a bounded Android-only /system/bin/uptime -s fallback if available. Boot-time calculations are wall-clock estimates; failure remains N/A. No permissions are bypassed.
- CPU temperature, battery and device uptime source labels in their sections and operator debug output. Missing sensors are reported explicitly.
- Existing configuration, optional Termux battery API, network privacy and Squaremap integration are unchanged. No new port, network identifier queries or companion app.
- Alpha 6.1 passed Windows 11 x64 and Android ARM64 device testing; Alpha 7 requires fresh runtime tests. The private operator report link remains deferred.

## Changes in alpha 6.1 – Platform detection hotfix

- Windows takes precedence over Android/Termux detection. A generic `/system` directory no longer identifies Android.
- Prevents the Android RAM restriction from discarding valid Windows memory readings and allows the Windows NVIDIA SMI probe to run.
- `/hw debug` now shows the actual collector mode; `/hw version` is unchanged except for the version number.
- Adds platform-classification regression checks, including Windows with misleading Android/Termux indicators. Device retesting is required.

## Changes in alpha 6 – The RAM Strikes Back

- Independent Windows ComputerInfo physical-memory probe (total and available from a single host API), separate from CIM/battery queries. Cached for 20 seconds; timeout and invalid data retain existing fallbacks. Host memory can differ from JVM/container limits.
- Optional NVIDIA SMI query on recognized NVIDIA GPU systems, using installed tools at standard system paths only. Reads GPU model and total framebuffer memory; no serial, UUID or bus address. Bounded execution, cached 10 minutes, exact and unambiguous model matching only. If unavailable, existing GPU data is retained.
- Debug shows native and CIM memory-probe outcomes and NVIDIA probe status, without raw command output. Windows SoC is not counted as a failure. Exact permission failures are not inferred from missing data.
- HTML adds Java process CPU history and timestamp-based UTC axes. Existing local/public report behavior and permission filtering are unchanged.
- Android platform label in `/hw version` is unchanged. Android Wi-Fi, temperature and private report download links remain open work.
- Alpha 5 was runtime-tested on Android 14 ARM64 and Windows 11 x64 by the project owner. Alpha 6 requires new device testing.

## Changes in alpha 5

- Physical GPU candidates are ordered before known virtual/display adapters; dedicated/integrated categories are inferred from recognizable names, unknown hardware is unclassified. Virtual adapters have separate `vGPU` labels and a `/hw vgpu` view. The overview prefers dedicated, integrated, then unclassified GPU candidates; virtual-only systems have an explicit fallback. This is not a measurement of which GPU an application uses.
- Windows: additional available-memory performance counter, validation of RAM totals, source labels, and more accurate reported CPU-clock wording. Dedicated VRAM is shown only when supported by a suitable source; shared memory capacity is not guessed. Unknown-capacity storage devices are identified separately.
- Linux/Android: count the OS online CPU list when accessible, and report Java process CPU usage separately from system load. Termux battery fallback also works if all sysfs battery fields are unavailable.
- New `/hw status`, `/hw version`, and operator-only `/hw debug` commands. Debug lists unavailable fields without collecting extra identifiers; it cannot always identify the exact reason for N/A.
- Sample-based TPS averages (up to 1 and 5 minutes), recent MSPT sample peak, Java heap usage, plus TPS/MSPT/heap history in the HTML report. These are sampled statistics, not exact per-tick measurements.
- Privacy remains unchanged: no address queries, public report filtering, no extra web listener. A private, expiring OP download link is deferred until authenticated delivery can be supported safely; never put the private report in the public Squaremap directory.
- Actual Android and Windows runtime testing of alpha 5 is still required.

## Changes in alpha 4

- Neutral default name: `serverName=Your server name`. Existing configurations remain unchanged.
- Windows: CPU and board/device registry fallbacks; encoded PowerShell commands; longer bounded CIM timeout, partial inventory preservation, periodic retry on incomplete inventory; separate RAM and battery sampling. No elevated permissions required. Desktop OSHI remains optional for hardware only.
- Android: the known T Phone Pro + MT6833 combination resolves to MediaTek Dimensity 700; Mali-G57 MC2 is shown as the expected integrated GPU, not a measured result. Ambiguous SoC identifiers are not assigned a marketing name by themselves.
- Added Linux CPU utilization and hwmon temperature fallbacks, and optional Termux battery status. No attempt to read blocked data or use root.
- Network remains connection type only. Android may still report N/A where link state is inaccessible.
- TPS display is capped at the configured target during normal operation (20 TPS fallback if the target is unavailable), not when detected sprinting.
- Added Windows and Linux smoke checks, known-device and battery parsing fixtures, and retained prohibited-address source checks.

### Optional Android battery information

If Termux:API and its companion command package are already installed and working, set `termuxBatteryApi=true` in `config/dbhw/config.properties`, then use `/hw reload`. DBHW runs only `termux-battery-status`, at most once per minute when sysfs battery data is absent, with a four-second timeout. It reads charge, battery temperature and status only. The option defaults off; no additional permissions are required by DBHW itself. Battery temperature is not CPU temperature. No Wi-Fi information command is used.

## Commands

`/hw` overview; `/hw cpu`, `/hw gpu`, `/hw ram`, `/hw storage`, `/hw motherboard`, `/hw device`, `/hw os`, `/hw java`, `/hw network`, `/hw temp`, `/hw uptime`, `/hw performance`, `/hw battery`, `/hw all`, `/hw html`, `/hw help`, `/hw reload`, `/hw vgpu`, `/hw status`, `/hw version`, `/hw debug`.

Subcommands are case-insensitive (`/hw CPU` = `/hw cpu`); TAB suggestions are permission-filtered. The root must be lowercase. Public defaults: overview, CPU, GPU, RAM, performance, help. Other sections require gamemaster/operator permissions. `all`, `html`, `reload`, `debug` always require this permission. `vgpu`, `status`, and `version` follow GPU, performance, and help permissions respectively. Change `publicSections` to control visibility, and run `/hw reload`.

## HTML report / Squaremap

Default `/hw html` creates a **private local file** `config/dbhw/report.html` on the server. Copy it to your device and open in a browser. It contains all collected sections and recent CPU/RAM/TPS/MSPT/Java heap/Java process CPU trends (up to 60 samples). It does not expose a public URL by default.

**Dualboot Gaming test server:** HW Info's HTML report is configured to use the same HTTP port and existing web server as Squaremap on our test server. This avoids opening a fourth port alongside the Minecraft server, Simple Voice Chat and the map. HW Info does not start a separate web server. This is our test-server configuration, not a requirement or default port for other servers.

Optional: reuse Squaremap's existing web server. Confirm its actual web root (`settings.web-directory.path` in Squaremap config, relative to Squaremap's data directory) and port. Set these in `config/dbhw/config.properties`:

```properties
publishHtml=true
liveHtml=true
webRoot=config/squaremap/web
baseUrl=http://example.invalid:25568/
intervalSeconds=10
```

The URL and directory are examples: adjust both to your real setup. Run `/hw reload`, then `/hw html`. The mod writes `<webRoot>/dbhw/index.html` and returns a clickable HTTP(S) URL. With `liveHtml=true`, it refreshes the public snapshot and the browser page at the configured interval (5–300 seconds). No extra server or port is opened. Squaremap must actually serve custom static files in that directory. The shared-port configuration is used on our test server; external accessibility and compatibility with other Squaremap installations are not guaranteed. If a link returns 404, verify the web root and that custom static files are served. The local report still works.

Public HTML is accessible to anyone who can reach the map URL, not only Minecraft players. It contains only allowed sections, never network details, and does not intentionally collect IP addresses, MAC addresses, serial numbers, or host names. Consider restricting `publicSections` before publishing. To disable publication: set `publishHtml=false`, run `/hw reload`, and check that `dbhw/index.html` is removed; delete it manually if necessary. A public snapshot can remain on disk when the server stops; check the timestamp. The report is not an authenticated dashboard.

## Status / limitations

- Experimental alpha. Alpha 3, Alpha 4 and Alpha 5 were tested by the project owner on Android ARM64 and Windows 11; alpha 6 needs new runtime testing. Release workflow publishes binaries only after build and smoke checks pass.
- Windows x64, Linux x64/ARM64 and Android/Termux ARM64 are intended targets; each new version needs runtime testing. Missing/restricted data is N/A. Android may deny access to system files without root; DBHW does not bypass restrictions. Linux GPU names may be PCI identifiers. Windows CIM inventory retries incomplete queries and caches complete inventory; battery and RAM fallbacks are sampled periodically. Windows per-core load and CPU temperature may still be unavailable. macOS may use selected desktop hardware queries but network type is N/A.
- Hardware is sampled off the Minecraft tick thread. TPS is measured over at least five seconds and capped at the target outside detected sprinting; MSPT comes from the game if its getter is available. The first sample may lack performance data. Network reports only active Wi-Fi/Ethernet link types; DBHW does not explicitly request MAC/IP addresses, BSSID, SSID, routing tables or Wi-Fi configuration. Linux/Android reads only link status and type; Windows queries only selected medium/status properties via local CIM. If unavailable, the value is N/A. Underlying OS/library implementations and other Minecraft components are outside DBHW's control. JVM RAM is separate from system-visible RAM. No historical persistence; graphs reset on restart.
- No separate web service, no auto-upload of hardware data. GitHub Releases contains pre-releases; an installable JAR is attached only after the release build and smoke test succeed.

## Smoke tests
Run `bash tests/smoke.sh` with JDK 21+ (Linux/macOS or Git Bash). Exercises collector, network type fixtures, HTML rendering, HTML escaping, public section filtering, and report writes without Minecraft. Optional desktop OSHI runtime integration and Android Termux:API need actual Minecraft/device tests. The release workflow also runs the smoke test on Windows. GitHub Actions also runs this test.

References: https://fabricmc.net/2026/06/15/262.html ; https://github.com/FabricMC/fabric-example-mod/tree/26.2 ; https://github.com/jpenilla/squaremap/wiki/Default-config.yml

## License

DBHW is licensed under the GNU General Public License, version 3 only (SPDX: `GPL-3.0-only`). See [LICENSE](LICENSE). Minecraft, Fabric and other dependencies retain their respective licenses.
