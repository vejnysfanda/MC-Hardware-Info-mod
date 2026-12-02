# Dualboot Hardware Info (DBHW)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE) [![Alpha release](https://img.shields.io/github/v/release/vejnysfanda/MC-Hardware-Info-mod?include_prereleases)](https://github.com/vejnysfanda/MC-Hardware-Info-mod/releases)

**0.1.0-alpha.2 · Fabric · Minecraft Java 26.2 · dedicated server**

Server-side hardware diagnostics. Players do not need a mod. Reads the server's visible hardware, not the client's. No external telemetry and no new listening port.

## Build and installation

### GitHub Actions (recommended)
1. Open **Actions → Build DBHW → Run workflow** (pushes also trigger the workflow).
2. Once green, download artifact `DBHW-Fabric-26.2`, extract it, and use `dualboot-hardware-info-0.1.0-alpha.2.jar` (not the `-sources.jar`).
3. Stop your Minecraft 26.2 Fabric server, put the JAR in `mods/`, keep Fabric API installed, start the server. Use Java 25.
4. Run `/hw`, `/hw CPU`, `/hw help` and (as operator) `/hw all`, `/hw html`.

### Local build
Install JDK 25 and Gradle 9.5.1, then in the project directory run `gradle build`. Output in `build/libs/`. Gradle wrapper is not bundled; optionally generate it with `gradle wrapper --gradle-version 9.5.1`. Build requires network access to Minecraft/Fabric/Maven repositories.

Versions: Minecraft 26.2, Fabric Loader 0.19.3, Fabric API 0.155.2+26.2, Loom 1.17.2, Gradle 9.5.1. DBHW does not load or invoke OSHI. It uses standard JVM metrics, Linux/Android `/proc`, selected `/sys` files and Android `getprop`. Windows hardware inventory uses a bounded, one-time local PowerShell/CIM query with explicitly selected fields. Minecraft itself may still ship/use OSHI; DBHW does not modify Minecraft's dependencies.

## Changes in alpha 2

- Removed all OSHI calls from DBHW, including reflective initialization.
- Replaced hardware inventory with platform-specific, non-identifying sources and JVM metrics.
- Eliminated the DBHW network adapter enumeration path that triggered `SIOCGIFHWADDR` errors on Android; Minecraft or other mods may still make their own calls.
- Added a source guard against reintroducing OSHI or address-enumeration APIs.

## Commands

`/hw` overview; `/hw cpu`, `/hw gpu`, `/hw ram`, `/hw storage`, `/hw motherboard`, `/hw device`, `/hw os`, `/hw java`, `/hw network`, `/hw temp`, `/hw uptime`, `/hw performance`, `/hw battery`, `/hw all`, `/hw html`, `/hw help`, `/hw reload`.

Subcommands are case-insensitive (`/hw CPU` = `/hw cpu`); TAB suggestions are permission-filtered. The root must be lowercase. Public defaults: overview, CPU, GPU, RAM, performance, help. Other sections require gamemaster/operator permissions. `all`, `html`, `reload` always require this permission. Change `publicSections` to control visibility, and run `/hw reload`.

## HTML report / Squaremap

Default `/hw html` creates a **private local file** `config/dbhw/report.html` on the server. Copy it to your device and open in a browser. It contains all collected sections and recent CPU/RAM trends (up to 60 samples). It does not expose a public URL by default.

Optional: reuse Squaremap's existing web server. Confirm its actual web root (`settings.web-directory.path` in Squaremap config, relative to Squaremap's data directory) and port. Set these in `config/dbhw/config.properties`:

```properties
publishHtml=true
liveHtml=true
webRoot=config/squaremap/web
baseUrl=http://example.invalid:25568/
intervalSeconds=10
```

The URL and directory are examples: adjust both to your real setup. Run `/hw reload`, then `/hw html`. The mod writes `<webRoot>/dbhw/index.html` and returns a clickable HTTP(S) URL. With `liveHtml=true`, it refreshes the public snapshot and the browser page at the configured interval (5–300 seconds). No extra server or port is opened. Squaremap must actually serve custom static files in that directory; this integration has not been tested against a running Squaremap instance. If a link returns 404, verify the web root and that custom static files are served. The local report still works.

Public HTML is accessible to anyone who can reach the map URL, not only Minecraft players. It contains only allowed sections, never network details, and does not intentionally collect IP addresses, MAC addresses, serial numbers, or host names. Consider restricting `publicSections` before publishing. To disable publication: set `publishHtml=false`, run `/hw reload`, and check that `dbhw/index.html` is removed; delete it manually if necessary. A public snapshot can remain on disk when the server stops; check the timestamp. The report is not an authenticated dashboard.

## Status / limitations

- Experimental alpha. Alpha 1 compiled successfully in GitHub Actions. Alpha 2 removes all DBHW calls to OSHI. Alpha 2 build, in-game behavior and phone compatibility require verification; the release workflow publishes binaries only after build and smoke tests pass.
- Windows x64, Linux x64/ARM64 and Android/Termux ARM64 are intended targets, not verified compatibility claims. Missing/restricted data is `N/A`. Android may deny access to some `/proc` and `/sys` paths without root; DBHW does not attempt to bypass restrictions. Linux GPU names may be PCI identifiers rather than marketing names. Windows CIM inventory is cached after its first attempt; Windows GPU VRAM, per-core load, temperatures, battery and network counters are not implemented in this alpha. macOS is limited to JVM/filesystem metrics.
- Hardware is sampled off the Minecraft tick thread. TPS is a measured tick count over at least five seconds; MSPT comes from the game if its getter is available. The first sample may lack performance data. Network reports cumulative traffic and link speed from explicitly selected Linux/Android sysfs files only. It never uses network interface enumeration, requests MAC addresses, IP addresses, BSSIDs, SSIDs, or reads Wi-Fi configuration. On Windows and other systems without these files the network section is N/A. JVM RAM is separate from system-visible RAM. No historical persistence; graphs reset on restart.
- No separate web service, no auto-upload of hardware data. GitHub Releases contains pre-releases; an installable JAR is attached only after the release build and smoke test succeed.

## Smoke tests
Run `bash tests/smoke.sh` with JDK 21+ (Linux/macOS or Git Bash). Exercises collector, HTML rendering, HTML escaping, public section filtering, and report writes without Minecraft. GitHub Actions also runs this test.

References: https://fabricmc.net/2026/06/15/262.html ; https://github.com/FabricMC/fabric-example-mod/tree/26.2 ; https://github.com/jpenilla/squaremap/wiki/Default-config.yml

## License

DBHW is licensed under the GNU General Public License, version 3 only (SPDX: `GPL-3.0-only`). See [LICENSE](LICENSE). Minecraft, Fabric and other dependencies retain their respective licenses.
