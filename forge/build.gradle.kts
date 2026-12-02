import za.co.neroland.gradle.nerolandNode

// A MinecraftForge node (:forge:<mc>). Everything shared - ForgeGradle, JarJar, the legacy renamer, common/ source,
// Maven publishing, Neroland Core, Sentry, JEI/EMI, mods.toml tokens, runs, ecjCheck - is za.co.neroland.forge; this
// file holds what NeroColonies does differently.
plugins {
    id("za.co.neroland.forge")
}

val node = nerolandNode
val mc = node.mc

// JEI: 1.20.3 and 1.20.5 compile against the neighbouring line's common API.
val jeiMc = if (mc == "1.20.5") "1.20.6" else if (mc == "1.20.3") "1.20.4" else mc
val jeiVersion = node.prop("jei_version_$jeiMc")
if (jeiVersion != null && jeiMc != mc) {
    dependencies {
        compileOnly("mezz.jei:jei-$jeiMc-common-api:$jeiVersion")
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
if (compatOn("nerospace_compat") && compatOn("nerospace_compat_forge")) {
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
