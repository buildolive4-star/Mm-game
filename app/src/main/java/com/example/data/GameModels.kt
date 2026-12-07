package com.example.data

enum class GraphicsQuality(
    val label: String,
    val drawDistanceMeters: Float,
    val animPauseDistanceMeters: Float,
    val grassDensityMultiplier: Float,
    val pixelScale: Float
) {
    LOW("Low", 85f, 45f, 0.45f, 0.75f),
    MEDIUM("Medium", 118f, 65f, 0.75f, 0.90f),
    HIGH("High", 155f, 75f, 1.0f, 1.0f)
}

enum class MissionTaskId {
    EXPLORE_SQUARE,
    LOCATE_ASHRAM,
    SPEAK_RISHI_VEDANT,
    COLLECT_SCROLL_01,
    RING_TEMPLE_BELL
}

data class MissionTask(
    val id: MissionTaskId,
    val title: String,
    val hint: String,
    val xpReward: Int,
    val completed: Boolean = false
)

enum class InteractableType {
    NPC_RISHI_VEDANT,
    NPC_MAHARAJ_RUDRASEN,
    NPC_CHANDRAPAL,
    NPC_VILLAGE_GUARD,
    KNOWLEDGE_SCROLL_01,
    TEMPLE_BELL,
    NORTH_EXIT_GATE
}

data class InteractablePrompt(
    val type: InteractableType,
    val title: String,
    val actionLabel: String
)

data class NpcDialogue(
    val npcName: String,
    val roleTitle: String,
    val lines: List<String>,
    val isRishiVedant: Boolean = false
)

data class KnowledgeEntry(
    val id: String,
    val scientificName: String,
    val commonNames: String,
    val family: String,
    val sanskritName: String,
    val summary: String,
    val morphology: String,
    val historicalNote: String,
    val activePrinciples: String,
    val safetyNote: String,
    val unlocked: Boolean
)

data class InventoryItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val description: String,
    val quantity: Int
)

data class VillageLandmark(
    val id: String,
    val name: String,
    val worldX: Float,
    val worldZ: Float,
    val category: String
)

data class HudSnapshot(
    val playerX: Float = 0f,
    val playerY: Float = 0.2f,
    val playerZ: Float = 50f,
    val playerYawRad: Float = 0f,
    val speedMps: Float = 0f,
    val isGrounded: Boolean = true,
    val cowX: Float = -14f,
    val cowZ: Float = 18f,
    val fps: Int = 60,
    val nearbyInteractable: InteractablePrompt? = null,
    val enteredSquare: Boolean = false,
    val reachedAshram: Boolean = false
)

data class PlayerProgressState(
    val xp: Int = 0,
    val health: Int = 100,
    val maxHealth: Int = 100,
    val exploredSquare: Boolean = false,
    val locatedAshram: Boolean = false,
    val spokeRishiVedant: Boolean = false,
    val collectedScroll01: Boolean = false,
    val rangTempleBell: Boolean = false,
    val missionBonusAwarded: Boolean = false,
    val savedX: Float = 0f,
    val savedZ: Float = 50f
) {
    val level: Int get() = 1 + (xp / 120)
    val xpIntoLevel: Int get() = xp % 120
    val xpPerLevel: Int get() = 120
    val completedCount: Int
        get() = listOf(
            exploredSquare,
            locatedAshram,
            spokeRishiVedant,
            collectedScroll01,
            rangTempleBell
        ).count { it }
    val isMission01Complete: Boolean get() = completedCount == 5
}

object MateriaMedicaCatalog {
    val defaultTasks = listOf(
        MissionTask(
            id = MissionTaskId.EXPLORE_SQUARE,
            title = "Explore Village Square",
            hint = "Walk north along the sandstone road to the central Mandapa Square (0, 0).",
            xpReward = 40
        ),
        MissionTask(
            id = MissionTaskId.LOCATE_ASHRAM,
            title = "Locate Rishi Vedant's Ashram",
            hint = "Head West (-28, -14) toward the serene ashram near the grazing cow.",
            xpReward = 50
        ),
        MissionTask(
            id = MissionTaskId.SPEAK_RISHI_VEDANT,
            title = "Speak with Rishi Vedant",
            hint = "Approach Rishi Vedant (-23, -10) and tap INTERACT to receive guidance.",
            xpReward = 60
        ),
        MissionTask(
            id = MissionTaskId.COLLECT_SCROLL_01,
            title = "Collect Knowledge Scroll #01",
            hint = "Visit the Knowledge House in North-East (24, -24) and open the Crystal Case.",
            xpReward = 100
        ),
        MissionTask(
            id = MissionTaskId.RING_TEMPLE_BELL,
            title = "Ring Ancient Temple Bell",
            hint = "Journey North (0, -44) beside the Sacred Kund pond and ring the Temple Bell.",
            xpReward = 100
        )
    )

