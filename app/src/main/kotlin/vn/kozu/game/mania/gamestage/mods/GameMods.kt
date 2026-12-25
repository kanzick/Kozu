package vn.kozu.game.mania.gamestage.mods

enum class GameMod {
    HT,
    NF,
    DT,
    FL,
    HD,
}

class GameMods(enabled: Set<GameMod> = emptySet()) {
    val enabled: Set<GameMod> = java.util.Collections.unmodifiableSet(enabled.toSet())

    init {
        require(!(GameMod.HT in this.enabled && GameMod.DT in this.enabled)) {
            "HT and DT cannot be combined"
        }
        require(!(GameMod.HD in this.enabled && GameMod.FL in this.enabled)) {
            "HD and FL cannot be combined"
        }
    }

    val rate: Double
        get() =
            when {
                GameMod.HT in enabled -> 0.75
                GameMod.DT in enabled -> 1.5
                else -> 1.0
            }

    val scoreMultiplier: Double
        get() =
            (if (GameMod.NF in enabled) 0.5 else 1.0) *
                (if (GameMod.HT in enabled) 0.3 else 1.0) *
                (1.0 + 0.2 * listOf(GameMod.DT, GameMod.FL, GameMod.HD).count { it in enabled })

    val storageKey: String
        get() = GameMod.entries.filter { it in enabled }.joinToString("+")

    fun toggle(mod: GameMod): GameMods {
        val result = enabled.toMutableSet()
        if (!result.remove(mod)) {
            if (mod == GameMod.HT) result.remove(GameMod.DT)
            if (mod == GameMod.DT) result.remove(GameMod.HT)
            if (mod == GameMod.HD) result.remove(GameMod.FL)
            if (mod == GameMod.FL) result.remove(GameMod.HD)
            result.add(mod)
        }
        return GameMods(result.toSet())
    }
}
