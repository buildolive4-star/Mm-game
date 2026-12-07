package com.example.engine.world

import com.example.engine.glb.GlbAssetId
import com.example.engine.glb.GpuMaterial
import com.example.engine.glb.GpuMesh
import com.example.engine.glb.GpuModel
import com.example.engine.glb.GpuUploader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class WorldBuiltProps(
    val terrainMesh: GpuMesh,
    val waterMesh: GpuMesh,
    val skyDomeMesh: GpuMesh,
    val crystalDomeMesh: GpuMesh,
    val crystalCaseMesh: GpuMesh,
    val crystalLanternGlassMesh: GpuMesh,
    val pedestalModel: GpuModel,
    val gateArchModel: GpuModel,
    val templeMandapaModel: GpuModel,
    val templeBellModel: GpuModel,
    val scrollModel: GpuModel,
    val lanternPostModel: GpuModel,
    val aconitumClusterModel: GpuModel,
    val pebbleClusterModel: GpuModel,
    val npcRishiModel: GpuModel,
    val npcKingModel: GpuModel,
    val npcMerchantModel: GpuModel,
    val npcGuardModel: GpuModel
)

object TerrainAndPropsBuilder {
    fun terrainHeight(x: Float, z: Float): Float {
        // Sacred Kund pond depression beside Ancient Temple at (8.5, -45)
        val dxPond = x - 8.5f
        val dzPond = z - (-45.0f)
        val distPond = sqrt(dxPond * dxPond + dzPond * dzPond)
        if (distPond < 7.2f) {
            val t = 1f - (distPond / 7.2f)
            return -1.15f * t * t
        }
        // Keep roads, square, landmarks flat at y = 0
        val distCenter = sqrt(x * x + z * z)
        if (distCenter < 42f || kotlin.math.abs(x) < 6f) return 0f
        // Gentle meadow rolling hills near perimeter
        val edgeBlend = ((max(kotlin.math.abs(x), kotlin.math.abs(z)) - 42f) / 33f).coerceIn(0f, 1f)
        return (sin(x * 0.08f) * cos(z * 0.08f) * 1.15f + 0.45f) * edgeBlend
    }

    fun buildAll(): WorldBuiltProps {
        return WorldBuiltProps(
            terrainMesh = buildTerrainMesh(),
            waterMesh = buildWaterPondMesh(),
            skyDomeMesh = GpuUploader.createSphereMesh(240f, 12, 18, hemiOnly = false),
            crystalDomeMesh = GpuUploader.createSphereMesh(1.55f, 20, 28, hemiOnly = true),
            crystalCaseMesh = GpuUploader.createBoxMesh(0.55f, 0.72f, 0.55f),
            crystalLanternGlassMesh = GpuUploader.createCylinderMesh(0.18f, 0.14f, 0.42f, 8),
            pedestalModel = buildPedestalModel(),
            gateArchModel = buildGateArchModel(),
            templeMandapaModel = buildTempleMandapaModel(),
            templeBellModel = buildTempleBellModel(),
            scrollModel = buildScrollModel(),
            lanternPostModel = buildLanternPostModel(),
            aconitumClusterModel = buildAconitumFlowerCluster(),
            pebbleClusterModel = buildRiverPebbleCluster(),
            npcRishiModel = buildNpcModel(
                robeCol = floatArrayOf(0.88f, 0.48f, 0.14f, 1f),
                accentCol = floatArrayOf(0.95f, 0.85f, 0.65f, 1f),
                skinCol = floatArrayOf(0.82f, 0.64f, 0.48f, 1f),
                crown = false
            ),
            npcKingModel = buildNpcModel(
                robeCol = floatArrayOf(0.52f, 0.12f, 0.24f, 1f),
                accentCol = floatArrayOf(0.92f, 0.74f, 0.24f, 1f),
                skinCol = floatArrayOf(0.80f, 0.62f, 0.46f, 1f),
                crown = true
            ),
            npcMerchantModel = buildNpcModel(
                robeCol = floatArrayOf(0.16f, 0.48f, 0.38f, 1f),
                accentCol = floatArrayOf(0.92f, 0.78f, 0.34f, 1f),
                skinCol = floatArrayOf(0.76f, 0.58f, 0.42f, 1f),
                crown = false
            ),
            npcGuardModel = buildNpcModel(
                robeCol = floatArrayOf(0.24f, 0.30f, 0.46f, 1f),
                accentCol = floatArrayOf(0.78f, 0.80f, 0.84f, 1f),
                skinCol = floatArrayOf(0.78f, 0.60f, 0.45f, 1f),
                crown = true
            )
        )
    }

