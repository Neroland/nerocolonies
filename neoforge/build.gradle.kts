import za.co.neroland.gradle.nerolandNode

// A NeoForge node (:neoforge:<mc>). Everything shared - ModDevGradle, common/ source, Maven publishing, Neroland
// Core, Sentry JarJar, JEI/EMI, unit tests, neoforge.mods.toml tokens, runs, ecjCheck - is za.co.neroland.neoforge;
// this file holds what NeroColonies does differently.
//
// 26.2 note: until NeoForge 26.2 is on the public Maven, self-build the 26.2.x branch
// (`./gradlew :neoforge:publishToMavenLocal`) and set neo_version_26.2 to the version it prints.
plugins {
    id("za.co.neroland.neoforge")
}

val node = nerolandNode
val mc = node.mc

// JEI: no NeoForge JEI before 1.20.4; 1.20.5 compiles against the 1.20.6 API (no runtime JEI there).
val jeiMc = if (mc == "1.20.5") "1.20.6" else mc
val jeiVersion = if (node.eval("<1.20.4")) null else node.prop("jei_version_$jeiMc")
if (node.eval("<1.20.4")) {
    listOf("compileOnly", "runtimeOnly").forEach { c ->
        configurations.getByName(c).dependencies.removeIf { it.group == "mezz.jei" }
    }
}
if (jeiVersion != null && jeiMc != mc) {
    dependencies {
        compileOnly("mezz.jei:jei-$jeiMc-common-api:$jeiVersion")
        compileOnly("mezz.jei:jei-$jeiMc-neoforge-api:$jeiVersion")
    }
}
if (jeiVersion == null) {
    sourceSets.main.get().java.exclude("**/compat/jei/**")
}
if (node.prop("emi_file_neoforge_$mc") == null) {
    sourceSets.main.get().java.exclude("**/compat/emi/**")
}

// Optional siblings, compileOnly; never shipped or required.
dependencies {
    node.siblingCompileOnly("neroeconomy", rootProject.property("neroeconomy_version").toString())
}
// Nerospace: compat/nerospace and its services line only where nerospace_compat is on (-PwithNerospace runs it).
fun compatOn(flag: String): Boolean = (node.prop("${flag}_$mc") ?: node.prop(flag) ?: "true").trim() == "true"
if (compatOn("nerospace_compat") && compatOn("nerospace_compat_neoforge")) {
    val nerospace = node.siblingNotation("nerospace", rootProject.property("nerospace_version").toString())
    dependencies {
        compileOnly(nerospace)
        if (project.hasProperty("withNerospace")) {
            runtimeOnly(nerospace)
        }
    }
} else {
    sourceSets.main.get().java.exclude("za/co/neroland/nerocolonies/compat/nerospace/**")
    sourceSets.main.get().resources.exclude("META-INF/services/za.co.neroland.nerocolonies.compat.NerospaceCompat")
}

tasks.named<Test>("test") {
    // Minecraft 1.20.2's registries refuse to initialise without a game bootstrap, which these plain-JVM tests
    // do not run. The suites that build registry keys or blocks run on every other cell.
    if (mc == "1.20.2") {
        filter {
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ColonyCodecCompatTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ColonyPathsCodecTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ColonyWorkSitesCodecTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ModBuildingSupplyTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.PlotCodecCompatTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.WondersTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ColonyStorageCapacityTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.colony.ConstructionFaceBeaconTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.data.LenientCodecsTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.map.ColonyMapAlertsTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.map.ColonyMapLayersTest")
            excludeTestsMatching("za.co.neroland.nerocolonies.map.ColonyMapParityTest")
        }
    }
    // Minecraft's logging writes logs/latest.log into the working directory; keep it under build/.
    val runDir = layout.buildDirectory.dir("test-run").get().asFile
    workingDir = runDir
    doFirst { runDir.mkdirs() }
}
