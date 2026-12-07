package com.example.engine.world

import com.example.data.InteractableType
import com.example.engine.glb.GlbAssetId
import com.example.engine.math.AabbCollider
import com.example.engine.math.CircleCollider
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class StaticPlacement(
    val assetId: GlbAssetId,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val uniformScaleMultiplier: Float = 1f,
    val isAnimatedProp: Boolean = false
)

data class NpcPlacement(
    val type: InteractableType,
    val name: String,
    val x: Float,
    val z: Float,
    val yawDeg: Float
)

object VillageWorldData {
    val staticPlacements: List<StaticPlacement>
    val aabbColliders: List<AabbCollider>
    val circleColliders: List<CircleCollider>
    val lanternPositions: List<Pair<Float, Float>>
    val aconitumPositions: List<Pair<Float, Float>>
    val pebblePositions: List<Pair<Float, Float>>

    val npcs = listOf(
        NpcPlacement(InteractableType.NPC_RISHI_VEDANT, "Rishi Vedant", -23f, -10f, 115f),
        NpcPlacement(InteractableType.NPC_MAHARAJ_RUDRASEN, "Maharaj Rudrasen", -10f, 20f, 45f),
        NpcPlacement(InteractableType.NPC_CHANDRAPAL, "Chandrapal", 24f, 8f, -95f),
        NpcPlacement(InteractableType.NPC_VILLAGE_GUARD, "Gate Sentinel", 4f, -64f, 180f)
    )

    // Closed loop waypoints around Village Square & South/East avenues for Cow + Hitched Hand Cart
    val cowLoopWaypoints = listOf(
        -14f to 28f,
        14f to 28f,
        16f to -12f,
        -14f to -14f
    )

