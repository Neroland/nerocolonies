import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import za.co.neroland.gradle.jsonMap

// Stonecutter controller: the root project's build script (Stonecutter repoints rootProject.buildFileName here).
// The shared node configuration (Java release per line, repositories, common/ processing and renames, resource
// overlays, legacy datapack rewrites, Eclipse projects, syncModels/genAssets) is za.co.neroland.controller; this
// file holds what NeroColonies does differently.
plugins {
    id("za.co.neroland.controller")
}

// The version checked out in the IDE / used by a plain `build`. Switch with the generated
// `stonecutterSwitchTo<v>` tasks (or the IDE button). A string LITERAL: Stonecutter rewrites it in place on switch.
stonecutter active "26.4.1"

neroland {
    dependsOnCore = true
    // Optional siblings (compileOnly): mavenLocal() or their GitHub Packages repositories.
    sibling("neroeconomy")
    sibling("nerospace")
    // NeoForge mods.toml uses `mandatory` below 1.20.5.
    legacyDependencyBelow = "1.20.5"
    forgeJarJarMetadataSplit = false
    fabricLegacyAccessWidener = { "legacy.accesswidener" }
    legacyLootMatchTool = false
    // The recipe-unlock advancements are rewritten in processResources below (compact JSON), not here.
    legacyRecipes { unlocks = false }
    // gen_textures.py only: the block and item models are hand-written.
    genAssetsScripts = listOf("tools/gen_textures.py")

    // Mechanical renames for older lines, applied after Neroland Core's baseline.
    rename("1.20.5", """\bItemStack\.isSameItemSameComponents\(""", "ItemStack.isSameItemSameTags(")
    rename("1.20.5", """stack\.getComponentsPatch\(\)\.isEmpty\(\)""", "!stack.hasTag()")
    rename("1.20.5", """\.setTame\(true, false\)""", ".setTame(true)")
    rename("1.20.5", """rows\.removeFirst\(\)""", "rows.remove(0)")
    rename("1.20.5", """\.eyeHeight\(1\.62F\)""", "")
    rename("1.20.5", """(\brenderNameTag\([^;]*?buffers, (?:int )?light), (?:float )?partialTick\)""", "\$1)")
    rename("1.20.5", """(ValueInput|ValueOutput)\.of\(tag, this\.registryAccess\(\)\)""", "\$1.of(tag, null)")
    rename("1.20.5", """inventory\.createTag\(this\.registryAccess\(\)\)""", "inventory.createTag()")
    rename("1.20.5", """(inventory\.fromTag\(input\.tag\(\)\.getList\("Inventory", net\.minecraft\.nbt\.Tag\.TAG_COMPOUND\)), this\.registryAccess\(\)\)""", "\$1)")
    rename("1.20.3", """\bBlocks\.SHORT_GRASS\b""", "Blocks.GRASS")
    rename("1.20.5", """void saveAdditional\(((?:net\.minecraft\.nbt\.)?CompoundTag \w+), (?:net\.minecraft\.core\.)?HolderLookup\.Provider registries\)""", "void saveAdditional(\$1)")
    rename("1.20.5", """protected void loadAdditional\(((?:net\.minecraft\.nbt\.)?CompoundTag \w+), (?:net\.minecraft\.core\.)?HolderLookup\.Provider registries\)""", "public void load(\$1)")
    rename("1.20.5", """super\.saveAdditional\((\w+), registries\)""", "super.saveAdditional(\$1)")
    rename("1.20.5", """super\.loadAdditional\((\w+), registries\)""", "super.load(\$1)")
    rename("1.20.5", """(ValueInput|ValueOutput)\.of\((\w+), registries\)""", "\$1.of(\$2, null)")
    rename("1.20.5", """CompoundTag getUpdateTag\(HolderLookup\.Provider registries\)""", "CompoundTag getUpdateTag()")
    rename("1.20.5", """super\.getUpdateTag\(registries\)""", "super.getUpdateTag()")
    rename("1.20.5", """saveCustomOnly\(registries\)""", "saveWithoutMetadata()")
    rename("1.20.5", """\bItemStack\.OPTIONAL_CODEC\b""", "ItemStack.CODEC")
    rename("1.20.5", """\bItem\.TooltipContext context\b""", "net.minecraft.world.level.Level context")
    rename("1.20.5", """\bprotected (BlockState rotate|BlockState mirror|RenderShape getRenderShape|BlockState updateShape|void onRemove|VoxelShape getShape|float getDestroyProgress|boolean useShapeForLightOcclusion|boolean hasAnalogOutputSignal|int getAnalogOutputSignal)\(""", "public \$1(")
    rename("1.20.5", """\bprotected (VoxelShape getCollisionShape|void tick)\((BlockState )""", "public \$1(\$2")
    rename("1.20.5", """protected boolean isPathfindable\(BlockState (\w+), PathComputationType (\w+)\)""", "public boolean isPathfindable(BlockState \$1, net.minecraft.world.level.BlockGetter pathLevel, BlockPos pathPos, PathComputationType \$2)")
    rename("1.20.5", """protected InteractionResult useWithoutItem\((BlockState state, Level level, BlockPos pos, Player player,)\s*BlockHitResult""", "public InteractionResult use(\$1 net.minecraft.world.InteractionHand hand, BlockHitResult")
    rename("1.20.5", """void defineSynchedData\(SynchedEntityData\.Builder builder\)""", "void defineSynchedData()")
    rename("1.20.5", """super\.defineSynchedData\(builder\);""", "super.defineSynchedData();")
    rename("1.20.5", """\bbuilder\.define\((DATA_\w+),""", "this.entityData.define(\$1,")
    rename("1.20.5", """\bMath\.clamp\(""", "net.minecraft.util.Mth.clamp(")
    rename("1.20.3", """\breturn super\.playerWillDestroy\(""", "super.playerWillDestroy(")
    rename("1.20.3", """\bBlockState playerWillDestroy\(""", "void playerWillDestroy(")
    rename("1.20.5", """\.lenientOptionalFieldOf\(("[^"]+"), ([A-Za-z_.]+)\)""", ".optionalFieldOf(\$1, \$2).orElse(\$2)")
    rename("1.20.5", """\.getOrThrow\(\)""", ".result().orElseThrow()")
    rename("1.21", """\bResourceLocation::parse\b""", "ResourceLocation::new")
    rename("1.21.4", """\bArmedEntityRenderState\b""", "LivingEntityRenderState")
    rename("26.1", """\.typeHolder\(\)""", ".getItemHolder()")
    rename("26.1", """\.entityTags\(\)""", ".getTags()")
    rename("26.1", """\bChunkPos\.pack\(""", "ChunkPos.asLong(")
    rename("26.1", """\bextractLabels\(""", "renderLabels(")
    rename("26.1", """\bextractor\.text\(""", "extractor.drawString(")
    rename("26.1", """\bg\.item\(""", "g.renderItem(")
    // 26.1 moved CameraRenderState into renderer.state.level.
    rename("26.1", """net\.minecraft\.client\.renderer\.state\.level\.CameraRenderState""", "net.minecraft.client.renderer.state.CameraRenderState")
    rename("1.21.11", """\bIdentifierArgument\b""", "ResourceLocationArgument")
    rename("1.21.11", """net\.minecraft\.world\.entity\.animal\.golem\.""", "net.minecraft.world.entity.animal.")
    rename("1.21.11", """net\.minecraft\.world\.entity\.monster\.zombie\.""", "net.minecraft.world.entity.monster.")
    rename("1.21.5", """net\.minecraft\.world\.entity\.animal\.wolf\.""", "net.minecraft.world.entity.animal.")
    rename("1.21.2", """\bEntitySpawnReason\b""", "MobSpawnType")
    rename("1.21.2", """\blevel\.getMinY\(\)""", "level.getMinBuildHeight()")
    rename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)::getValue\b""", "\$1::get")
    rename("1.21.2", """\.setId\(key\)""", "")
    rename("1.21.2", """\.useBlockDescriptionPrefix\(\)""", "")
    rename("1.21.5", """\.snapTo\(""", ".moveTo(")
}

// 1.20-1.20.4 (Java 17): recipe-unlock predicates in the pre-1.20.5 form, and the 1.20-1.20.2 grass block id.
subprojects {
    if (name in listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4")) {
        val projectName = name
        tasks.named<ProcessResources>("processResources") {
            val pr = this
            doLast {
                val jsonReader = JsonSlurper()
                project.fileTree(pr.destinationDir).matching {
                    include("data/nerocolonies/advancements/recipes/**/*.json")
                }.forEach { file ->
                    val advancement = jsonReader.parse(file)
                    jsonMap(jsonMap(advancement)["criteria"]).values.forEach { criterion ->
                        val c = jsonMap(criterion)
                        if (c["trigger"] == "minecraft:inventory_changed") {
                            (jsonMap(c["conditions"])["items"] as List<*>?)?.forEach { p ->
                                val predicate = jsonMap(p)
                                if (predicate["items"] is String) {
                                    val item = predicate.remove("items") as String
                                    if (item.startsWith("#")) {
                                        predicate["tag"] = item.substring(1)
                                    } else {
                                        predicate["items"] = listOf(item)
                                    }
                                }
                            }
                        }
                    }
                    file.writeText(JsonOutput.toJson(advancement), Charsets.UTF_8)
                }
                if (projectName in listOf("1.20", "1.20.1", "1.20.2")) {
                    val tag = File(pr.destinationDir, "data/nerocolonies/tags/blocks/clearable_vegetation.json")
                    tag.writeText(tag.readText(Charsets.UTF_8).replace("\"minecraft:short_grass\"", "\"minecraft:grass\""), Charsets.UTF_8)
                }
            }
        }
    }
}
