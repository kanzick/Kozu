package vn.kozu.game.mania.gamestage.mods

enum class GameModCategory { EASY, HARD }

enum class GameMod(val category: GameModCategory) {
    HT(GameModCategory.EASY),
    NF(GameModCategory.EASY),
    DT(GameModCategory.HARD),
    FL(GameModCategory.HARD),
    HD(GameModCategory.HARD);

    val conflicts: Set<GameMod>
        get() = when (this) {
            HT -> setOf(DT)
            DT -> setOf(HT)
            FL -> setOf(HD)
            HD -> setOf(FL)
            NF -> emptySet()
        }
}

class GameMods(enabled: Set<GameMod> = emptySet()) {
    val enabled: Set<GameMod> = java.util.Collections.unmodifiableSet(enabled.toSet())

    init {
        for (mod in this.enabled) {
            require(mod.conflicts.none { it in this.enabled }) {
                "$mod conflicts with ${mod.conflicts.intersect(this.enabled)}"
            }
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
                (if (GameMod.HT in enabled) 0.3 else 1.0)

    val storageKey: String
        get() = GameMod.entries.filter { it in enabled }.joinToString("+")

    fun toggle(mod: GameMod): GameMods {
        val result = enabled.toMutableSet()
        if (!result.remove(mod)) {
            result.removeAll(mod.conflicts)
            result.add(mod)
        }
        return GameMods(result.toSet())
    }

    companion object {
        const val MULTIPLIER_VERSION = 3

        fun fromStorageKey(key: String): GameMods {
            if (key.isEmpty()) return GameMods()
            val names = key.split('+')
            require(names.distinct().size == names.size) { "Duplicate mod in storage key" }
            val mods = GameMods(names.map { GameMod.valueOf(it) }.toSet())
            require(mods.storageKey == key) { "Non-canonical mod storage key" }
            return mods
        }
    }
}