    init {
        val list = mutableListOf<StaticPlacement>()
        val aabbs = mutableListOf<AabbCollider>()
        val circles = mutableListOf<CircleCollider>()

        // 1. Village Houses across neighborhoods (~11m - 12.2m world footprint scale)
        // Note: targetHeightMeters is ~7.8-8.6m, which scales typical house widths to ~11-12.2m!
        val houses = listOf(
            Triple(GlbAssetId.HOUSE_ADOBE, -30f to -20f, 25f),      // Rishi Vedant Ashram main hall
            Triple(GlbAssetId.HOUSE_ADOBE, -42f to 10f, 85f),       // West neighborhood
            Triple(GlbAssetId.HOUSE_MINKA, 28f to -28f, -135f),     // Knowledge House (NE)
            Triple(GlbAssetId.HOUSE_MINKA, -28f to -46f, 40f),      // NW sanctuary home
            Triple(GlbAssetId.HOUSE_MODERN, 36f to 10f, -90f),      // East Market Villa
            Triple(GlbAssetId.HOUSE_MODERN, 38f to -8f, -110f),     // East Quarter
            Triple(GlbAssetId.HOUSE_OLD, -22f to 36f, 15f),         // SW Old Quarter
            Triple(GlbAssetId.HOUSE_OLD, 22f to 34f, -20f),         // SE Old Quarter
            Triple(GlbAssetId.HOUSE_ABANDONED, -48f to 42f, 55f),     // Outer SW Ruined Cottage
            Triple(GlbAssetId.HOUSE_ABANDONED, 46f to -44f, -45f)   // Outer NE Ruined Cottage
        )
        for ((asset, pos, yaw) in houses) {
            list.add(StaticPlacement(asset, pos.first, 0f, pos.second, yaw, uniformScaleMultiplier = 1.38f))
            aabbs.add(AabbCollider(pos.first - 5.2f, pos.first + 5.2f, pos.second - 5.2f, pos.second + 5.2f))
        }

        // 2. Fragmented Rock Boundary Wall along 150m x 150m perimeter (leaving North Exit Gate opening at x in [-5, 5], z = -72)
        val wallRng = Random(108)
        val wallStep = 9.2f
        var x = -68f
        while (x <= 68f) {
            // North wall (leave opening around x = -6..6 for Zone 02 Exit Gate)
            if (kotlin.math.abs(x) > 6.5f) {
                list.add(
                    StaticPlacement(
                        GlbAssetId.ROCK_WALL, x, 0f, -72.5f,
                        yawDeg = (wallRng.nextFloat() - 0.5f) * 14f,
                        uniformScaleMultiplier = 0.92f + wallRng.nextFloat() * 0.25f
                    )
                )
            }
            // South wall (leave opening around x = -5..5 for Main South Gate)
            if (kotlin.math.abs(x) > 5.8f) {
                list.add(
                    StaticPlacement(
                        GlbAssetId.ROCK_WALL, x, 0f, 72.5f,
                        yawDeg = 180f + (wallRng.nextFloat() - 0.5f) * 14f,
                        uniformScaleMultiplier = 0.92f + wallRng.nextFloat() * 0.25f
                    )
                )
            }
            x += wallStep
        }
        var z = -66f
        while (z <= 66f) {
            list.add(
                StaticPlacement(
                    GlbAssetId.ROCK_WALL, -72.5f, 0f, z,
                    yawDeg = 90f + (wallRng.nextFloat() - 0.5f) * 14f,
                    uniformScaleMultiplier = 0.92f + wallRng.nextFloat() * 0.25f
                )
            )
            list.add(
                StaticPlacement(
                    GlbAssetId.ROCK_WALL, 72.5f, 0f, z,
                    yawDeg = -90f + (wallRng.nextFloat() - 0.5f) * 14f,
                    uniformScaleMultiplier = 0.92f + wallRng.nextFloat() * 0.25f
                )
            )
            z += wallStep
        }

        // 3. Roadside Pictish Symbol Stones lining both sides of main sandstone roads
        val stoneZs = listOf(44f, 30f, 16f, -16f, -28f, -54f)
        for (sz in stoneZs) {
            list.add(StaticPlacement(GlbAssetId.PICTISH_STONE, -4.4f, 0f, sz, 75f, 0.95f))
            list.add(StaticPlacement(GlbAssetId.PICTISH_STONE, 4.4f, 0f, sz, -75f, 0.95f))
            circles.add(CircleCollider(-4.4f, sz, 0.7f))
            circles.add(CircleCollider(4.4f, sz, 0.7f))
        }

        // 4. Static Medieval Wooden Carts around Market, Ashram, and Square with colliders
        val carts = listOf(
            Triple(27f, 13f, -40f),
            Triple(29f, 3f, 35f),
            Triple(-24f, -19f, 120f),
            Triple(-11f, 8f, -25f)
        )
        for ((cx, cz, yaw) in carts) {
            list.add(StaticPlacement(GlbAssetId.MEDIEVAL_CART, cx, 0f, cz, yaw, 1.05f))
            circles.add(CircleCollider(cx, cz, 1.7f))
        }

        // 5. Peaceful grazing cow near Rishi Vedant's Ashram
        list.add(StaticPlacement(GlbAssetId.VILLAGE_COW, -32f, 0f, -8f, 62f, 1.0f, isAnimatedProp = true))
        circles.add(CircleCollider(-32f, -8f, 1.25f))

        // 6. Trees across neighborhoods (Aspen, Willow, Pink Leaves Wind Tree)
        val trees = listOf(
            Triple(GlbAssetId.TREE_WILLOW, -19f to -24f, 15f),
            Triple(GlbAssetId.TREE_WILLOW, -10f to -46f, 85f),
            Triple(GlbAssetId.TREE_WILLOW, 17f to -42f, -45f),
            Triple(GlbAssetId.TREE_PINK_WIND, -15f to -8f, 0f),
            Triple(GlbAssetId.TREE_PINK_WIND, 19f to -20f, 65f),
            Triple(GlbAssetId.TREE_PINK_WIND, 14f to 16f, -35f),
            Triple(GlbAssetId.TREE_PINK_WIND, -18f to 22f, 110f),
            Triple(GlbAssetId.TREE_ASPEN, -38f to -34f, 20f),
            Triple(GlbAssetId.TREE_ASPEN, 42f to -26f, 50f),
            Triple(GlbAssetId.TREE_ASPEN, 46f to 28f, -70f),
            Triple(GlbAssetId.TREE_ASPEN, -44f to 26f, 130f),
            Triple(GlbAssetId.TREE_ASPEN, -16f to 52f, 10f),
            Triple(GlbAssetId.TREE_ASPEN, 18f to 50f, -40f)
        )
        for ((asset, pos, yaw) in trees) {
            list.add(StaticPlacement(asset, pos.first, 0f, pos.second, yaw, 1.0f, isAnimatedProp = true))
            circles.add(CircleCollider(pos.first, pos.second, 0.95f))
        }

        // 7. Animated Yard Grass tufts scattered across meadows
        val grassRng = Random(77)
        for (i in 0 until 42) {
            val gx = (grassRng.nextFloat() - 0.5f) * 116f
            val gz = (grassRng.nextFloat() - 0.5f) * 116f
            if (kotlin.math.abs(gx) < 6.5f || sqrt(gx * gx + gz * gz) < 14f) continue
            val gy = TerrainAndPropsBuilder.terrainHeight(gx, gz)
            if (gy < -0.1f) continue
            list.add(
                StaticPlacement(
                    GlbAssetId.YARD_GRASS, gx, gy, gz,
                    yawDeg = grassRng.nextFloat() * 360f,
                    uniformScaleMultiplier = 0.85f + grassRng.nextFloat() * 0.5f,
                    isAnimatedProp = true
                )
            )
        }

        // Landmark colliders (Relic pedestal, Temple pillars, Knowledge Scroll pedestal)
        circles.add(CircleCollider(0f, 0f, 2.2f))
        circles.add(CircleCollider(24f, -24f, 1.2f))
        circles.add(CircleCollider(-3.6f, -40.4f, 0.7f))
        circles.add(CircleCollider(3.6f, -40.4f, 0.7f))
        circles.add(CircleCollider(-3.6f, -47.6f, 0.7f))
        circles.add(CircleCollider(3.6f, -47.6f, 0.7f))

        // Lantern posts along roads & square
        lanternPositions = listOf(
            -4.2f to 42f, 4.2f to 42f,
            -4.2f to 20f, 4.2f to 20f,
            -9.5f to 0f, 9.5f to 0f,
            -4.2f to -30f, 4.2f to -30f,
            21.5f to -22f, -21f to -11f
        )

        // Blue-violet Aconitum Napellus wildflower clusters
        val flowerList = mutableListOf<Pair<Float, Float>>()
        val fRng = Random(303)
        for (i in 0 until 32) {
            val fx = (fRng.nextFloat() - 0.5f) * 95f
            val fz = (fRng.nextFloat() - 0.5f) * 95f
            if (kotlin.math.abs(fx) < 5.2f || sqrt(fx * fx + fz * fz) < 13f) continue
            if (TerrainAndPropsBuilder.terrainHeight(fx, fz) < -0.1f) continue
            flowerList.add(fx to fz)
        }
        aconitumPositions = flowerList

        // River pebbles around Sacred Kund Pond (8.5, -45)
        val pebList = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until 14) {
            val a = (i.toFloat() / 14f) * 2f * PI.toFloat()
            val px = 8.5f + cos(a) * 6.9f
            val pz = -45.0f + sin(a) * 6.9f
            pebList.add(px to pz)
        }
        pebblePositions = pebList

        staticPlacements = list
        aabbColliders = aabbs
        circleColliders = circles
    }
}
