# ![Logo](minesweeper_logo_32x32.png) Minesweeper

This is a CraftBukkit 1.5.2 protection plugin specifically oriented on protecting the server from NBT and GZIP bombs.

<div align="center" alt="Logo">
  <img alt="Mod logo." src="minesweeper_logo_128x128.png" width="128" />
</div>

<div align="center" alt="Badges">
  <a href="#" alt="CraftBukkit 1.5.2"><img src="https://img.shields.io/badge/craftbukkit-1.5.2-orange.svg?logo=data:image/gif;base64,R0lGODlhDgAOAPQAAAAAADU1NVFRUXJycsM+H8VAIctGJ8xGKNhTNJVsVaN7Y9yGOOOMP5WMVauCa7+Wfquia7+2fumSReqTRuLPWuTSXOrXYpaWlqioqKmpqcrKytjY2Ofn5////wAAAAAAACH5BAUAAAAALAEAAQAMAA0AAAVUICAGpGCKY6A4EOQ8Z9AkBFNVzPFEgRAsFIqtIjmUOCRKgcEgYXobDpIUsBgG0E0HoelKLliAQLvBmK8B0ZiMuYDT4g37gkaty264+iJ3X/QpVHohADs=" /></a>
  <a href="#" alt="Gradle 8.14"><img src="https://img.shields.io/badge/gradle-8.14-darkcyan.svg?logo=gradle" /></a>
</div>

## Building

The project normally uses Java 21 & Gradle 8.14, while the plugin is being built for Java 8 (1.8), as both they and Minecraft 1.5.2 work well with this exact version.

Put the original `craftbukkit-1.5.2-R1.0.jar` (CRC32: `47D810D5`) into the `libs/` directory, then run `:jar`.

## Installing

The plugin only works on Linux x86-64 & Windows x86/x86-64, as its dependency [jvm-attach](https://github.com/mageddo-projects/jvm-attach) provides native dynamic libraries for these. **The server will be stopped on launch if Minesweeper fails to install detours.**

To install Minesweeper, put the .jar file into the `plugins/` directory of your server. After the first launch, the `plugins/Minesweeper/config.yml` file will be created, which you may tweak to your needs (although normally you shouldn't).

## Protection

Minesweeper was initially built mostly against a specific crasher by BarsFeeD, which I had around for more than a decade at that point; it works by sending IntArray tags of enormous size. The protection was then expanded to nested tags (List & Compound), byte arrays, and specifically GZIP inflation. Although these were tested, keep in mind that I don't know which hacked clients abused these, or if any did at all. This way or another, these childish vulnerabilities are fixed too. Attackers will be kicked with a generic reason message (see plugin config), and the incident will be logged. No other punishment is applied.

What Minesweeper does **NOT** do (and you *must* do something about it if you are hosting a 1.5.2 server) is fixing any dupes or other server-affecting bugs, giving out automatic bans (of any kind), or providing anti-DDoS protection for handshake spam & similar attacks. This plugin is not a Swiss Army knife, but a single-function tool that does it better than nothing, as in vanilla 1.5.2. Treat it this way, not more.

# Notice

This plugin only works on CraftBukkit 1.5.2 and will never be ported to other versions with the current set of functionality (at least, by me).