    private fun buildTerrainMesh(): GpuMesh {
        val grid = 120
        val size = 150f
        val half = size * 0.5f
        val step = size / grid
        val verts = FloatArray((grid + 1) * (grid + 1) * 8)
        var vIdx = 0
        for (gz in 0..grid) {
            val z = -half + gz * step
            for (gx in 0..grid) {
                val x = -half + gx * step
                val y = terrainHeight(x, z)
                val hx = terrainHeight(x + 0.5f, z) - terrainHeight(x - 0.5f, z)
                val hz = terrainHeight(x, z + 0.5f) - terrainHeight(x, z - 0.5f)
                val nx = -hx
                val ny = 1f
                val nz = -hz
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                verts[vIdx++] = x
                verts[vIdx++] = y
                verts[vIdx++] = z
                verts[vIdx++] = nx / len
                verts[vIdx++] = ny / len
                verts[vIdx++] = nz / len
                verts[vIdx++] = gx.toFloat() / grid
                verts[vIdx++] = gz.toFloat() / grid
            }
        }
        val inds = IntArray(grid * grid * 6)
        var iIdx = 0
        val row = grid + 1
        for (gz in 0 until grid) {
            for (gx in 0 until grid) {
                val a = gz * row + gx
                val b = a + 1
                val c = a + row
                val d = c + 1
                inds[iIdx++] = a; inds[iIdx++] = c; inds[iIdx++] = b
                inds[iIdx++] = b; inds[iIdx++] = c; inds[iIdx++] = d
            }
        }
        return GpuUploader.uploadMesh(verts, inds, (grid + 1) * (grid + 1), 0, false, -1)
    }

    private fun buildWaterPondMesh(): GpuMesh {
        val grid = 20
        val radius = 6.8f
        val cx = 8.5f
        val cz = -45.0f
        val waterY = -0.18f
        val verts = FloatArray((grid + 1) * (grid + 1) * 8)
        var vIdx = 0
        for (iz in 0..grid) {
            val vz = iz.toFloat() / grid
            val z = cz + (vz - 0.5f) * radius * 2f
            for (ix in 0..grid) {
                val ux = ix.toFloat() / grid
                val x = cx + (ux - 0.5f) * radius * 2f
                verts[vIdx++] = x
                verts[vIdx++] = waterY
                verts[vIdx++] = z
                verts[vIdx++] = 0f; verts[vIdx++] = 1f; verts[vIdx++] = 0f
                verts[vIdx++] = ux
                verts[vIdx++] = vz
            }
        }
        val inds = IntArray(grid * grid * 6)
        var iIdx = 0
        val row = grid + 1
        for (iz in 0 until grid) {
            for (ix in 0 until grid) {
                val a = iz * row + ix
                val b = a + 1
                val c = a + row
                val d = c + 1
                inds[iIdx++] = a; inds[iIdx++] = c; inds[iIdx++] = b
                inds[iIdx++] = b; inds[iIdx++] = c; inds[iIdx++] = d
            }
        }
        return GpuUploader.uploadMesh(verts, inds, (grid + 1) * (grid + 1), 0, false, -1)
    }

