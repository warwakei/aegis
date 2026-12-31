# Aegis Neo

**Name:** Aegis  
**Codename:** Neo  
**Main branch version:** 0.6.5  
**Published builds:** [GitHub Releases](https://github.com/warwakei/aegis/releases)  
**Our discord:** [Click](https://discord.gg/CSjt38SxdZ)

## Minecraft Info

* **Game Version:** 1.21.11
* **Modloader:** Fabric
* **Dependencies:** Fabric API only

## Run the full pack

Download [the New Year pack](https://github.com/warwakei/aegis/releases/tag/v0.6.5-beta) and extract it. Install a 64-bit JDK 21. The first launch needs internet for Gradle, Minecraft and game assets.

* **Windows** — double-click `aegis-runclient.bat` in the root folder.
* **Linux and macOS** — run `cd source && sh gradlew runClient` from the root folder.

The pack includes Sodium, Lithium, FerriteCore and the other mods in [mods](mods). Gradle builds Aegis from source. Keep the release JAR out of this folder to avoid loading Aegis twice.

After a successful first launch, use `aegis-runclient.bat --offline` or `sh gradlew runClient --offline` with the same Gradle cache. This lets Gradle reuse cached dependencies. Online services still need a connection.

## Already have Fabric?

Use Minecraft 1.21.11, Fabric Loader 0.18.4 or newer and Fabric API. Drop **AegisNeo-0.6.5.jar** into your mods folder and remove older Aegis versions. No updater required. The standalone JAR leaves your mod selection up to you.

## Startup and graphics

Aegis opens maximized in windowed mode and requests focus where the desktop allows it. No custom splash or intro video. Use `.set variant interface 065e` for Aurora. The optional `065e_rt` interface requires Windows x64 and DXR support. See [Showcase](source/SHOWCASE.md).

## Build

From `source` run `./gradlew build` (Windows — `gradlew.bat build`). Find the JAR in `build/libs`.

## Credits

Original Aegis Beta project (it's also mine, but old) 


warwakei (me)


nx3n(nx33n)


Rich project (1.21.4 for beta, and 1.21.11 for current Neo)
