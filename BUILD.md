# FantasyElements 1.2.0 (revision v3.0)

## Build

Needs JDK 21+, Maven 3.9+ and internet access (PaperMC, CodeMC, Maven Central).
From the folder that holds `pom.xml`:

    mvn -B clean package

The plugin jar is `target/FantasyElements-1.2.0.jar`. XSeries is shaded and relocated;
PacketEvents is `provided` (compile only) and never bundled.

The XSeries Maven coordinates are `com.github.cryptomorin:XSeries`.

## How the included jar was built

Maven repositories were unreachable where this was made, so the included jar was compiled with
`javac --release 21` against the Paper 1.21.4 and PacketEvents 2.7.0 API **sources**, and reuses the
relocated XSeries classes from your earlier 1.2.0 jar. It has **not been run on a server**.
Run the Maven build above for an official one.

## Flat zip

From the project folder, after building:

    cp target/FantasyElements-1.2.0.jar .
    zip -r ../FantasyElements-v3.0.zip pom.xml plugin.yml config.yml BUILD.md FantasyElements-1.2.0.jar src

This puts the files at the top of the zip, with no zip inside it.
`plugin.yml` and `config.yml` at the top are copies of the ones in `src/main/resources`,
which are what Maven packages.

## Install

1. Paper 1.21 or newer on Java 21+ (Paper is required; plain Spigot lacks APIs this uses).
2. Optional: PacketEvents, in a release that supports your server version.
   Without it, armor is hidden with ordinary Bukkit equipment updates.
3. Copy the jar into `plugins/`, replacing the old one.
4. Back up and delete `plugins/FantasyElements/config.yml` so the new defaults are written.
   An existing file is never overwritten, and the old one has a wind sound and a sand
   particle name that do not exist.

## Quick start

    /fskill role <player> speedrunner
    /fskill <player> true          (abilities are off by default)
    /fskill start 10s 5m

Everyone else is a Hunter. Minimum countdown 3s, minimum survive time 5s.

## Behavior worth knowing

- Players cannot walk during the countdown (`game.hold-players-during-countdown`).
- A Speedrunner who quits is not eliminated, but must be online at time 0 for the team to win.
- Transformed Speedrunners do not glow, so the disguise holds.
- Sneak + right-click with the Transform item cycles the fallback forms.
- If the last Speedrunner dies, the win screen's subtitle repeats who fell.

## Test checklist (2 accounts, then 3 for friendly fire)

1. Start a match; skill items arrive at GO. Stop it and start again at once.
2. Right-click each item while aiming at the air, and also try `/skill <name>` as a non-op.
3. Ice a Hunter who is jumping and sprinting: held 5s, then slowed.
4. Transform: check armor is hidden to the other player, then hit the disguise.
5. Kill a Hunter, then the Speedrunner: spectator, death title, reset to survival, empty inventory.
6. Quit during countdown, during a freeze and while transformed, then rejoin.