    private fun buildPedestalModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.78f, 0.65f, 0.46f, 1f), 0.1f, 0.65f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.90f, 0.72f, 0.28f, 1f), 0.75f, 0.25f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.45f, 0.72f, 1.0f, 1f), 0.2f, 0.15f, 0, false, 0f)
        )
        // Base step + gold ring + floating core orb inside crystal dome
        val base = GpuUploader.createCylinderMesh(1.9f, 2.2f, 0.55f, 12, 0)
        val plinth = GpuUploader.createCylinderMesh(1.58f, 1.65f, 0.45f, 12, 1)
        val coreOrb = GpuUploader.createSphereMesh(0.38f, 12, 16, false, 2)
        return simpleModel("RelicPedestal", listOf(base, plinth, coreOrb), mats)
    }

    private fun buildGateArchModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.68f, 0.56f, 0.39f, 1f), 0.05f, 0.8f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.88f, 0.70f, 0.28f, 1f), 0.7f, 0.3f, 0, false, 0f)
        )
        val leftPillar = createTranslatedBox(-3.6f, 3.0f, 0f, 0.8f, 3.0f, 0.8f, 0)
        val rightPillar = createTranslatedBox(3.6f, 3.0f, 0f, 0.8f, 3.0f, 0.8f, 0)
        val lintel = createTranslatedBox(0f, 6.2f, 0f, 4.8f, 0.65f, 0.95f, 0)
        val crest = createTranslatedBox(0f, 7.1f, 0f, 2.2f, 0.45f, 0.7f, 1)
        return simpleModel("VillageGate", listOf(leftPillar, rightPillar, lintel, crest), mats)
    }

    private fun buildTempleMandapaModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.82f, 0.67f, 0.46f, 1f), 0.05f, 0.72f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.92f, 0.74f, 0.28f, 1f), 0.8f, 0.22f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.62f, 0.28f, 0.16f, 1f), 0.05f, 0.7f, 0, false, 0f)
        )
        val plinth = createTranslatedBox(0f, 0.4f, 0f, 5.2f, 0.4f, 5.2f, 0)
        val p1 = createTranslatedBox(-3.6f, 2.6f, 3.6f, 0.42f, 2.2f, 0.42f, 0)
        val p2 = createTranslatedBox(3.6f, 2.6f, 3.6f, 0.42f, 2.2f, 0.42f, 0)
        val p3 = createTranslatedBox(-3.6f, 2.6f, -3.6f, 0.42f, 2.2f, 0.42f, 0)
        val p4 = createTranslatedBox(3.6f, 2.6f, -3.6f, 0.42f, 2.2f, 0.42f, 0)
        val roof = createTranslatedBox(0f, 5.1f, 0f, 4.8f, 0.45f, 4.8f, 2)
        val shikhara = createTranslatedBox(0f, 6.4f, 0f, 2.4f, 1.0f, 2.4f, 0)
        val kalash = createTranslatedBox(0f, 7.8f, 0f, 0.45f, 0.65f, 0.45f, 1)
        return simpleModel("AncientTemple", listOf(plinth, p1, p2, p3, p4, roof, shikhara, kalash), mats)
    }

    private fun buildTempleBellModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.86f, 0.64f, 0.22f, 1f), 0.85f, 0.26f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.42f, 0.26f, 0.14f, 1f), 0.1f, 0.8f, 0, false, 0f)
        )
        val bellBody = GpuUploader.createCylinderMesh(0.24f, 0.56f, 0.85f, 16, 0)
        val beam = createTranslatedBox(0f, 0.58f, 0f, 0.9f, 0.10f, 0.12f, 1)
        return simpleModel("TempleBell", listOf(bellBody, beam), mats)
    }

    private fun buildScrollModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.96f, 0.86f, 0.58f, 1f), 0.05f, 0.55f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.90f, 0.70f, 0.24f, 1f), 0.8f, 0.25f, 0, false, 0f)
        )
        val body = createTranslatedBox(0f, 0f, 0f, 0.28f, 0.06f, 0.18f, 0)
        val rodL = createTranslatedBox(-0.28f, 0f, 0f, 0.05f, 0.07f, 0.24f, 1)
        val rodR = createTranslatedBox(0.28f, 0f, 0f, 0.05f, 0.07f, 0.24f, 1)
        return simpleModel("KnowledgeScroll", listOf(body, rodL, rodR), mats)
    }

    private fun buildLanternPostModel(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.26f, 0.24f, 0.28f, 1f), 0.65f, 0.4f, 0, false, 0f),
            GpuMaterial(floatArrayOf(1.0f, 0.84f, 0.36f, 1f), 0.1f, 0.2f, 0, false, 0f)
        )
        val pole = createTranslatedBox(0f, 1.35f, 0f, 0.08f, 1.35f, 0.08f, 0)
        val cap = createTranslatedBox(0f, 3.05f, 0f, 0.24f, 0.07f, 0.24f, 0)
        val flame = createTranslatedBox(0f, 2.75f, 0f, 0.08f, 0.12f, 0.08f, 1)
        return simpleModel("LanternPost", listOf(pole, cap, flame), mats)
    }

    private fun buildAconitumFlowerCluster(): GpuModel {
        val mats = listOf(
            GpuMaterial(floatArrayOf(0.18f, 0.45f, 0.18f, 1f), 0f, 0.8f, 0, false, 0f),
            GpuMaterial(floatArrayOf(0.36f, 0.25f, 0.88f, 1f), 0.05f, 0.45f, 0, false, 0f)
        )
        val meshes = mutableListOf<GpuMesh>()
        val rng = Random(42)
        for (i in 0 until 3) {
            val ox = (rng.nextFloat() - 0.5f) * 0.45f
            val oz = (rng.nextFloat() - 0.5f) * 0.45f
            meshes.add(createTranslatedBox(ox, 0.22f, oz, 0.03f, 0.22f, 0.03f, 0))
            meshes.add(createTranslatedBox(ox, 0.48f, oz, 0.09f, 0.14f, 0.09f, 1))
        }
        return simpleModel("AconitumCluster", meshes, mats, windSway = 0.12f)
    }

    private fun buildRiverPebbleCluster(): GpuModel {
        val mats = listOf(GpuMaterial(floatArrayOf(0.54f, 0.53f, 0.50f, 1f), 0.05f, 0.85f, 0, false, 0f))
        val meshes = listOf(
            createTranslatedBox(-0.18f, 0.05f, 0.08f, 0.16f, 0.06f, 0.12f, 0),
            createTranslatedBox(0.16f, 0.04f, -0.10f, 0.13f, 0.05f, 0.11f, 0),
            createTranslatedBox(0.02f, 0.06f, 0.20f, 0.11f, 0.06f, 0.09f, 0)
        )
        return simpleModel("RiverPebbles", meshes, mats)
    }

    private fun buildNpcModel(
        robeCol: FloatArray,
        accentCol: FloatArray,
        skinCol: FloatArray,
        crown: Boolean
    ): GpuModel {
        val mats = listOf(
            GpuMaterial(robeCol, 0.05f, 0.7f, 0, false, 0f),
            GpuMaterial(accentCol, 0.6f, 0.35f, 0, false, 0f),
            GpuMaterial(skinCol, 0f, 0.65f, 0, false, 0f)
        )
        val meshes = mutableListOf(
            createTranslatedBox(0f, 0.55f, 0f, 0.24f, 0.55f, 0.18f, 0), // robe/legs
            createTranslatedBox(0f, 1.15f, 0f, 0.27f, 0.25f, 0.18f, 1), // sash/shoulders
            createTranslatedBox(-0.34f, 1.05f, 0f, 0.08f, 0.32f, 0.08f, 0), // left arm
            createTranslatedBox(0.34f, 1.05f, 0f, 0.08f, 0.32f, 0.08f, 0), // right arm
            createTranslatedBox(0f, 1.56f, 0f, 0.15f, 0.17f, 0.15f, 2) // head
        )
        if (crown) {
            meshes.add(createTranslatedBox(0f, 1.79f, 0f, 0.16f, 0.08f, 0.16f, 1))
        }
        return simpleModel("NpcCharacter", meshes, mats)
    }

    private fun createTranslatedBox(
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        materialIndex: Int
    ): GpuMesh {
        val v = floatArrayOf(
            // Front (+Z)
            cx - hx, cy - hy, cz + hz, 0f, 0f, 1f, 0f, 1f,
            cx + hx, cy - hy, cz + hz, 0f, 0f, 1f, 1f, 1f,
            cx + hx, cy + hy, cz + hz, 0f, 0f, 1f, 1f, 0f,
            cx - hx, cy + hy, cz + hz, 0f, 0f, 1f, 0f, 0f,
            // Back (-Z)
            cx + hx, cy - hy, cz - hz, 0f, 0f, -1f, 0f, 1f,
            cx - hx, cy - hy, cz - hz, 0f, 0f, -1f, 1f, 1f,
            cx - hx, cy + hy, cz - hz, 0f, 0f, -1f, 1f, 0f,
            cx + hx, cy + hy, cz - hz, 0f, 0f, -1f, 0f, 0f,
            // Left (-X)
            cx - hx, cy - hy, cz - hz, -1f, 0f, 0f, 0f, 1f,
            cx - hx, cy - hy, cz + hz, -1f, 0f, 0f, 1f, 1f,
            cx - hx, cy + hy, cz + hz, -1f, 0f, 0f, 1f, 0f,
            cx - hx, cy + hy, cz - hz, -1f, 0f, 0f, 0f, 0f,
            // Right (+X)
            cx + hx, cy - hy, cz + hz, 1f, 0f, 0f, 0f, 1f,
            cx + hx, cy - hy, cz - hz, 1f, 0f, 0f, 1f, 1f,
            cx + hx, cy + hy, cz - hz, 1f, 0f, 0f, 1f, 0f,
            cx + hx, cy + hy, cz + hz, 1f, 0f, 0f, 0f, 0f,
            // Top (+Y)
            cx - hx, cy + hy, cz + hz, 0f, 1f, 0f, 0f, 1f,
            cx + hx, cy + hy, cz + hz, 0f, 1f, 0f, 1f, 1f,
            cx + hx, cy + hy, cz - hz, 0f, 1f, 0f, 1f, 0f,
            cx - hx, cy + hy, cz - hz, 0f, 1f, 0f, 0f, 0f,
            // Bottom (-Y)
            cx - hx, cy - hy, cz - hz, 0f, -1f, 0f, 0f, 1f,
            cx + hx, cy - hy, cz - hz, 0f, -1f, 0f, 1f, 1f,
            cx + hx, cy - hy, cz + hz, 0f, -1f, 0f, 1f, 0f,
            cx - hx, cy - hy, cz + hz, 0f, -1f, 0f, 0f, 0f
        )
        val idx = IntArray(36)
        for (f in 0 until 6) {
            val b = f * 4
            val o = f * 6
            idx[o] = b; idx[o + 1] = b + 1; idx[o + 2] = b + 2
            idx[o + 3] = b; idx[o + 4] = b + 2; idx[o + 5] = b + 3
        }
        return GpuUploader.uploadMesh(v, idx, 24, materialIndex, false, -1)
    }

    private fun simpleModel(
        name: String,
        meshes: List<GpuMesh>,
        mats: List<GpuMaterial>,
        windSway: Float = 0f
    ) = GpuModel(
        idName = name,
        meshes = meshes,
        materials = mats,
        textureIds = IntArray(0),
        nodes = emptyList(),
        rootNodes = IntArray(0),
        skin = null,
        animations = emptyList(),
        boundsMin = floatArrayOf(-1f, 0f, -1f),
        boundsMax = floatArrayOf(1f, 2f, 1f),
        isSkinned = false,
        windSwayAmount = windSway,
        autoScaleToGround = 1f,
        groundOffsetY = 0f
    )
}
