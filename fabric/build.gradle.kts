import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import za.co.neroland.gradle.nerolandNode

// A Fabric node (:fabric:<mc>). Everything shared - Loom (loom-remap on obfuscated lines), common/ source, Maven
// publishing, Neroland Core, Sentry, JEI/EMI, fabric.mod.json tokens, the access widener, runs, ecjCheck - is
// za.co.neroland.fabric; this file holds what NeroColonies does differently.
plugins {
    id("za.co.neroland.fabric")
}

val node = nerolandNode
val mc = node.mc

// JEI: 1.20.3 and 1.20.5 compile against the neighbouring line's API. Which Fabric JEI artifacts an obfuscated line
// uses comes from neroland-gradle; 1.20.5 has no runtime JEI.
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

// ------------------------------------------------------------------------------------------------------------
// Gallery capture (DEV ONLY, LOCAL ONLY, Fabric 26.4.1 cell only). A Fabric client game test in its own `gametest`
// source set (fabric/src/gametest) opens the game, builds the gallery scene and writes 1920x1080 PNGs to art/gallery/.
//   ./gradlew :fabric:26.4.1:captureGallery        (see art/gallery/README.md)
// It opens a game window, so it is opt-in: nothing here is a dependency of build/check/assemble/publish, and the
// gametest source set is never packed into `jar`.
// ------------------------------------------------------------------------------------------------------------
if (nerolandNode.mc == "26.4.1") {
    val galleryBranchDir = project.parent!!.projectDir
    val withCarriers = project.hasProperty("withCarriers")
    // checkJobs: a folder with the Fabric 26.4.1 jars of the mods whose buildings give Nerans a job.
    val jobMods = node.prop("jobMods")
    (project.extensions.getByName("fabricApi") as FabricApiExtension).configureTests {
        createSourceSet.set(true)
        modId.set("nerocolonies_gallery")
        enableGameTests.set(false)
        enableClientGameTests.set(true)
        eula.set(true)
        clearRunDirectory.set(false) // never let Loom delete a run dir; this one is runs/gallery (ignored)
    }
    sourceSets.maybeCreate("gametest").apply {
        java.setSrcDirs(listOf("$galleryBranchDir/src/gametest/java"))
        if (withCarriers) {
            java.srcDir("$galleryBranchDir/src/gametestCarriers/java")
        }
        resources.setSrcDirs(listOf("$galleryBranchDir/src/gametest/resources"))
        if (jobMods != null) {
            resources.srcDir("$galleryBranchDir/src/gametestJobs/resources")
        }
    }
    if (jobMods != null) {
        dependencies { add("gametestRuntimeOnly", rootProject.fileTree(jobMods) { include("*.jar") }) }
    }
    // checkCarriers trades through the sibling mods' own carriers, so it alone compiles against them and runs them.
    if (withCarriers) {
        dependencies {
            listOf("nerologistics", "neroships", "nerospace").forEach { id ->
                val sibling = node.siblingNotation(id, rootProject.property("${id}_version").toString())
                add("gametestCompileOnly", sibling)
                add("gametestRuntimeOnly", sibling)
            }
        }
    }
    val galleryRunDir = "runs/gallery"
    extensions.getByType<LoomGradleExtensionAPI>().runs.matching { it.name == "clientGameTest" }.configureEach {
        runDir(galleryRunDir)
        property("neroland.gallery.outDir", rootProject.file("art/gallery").absolutePath)
    }
    // Capture runs must not report to Sentry: seed the run dir's mod configs with telemetry off.
    val prepareGalleryRun = tasks.register("prepareGalleryRun") {
        doLast {
            val cfgDir = file("$galleryRunDir/config")
            cfgDir.mkdirs()
            listOf("nerocolonies", "nerolandcore", "nerologistics", "neroships", "nerospace", "neronotes", "neromaps",
                    "neroarcade", "neroevents", "nerofactions", "nerotrophies", "nerocompanion").forEach { id ->
                val f = File(cfgDir, "$id.properties")
                var text = if (f.exists()) f.readText(Charsets.UTF_8) else ""
                text = if (text.contains("telemetryEnabled="))
                    text.replace(Regex("""(?m)^telemetryEnabled=.*$"""), "telemetryEnabled=false")
                else
                    text + "telemetryEnabled=false\n"
                f.writeText(text, Charsets.UTF_8)
            }
            // OpenGL for the capture: the Vulkan backend loses the device on some drivers when a screen opens.
            val options = file("$galleryRunDir/options.txt")
            val backend = "preferredGraphicsBackend:\"opengl\""
            val lines = if (options.exists()) options.readLines(Charsets.UTF_8) else emptyList()
            options.writeText((lines.filterNot { it.startsWith("preferredGraphicsBackend:") } + backend)
                .joinToString("\n", postfix = "\n"), Charsets.UTF_8)
        }
    }
    tasks.matching { it.name == "runClientGameTest" }.configureEach { dependsOn(prepareGalleryRun) }
    tasks.register("captureGallery") {
        group = "gallery"
        description = "Opens the game (Fabric 26.4.1) and captures the gallery images into art/gallery/. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val captureGalleryPath = "${project.path}:captureGallery"
    gradle.taskGraph.whenReady {
        if (hasTask(captureGalleryPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.gallery.capture", "true")
            }
        }
    }

    // The Nero Mods Demo exhibit, through the real world list, picker and demo world; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:captureDemo          (shots go to build/demo-capture/, listed in demo_shots.json)
    val demoOutDir = layout.buildDirectory.dir("demo-capture")
    tasks.register("captureDemo") {
        group = "gallery"
        description = "Opens the game (Fabric 26.4.1), builds the Nero Mods Demo world and screenshots it. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val captureDemoPath = "${project.path}:captureDemo"
    gradle.taskGraph.whenReady {
        if (hasTask(captureDemoPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.demo.capture", "true")
                systemProperty("neroland.demo.outDir", demoOutDir.get().asFile.absolutePath)
            }
        }
    }

    // Trade between two real colonies, start to finish; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkTrade           (pictures go to build/trade-check/)
    val tradeOutDir = layout.buildDirectory.dir("trade-check")
    tasks.register("checkTrade") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and trades between two colonies. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkTradePath = "${project.path}:checkTrade"
    gradle.taskGraph.whenReady {
        if (hasTask(checkTradePath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.trade.check", "true")
                systemProperty("neroland.trade.outDir", tradeOutDir.get().asFile.absolutePath)
            }
        }
    }

    // Orders in a real colony, from the board to the counter; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkOrders          (pictures go to build/order-check/)
    val orderOutDir = layout.buildDirectory.dir("order-check")
    tasks.register("checkOrders") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and lets a colony work through orders. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkOrdersPath = "${project.path}:checkOrders"
    gradle.taskGraph.whenReady {
        if (hasTask(checkOrdersPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.order.check", "true")
                systemProperty("neroland.order.outDir", orderOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A player's own design, from the marked house to the third time it stands; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkDesigns         (pictures go to build/design-check/)
    val designOutDir = layout.buildDirectory.dir("design-check")
    tasks.register("checkDesigns") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony build a player's own design. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkDesignsPath = "${project.path}:checkDesigns"
    gradle.taskGraph.whenReady {
        if (hasTask(checkDesignsPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.design.check", "true")
                systemProperty("neroland.design.outDir", designOutDir.get().asFile.absolutePath)
            }
        }
    }

    // The Deep Mine with real Miners, from the shaft to the lid on it; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkMine            (pictures go to build/mine-check/)
    val mineOutDir = layout.buildDirectory.dir("mine-check")
    tasks.register("checkMine") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony dig a Deep Mine. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkMinePath = "${project.path}:checkMine"
    gradle.taskGraph.whenReady {
        if (hasTask(checkMinePath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.mine.check", "true")
                systemProperty("neroland.mine.outDir", mineOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A school day with real Nerans, up to a master's signed tool; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkSchool            (pictures go to build/school-check/)
    val schoolOutDir = layout.buildDirectory.dir("school-check")
    tasks.register("checkSchool") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony hold school. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkSchoolPath = "${project.path}:checkSchool"
    gradle.taskGraph.whenReady {
        if (hasTask(checkSchoolPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.school.check", "true")
                systemProperty("neroland.school.outDir", schoolOutDir.get().asFile.absolutePath)
            }
        }
    }

    // An Inn with real visitors, from their arrival to one who moves in; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkInn            (pictures go to build/inn-check/)
    val innOutDir = layout.buildDirectory.dir("inn-check")
    tasks.register("checkInn") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony take visitors in. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkInnPath = "${project.path}:checkInn"
    gradle.taskGraph.whenReady {
        if (hasTask(checkInnPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.inn.check", "true")
                systemProperty("neroland.inn.outDir", innOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A tour round a colony behind a real guide; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkTour              (pictures go to build/tour-check/)
    val tourOutDir = layout.buildDirectory.dir("tour-check")
    tasks.register("checkTour") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and takes a tour round a colony. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkTourPath = "${project.path}:checkTour"
    gradle.taskGraph.whenReady {
        if (hasTask(checkTourPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.tour.check", "true")
                systemProperty("neroland.tour.outDir", tourOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A player's own machines under the Machine Tag; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkMachines        (pictures go to build/machines-check/)
    val machinesOutDir = layout.buildDirectory.dir("machines-check")
    tasks.register("checkMachines") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony look after a player's furnaces. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkMachinesPath = "${project.path}:checkMachines"
    gradle.taskGraph.whenReady {
        if (hasTask(checkMachinesPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.machines.check", "true")
                systemProperty("neroland.machines.outDir", machinesOutDir.get().asFile.absolutePath)
            }
        }
    }

    // The jobs of mod buildings, with the mods they come from in one game; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkJobs -PjobMods=<folder with their Fabric 26.4.1 jars>   (build/jobs-check/)
    val jobsOutDir = layout.buildDirectory.dir("jobs-check")
    tasks.register("checkJobs") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has Nerans do every building job. Needs -PjobMods. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkJobsPath = "${project.path}:checkJobs"
    gradle.taskGraph.whenReady {
        if (hasTask(checkJobsPath)) {
            check(jobMods != null) { "checkJobs needs -PjobMods=<folder with the jars>" }
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.jobs.check", "true")
                systemProperty("neroland.jobs.outDir", jobsOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A colony with streets, a bridge, stairs, handcarts and a tram; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkStreets          (pictures go to build/streets-check/)
    val streetsOutDir = layout.buildDirectory.dir("streets-check")
    tasks.register("checkStreets") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony build streets, a bridge and a tram. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkStreetsPath = "${project.path}:checkStreets"
    gradle.taskGraph.whenReady {
        if (hasTask(checkStreetsPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.streets.check", "true")
                systemProperty("neroland.streets.outDir", streetsOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A colony on a hill and one below a cliff; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkHeights          (pictures go to build/heights-check/)
    val heightsOutDir = layout.buildDirectory.dir("heights-check")
    tasks.register("checkHeights") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has colonies build down a hill and up a cliff. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkHeightsPath = "${project.path}:checkHeights"
    gradle.taskGraph.whenReady {
        if (hasTask(checkHeightsPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.heights.check", "true")
                systemProperty("neroland.heights.outDir", heightsOutDir.get().asFile.absolutePath)
            }
        }
    }

    // The Colony Beacon at every stage, its lights and the claim border; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkBeacon          (pictures go to build/beacon-check/)
    val beaconOutDir = layout.buildDirectory.dir("beacon-check")
    tasks.register("checkBeacon") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a Colony Beacon grow, call for help and show its claim. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkBeaconPath = "${project.path}:checkBeacon"
    gradle.taskGraph.whenReady {
        if (hasTask(checkBeaconPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.beacon.check", "true")
                systemProperty("neroland.beacon.outDir", beaconOutDir.get().asFile.absolutePath)
            }
        }
    }

    // A colony with walls, gates and an alarm bell; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:checkWalls          (pictures go to build/walls-check/)
    val wallsOutDir = layout.buildDirectory.dir("walls-check")
    tasks.register("checkWalls") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and has a colony build a wall, shut its gates and ring the alarm. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkWallsPath = "${project.path}:checkWalls"
    gradle.taskGraph.whenReady {
        if (hasTask(checkWallsPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.walls.check", "true")
                systemProperty("neroland.walls.outDir", wallsOutDir.get().asFile.absolutePath)
            }
        }
    }

    // Trade by caravan, train, ship and rocket with NeroLogistics, NeroShips and Nerospace in one game.
    //   ./gradlew :fabric:26.4.1:checkCarriers -PwithCarriers   (-PcarrierTrips=ship,luna runs only those)
    tasks.register("checkCarriers") {
        group = "verification"
        description = "Opens the game (Fabric 26.4.1) and trades by every carrier mod. Needs -PwithCarriers. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val checkCarriersPath = "${project.path}:checkCarriers"
    gradle.taskGraph.whenReady {
        if (hasTask(checkCarriersPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.carriers.check", "true")
                systemProperty("neroland.carriers.trips", node.prop("carrierTrips") ?: "")
            }
        }
    }
}
