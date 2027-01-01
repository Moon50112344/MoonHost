package com.example.core.data

/**
 * Structured representation and lossless line-preserving codec for Minecraft server.properties.
 * Supports full Aternos-style controls including Cracked (online-mode=false), Seed, World Types, and Void preset.
 */
data class MinecraftServerProperties(
    val motd: String = "A MoonHost Minecraft Server",
    val maxPlayers: Int = 20,
    val serverPort: Int = 25565,
    val gamemode: String = "survival",
    val difficulty: String = "normal",
    val hardcore: Boolean = false,
    val forceGamemode: Boolean = false,
    val crackedAllowed: Boolean = false, // maps to online-mode = !crackedAllowed
    val whiteList: Boolean = false,
    val pvp: Boolean = true,
    val enableCommandBlock: Boolean = false,
    val allowFlight: Boolean = false,
    val spawnMonsters: Boolean = true,
    val spawnAnimals: Boolean = true,
    val spawnNpcs: Boolean = true,
    val allowNether: Boolean = true,
    val spawnProtection: Int = 16,
    val viewDistance: Int = 8,
    val simulationDistance: Int = 6,
    val resourcePack: String = "",
    val levelName: String = "world",
    val levelSeed: String = "",
    val levelType: String = "minecraft:normal", // or minecraft:flat, minecraft:large_biomes, minecraft:amplified, VOID
    val generatorSettings: String = "{}"
)

object ServerPropertiesCodec {
    const val WORLD_TYPE_NORMAL = "minecraft:normal"
    const val WORLD_TYPE_FLAT = "minecraft:flat"
    const val WORLD_TYPE_LARGE_BIOMES = "minecraft:large_biomes"
    const val WORLD_TYPE_AMPLIFIED = "minecraft:amplified"
    const val WORLD_TYPE_VOID = "VOID"

    const val VOID_GENERATOR_SETTINGS = """{"layers":[],"biome":"minecraft:the_void"}"""

    val GAMEMODES = listOf("survival", "creative", "adventure", "spectator")
    val DIFFICULTIES = listOf("peaceful", "easy", "normal", "hard")
    val WORLD_TYPES = listOf(
        WORLD_TYPE_NORMAL,
        WORLD_TYPE_FLAT,
        WORLD_TYPE_LARGE_BIOMES,
        WORLD_TYPE_AMPLIFIED,
        WORLD_TYPE_VOID
    )

