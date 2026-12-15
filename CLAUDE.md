# Ban Chat

## Versions

Every build handed to the user gets a new version number, always. Two different builds must never share a number. Bump `version` in `build.gradle`, `src/main/resources/fabric.mod.json` and the README (title and jar name) before building, even for a one-line fix.

## Build

`~/.gradle/gradle.properties` points `org.gradle.java.home` at a JDK that no longer exists; pass a valid one:
`./gradlew build -Dorg.gradle.java.home=/nix/store/a50pz8nryi04kiz32hs35rx0zhfryqif-openjdk-25.0.5.0.3+1`

## Handing over a build

Put the finished jar into `~/Downloads` and nowhere else. Do not copy it into the game's `mods` folder (`~/.local/share/PrismLauncher/instances/PepeLite/minecraft/mods`): the user installs it, often through Hotwire. Swapping a jar there while Minecraft runs crashes the mod ("ZipFile invalid LOC header") and breaks Hotwire's live update.