    val landmarks = listOf(
        VillageLandmark("south_gate", "Main Village Gate", 0f, 58f, "Gate"),
        VillageLandmark("square", "Mandapa Square & Crystal Relic", 0f, 0f, "Landmark"),
        VillageLandmark("ashram", "Rishi Vedant Ashram", -28f, -14f, "Sanctuary"),
        VillageLandmark("market", "Village Market", 30f, 8f, "Commerce"),
        VillageLandmark("knowledge", "Knowledge House & Scroll #01", 24f, -24f, "Archive"),
        VillageLandmark("temple", "Ancient Temple & Sacred Kund", 0f, -44f, "Temple"),
        VillageLandmark("north_exit", "Zone 02 Mystery Forest Gate", 0f, -68f, "Portal")
    )

    val aconitumEntry = KnowledgeEntry(
        id = "aconitum_napellus",
        scientificName = "Aconitum napellus L.",
        commonNames = "Monkshood • Wolfsbane • Aconite • Vatsanabha",
        family = "Ranunculaceae (Buttercup Family)",
        sanskritName = "वत्सनाभ (Vatsanabha — 'Calf's Navel')",
        summary = "A perennial mountain herb prized across classical European Materia Medica and ancient Ayurveda (after traditional Shodhana purification) for sudden-onset fever, neuralgia, and acute shock states.",
        morphology = "Tall erect stem (0.6–1.5 m) with deeply palmately 5-to-7-lobed dark green leaves and a dense terminal raceme of deep blue-violet helmet-shaped (galea) flowers above fusiform tuberous roots.",
        historicalNote = "Used in classical botanical compendia since Dioscorides and standardized in Samuel Hahnemann's 1805 Materia Medica Pura for acute restlessness, dry heat, and storm-chill onset.",
        activePrinciples = "Diterpenoid alkaloids (chiefly aconitine, mesaconitine, hypaconitine) concentrated in the root tubers.",
        safetyNote = "Educational Reference Only: Raw Aconitum alkaloids are highly cardiotoxic and neurotoxic; never ingest raw plant material.",
        unlocked = false
    )

    fun getDialogue(type: InteractableType, progress: PlayerProgressState): NpcDialogue {
        return when (type) {
            InteractableType.NPC_RISHI_VEDANT -> NpcDialogue(
                npcName = "Rishi Vedant",
                roleTitle = "Elder Preceptor of Materia Medica",
                lines = listOf(
                    "Blessings, Aryaveer. You have arrived at the Ancient Village at the dawn of your botanical awakening.",
                    "Seek the First Knowledge Scroll resting inside the optical crystal case at the Knowledge House to the North-East (24, -24).",
                    "There you will study Aconitum napellus — the blue-violet Monkshood. Afterwards, purify your spirit by ringing the Ancient Temple Bell in the North (0, -44)."
                ),
                isRishiVedant = true
            )
            InteractableType.NPC_MAHARAJ_RUDRASEN -> NpcDialogue(
                npcName = "Maharaj Rudrasen",
                roleTitle = "Sovereign of the Ancient Realm",
                lines = listOf(
                    "Welcome, young scholar Aryaveer. The Crystal Relic in our Mandapa Square channels sunlight into living wisdom.",
                    "Our royal healers rely on true knowledge of mountain flora. Complete Rishi Vedant's five trials so the Northern Gate to the Mystery Forest may open to you."
                )
            )
            InteractableType.NPC_CHANDRAPAL -> NpcDialogue(
                npcName = "Chandrapal",
                roleTitle = "Village Spice & Herb Merchant",
                lines = listOf(
                    "Greetings, Aryaveer! My wooden carts carry saffron, sandstone incense, and dried roots from the foothills.",
                    "Look closely along the meadow borders—those violet-blue hooded blooms are wild Aconitum napellus. Admire their beauty, but handle knowledge with respect!"
                )
            )
            InteractableType.NPC_VILLAGE_GUARD -> {
                if (progress.isMission01Complete) {
                    NpcDialogue(
                        npcName = "Gate Sentinel",
                        roleTitle = "Guardian of Zone 02 Mystery Forest",
                        lines = listOf(
                            "The Ancient Temple Bell echoed across the valley, Aryaveer! You have mastered all five trials of Zone 01.",
                            "The seal on the Northern Gate is now unlocked. Step through whenever you are ready to enter the Mystery Forest!"
                        )
                    )
                } else {
                    NpcDialogue(
                        npcName = "Gate Sentinel",
                        roleTitle = "Guardian of Zone 02 Mystery Forest",
                        lines = listOf(
                            "Halt, traveler! Beyond this stone arch lies Zone 02: The Mystery Forest, where untamed botanical wonders dwell.",
                            "Complete all 5 tasks of Mission 01 (${progress.completedCount}/5 done) before I can unseal the Northern Exit Gate."
                        )
                    )
                }
            }
            else -> NpcDialogue("Ancient Inscription", "Village Lore", listOf("Explore the Ancient Village."))
        }
    }
}
