import za.co.neroland.gradle.nerolandNode

// A Fabric node (:fabric:<mc>). Everything shared - Loom (loom-remap on obfuscated lines), common/ source, Maven
// publishing, Neroland Core, Sentry, JEI/EMI, fabric.mod.json tokens, the access widener, runs, ecjCheck - is
// za.co.neroland.fabric; this file holds what NeroColonies does differently.
plugins {
    id("za.co.neroland.fabric")
}

val node = nerolandNode
val mc = node.mc

// JEI: 1.20.3 and 1.20.5 compile against the neighbouring line's API. Obfuscated lines use the common API only
// (jei_fabric_<mc>=false in gradle.properties); 1.20.5 has no runtime JEI.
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
val emi = node.prop("emi_file_fabric_$mc") != null
if (!emi) {
    sourceSets.main.get().java.exclude("**/compat/emi/**")
}
node.tokens["emi_entrypoint"] = if (emi) ",\n    \"emi\": [\"za.co.neroland.nerocolonies.compat.emi.NeroColoniesEmiPlugin\"]" else ""

// Optional siblings, compileOnly; never shipped or required.
dependencies {
    node.siblingCompileOnly("neroeconomy", rootProject.property("neroeconomy_version").toString())
}
// Nerospace: compat/nerospace and its services line only where nerospace_compat is on (-PwithNerospace runs it).
fun compatOn(flag: String): Boolean = (node.prop("${flag}_$mc") ?: node.prop(flag) ?: "true").trim() == "true"
if (compatOn("nerospace_compat") && compatOn("nerospace_compat_fabric")) {
    val nerospace = node.siblingNotation("nerospace", rootProject.property("nerospace_version").toString())
    dependencies {
        add(if (node.obfuscated) "modCompileOnly" else "compileOnly", nerospace)
        if (project.hasProperty("withNerospace")) {
            add(if (node.obfuscated) "modRuntimeOnly" else "runtimeOnly", nerospace)
        }
    }
} else {
    sourceSets.main.get().java.exclude("za/co/neroland/nerocolonies/compat/nerospace/**")
    sourceSets.main.get().resources.exclude("META-INF/services/za.co.neroland.nerocolonies.compat.NerospaceCompat")
}