    fun parse(raw: String): MinecraftServerProperties {
        val map = mutableMapOf<String, String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val key = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                map[key] = value
            }
        }
        val genSettings = map["generator-settings"].orEmpty().ifBlank { "{}" }
        val rawLevelType = map["level-type"].orEmpty().ifBlank { WORLD_TYPE_NORMAL }
        val effectiveType = if (
            rawLevelType.contains("flat", ignoreCase = true) &&
            genSettings.contains("the_void", ignoreCase = true)
        ) {
            WORLD_TYPE_VOID
        } else {
            rawLevelType
        }
        return MinecraftServerProperties(
            motd = map["motd"] ?: "A MoonHost Minecraft Server",
            maxPlayers = map["max-players"]?.toIntOrNull()?.coerceIn(1, 500) ?: 20,
            serverPort = map["server-port"]?.toIntOrNull()?.coerceIn(1024, 65535) ?: 25565,
            gamemode = map["gamemode"]?.lowercase()?.takeIf { it in GAMEMODES } ?: "survival",
            difficulty = map["difficulty"]?.lowercase()?.takeIf { it in DIFFICULTIES } ?: "normal",
            hardcore = map["hardcore"]?.equals("true", ignoreCase = true) ?: false,
            forceGamemode = map["force-gamemode"]?.equals("true", ignoreCase = true) ?: false,
            crackedAllowed = map["online-mode"]?.equals("false", ignoreCase = true) ?: false,
            whiteList = map["white-list"]?.equals("true", ignoreCase = true) ?: false,
            pvp = map["pvp"]?.equals("false", ignoreCase = true)?.not() ?: true,
            enableCommandBlock = map["enable-command-block"]?.equals("true", ignoreCase = true) ?: false,
            allowFlight = map["allow-flight"]?.equals("true", ignoreCase = true) ?: false,
            spawnMonsters = map["spawn-monsters"]?.equals("false", ignoreCase = true)?.not() ?: true,
            spawnAnimals = map["spawn-animals"]?.equals("false", ignoreCase = true)?.not() ?: true,
            spawnNpcs = map["spawn-npcs"]?.equals("false", ignoreCase = true)?.not() ?: true,
            allowNether = map["allow-nether"]?.equals("false", ignoreCase = true)?.not() ?: true,
            spawnProtection = map["spawn-protection"]?.toIntOrNull()?.coerceIn(0, 256) ?: 16,
            viewDistance = map["view-distance"]?.toIntOrNull()?.coerceIn(2, 32) ?: 8,
            simulationDistance = map["simulation-distance"]?.toIntOrNull()?.coerceIn(2, 32) ?: 6,
            resourcePack = map["resource-pack"].orEmpty(),
            levelName = map["level-name"].orEmpty().ifBlank { "world" },
            levelSeed = map["level-seed"].orEmpty(),
            levelType = effectiveType,
            generatorSettings = genSettings
        )
    }

    /**
     * Merges structured fields back into existing raw server.properties content,
     * preserving comments and any unknown custom keys.
     */
    fun apply(existingRaw: String, props: MinecraftServerProperties): String {
        val effectiveLevelType = if (props.levelType == WORLD_TYPE_VOID) WORLD_TYPE_FLAT else props.levelType
        val effectiveGenSettings = if (props.levelType == WORLD_TYPE_VOID) VOID_GENERATOR_SETTINGS else props.generatorSettings

        val updates = linkedMapOf(
            "motd" to props.motd.replace("\n", " ").replace("\r", ""),
            "max-players" to props.maxPlayers.coerceIn(1, 500).toString(),
            "server-port" to props.serverPort.coerceIn(1024, 65535).toString(),
            "gamemode" to props.gamemode,
            "difficulty" to props.difficulty,
            "hardcore" to props.hardcore.toString(),
            "force-gamemode" to props.forceGamemode.toString(),
            "online-mode" to (!props.crackedAllowed).toString(),
            "white-list" to props.whiteList.toString(),
            "pvp" to props.pvp.toString(),
            "enable-command-block" to props.enableCommandBlock.toString(),
            "allow-flight" to props.allowFlight.toString(),
            "spawn-monsters" to props.spawnMonsters.toString(),
            "spawn-animals" to props.spawnAnimals.toString(),
            "spawn-npcs" to props.spawnNpcs.toString(),
            "allow-nether" to props.allowNether.toString(),
            "spawn-protection" to props.spawnProtection.coerceIn(0, 256).toString(),
            "view-distance" to props.viewDistance.coerceIn(2, 32).toString(),
            "simulation-distance" to props.simulationDistance.coerceIn(2, 32).toString(),
            "resource-pack" to props.resourcePack.trim(),
            "level-name" to props.levelName.trim().ifBlank { "world" },
            "level-seed" to props.levelSeed.trim(),
            "level-type" to effectiveLevelType,
            "generator-settings" to effectiveGenSettings
        )

        val remaining = updates.toMutableMap()
        val outLines = mutableListOf<String>()

        if (existingRaw.isNotBlank()) {
            existingRaw.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    outLines.add(line)
                    return@forEach
                }
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val key = trimmed.substring(0, eq).trim()
                    val replacement = remaining.remove(key)
                    if (replacement != null) {
                        outLines.add("$key=$replacement")
                    } else {
                        outLines.add(line)
                    }
                } else {
                    outLines.add(line)
                }
            }
        } else {
            outLines.add("# Minecraft server properties managed by MoonHost")
        }

        remaining.forEach { (k, v) ->
            outLines.add("$k=$v")
        }
        return outLines.joinToString("\n").trimEnd() + "\n"
    }
}
