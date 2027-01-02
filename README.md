# Aegis Neo

**Name:** Aegis  
**Codename:** Neo  
**Main branch version:** 0.6.7<br>
**Published builds:** [GitHub Releases](https://github.com/warwakei/aegis/releases)  
**Our discord:** [Click](https://discord.gg/CSjt38SxdZ)

## Looking ahead

**Aegis: Onyx** might be our next branch after Neo. For now we’re staying on Minecraft 1.21.11.

## Minecraft Info

* **Game Version:** 1.21.11
* **Modloader:** Fabric
* **Dependencies:** Fabric API only

## Run the full pack

Download [the full pack](https://github.com/warwakei/aegis/releases/tag/v0.6.7-beta) and extract it. Install a 64-bit JDK 21. The first launch needs internet for Gradle, Minecraft and game assets.

* **Windows** — double-click `aegis-runclient.bat` in the root folder.
* **Linux and macOS** — run `cd source && sh gradlew runClient` from the root folder.

The pack includes Sodium, Lithium, FerriteCore and the other mods in [mods](mods). Gradle builds Aegis from source. Keep the release JAR out of this folder to avoid loading Aegis twice.

After a successful first launch, use `aegis-runclient.bat --offline` or `sh gradlew runClient --offline` with the same Gradle cache. This lets Gradle reuse cached dependencies. Online services still need a connection.

## Already have Fabric?

Use Minecraft 1.21.11, Fabric Loader 0.17.3 or newer and Fabric API. Drop **AegisNeo-0.6.7.jar** into your mods folder and remove older Aegis versions. No updater required. The standalone JAR leaves your mod selection up to you.

## Startup and graphics

Aegis opens maximized in windowed mode and requests focus where the desktop allows it. No custom splash or intro video. Use `.set variant interface 065e` for Aurora. The optional `065e_rt` interface requires Windows x64 and DXR support. See [Showcase](source/SHOWCASE.md).

## Build with Aegis Sentinel

Use JDK 21 and the GitHub CLI signed in with permission to run workflows on warwakei/aegis.
In `source`, run `./gradlew build` or `./gradlew compileJava` (Windows — `gradlew.bat`).
Sentinel waits for the Actions run matching the published branch, commit and request ID.
For a source archive without Git history it checks published main. It never pushes local edits.
Both commands also check the local sources and remapped JAR. Find the JAR in `build/libs`.

* `./gradlew build --offline` uses cached dependencies and local checks only.
* `./gradlew build -PlocalOnly` allows dependency downloads without requiring GitHub access.
* `./gradlew fabricProbe -PprobeLoader=0.20.1` runs the loader probe with a specific version.
* `runClient` does not trigger a workflow. GitHub-hosted CI never dispatches itself.

Sentinel checks the main branch on pushes, pull requests, manual runs and Mondays at 06:23 UTC.
It tests the same JAR on every numbered Loader release from 0.17.3 through the latest marked stable
for Minecraft 1.21.11.
When Fabric Meta lists a newer release candidate, the highest RC of the next version runs separately.
RC failures produce a warning. A failed release check blocks the build.

Each probe runs Fabric discovery and dependency resolution with Fabric API, then loads both entrypoint
classes against that Loader. It simulates the client environment without rendering or applying mixins.
See the sentinel-reports artifact for the version list and per-loader logs.
For a local subset use `./gradlew fabricProbe -PprobeLoader=0.17.3,0.18.4,0.20.1`.

## Credits and thanks

[ChatGPT / Codex](https://openai.com/codex/) helped build Aegis Sentinel and test Fabric Loader compatibility.

Original Aegis Beta project (it's also mine, but old) 


warwakei (me)


nx3n(nx33n)


Rich project (1.21.4 for beta, and 1.21.11 for current Neo)


Fabric developers


Cataclysm project (For 0.4.X - 0.5 - 0.5.2 is 1.21.11) - and also for our Cyphrone engine for 0.5.
