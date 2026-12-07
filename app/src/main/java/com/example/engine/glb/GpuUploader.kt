package com.example.engine.glb

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object GpuUploader {
    fun uploadGlbModel(loaded: LoadedGlbData): GpuModel {
        val texIds = IntArray(loaded.textures.size)
        for (i in loaded.textures.indices) {
            val bmp = loaded.textures[i]
            texIds[i] = if (bmp != null && !bmp.isRecycled) uploadBitmap(bmp) else 0
        }

        val gpuMats = loaded.materials.map { m ->
            val glTex = if (m.textureIndex in texIds.indices) texIds[m.textureIndex] else 0
            GpuMaterial(
                baseColor = m.baseColor,
                metallic = m.metallic,
                roughness = m.roughness,
                textureId = glTex,
                doubleSided = m.doubleSided,
                alphaCutoff = if (m.alphaModeMask) 0.45f else 0f
            )
        }

        val gpuMeshes = loaded.meshes.mapNotNull { cm ->
            val verts = cm.vertices ?: return@mapNotNull null
            val inds = cm.indices ?: return@mapNotNull null
            uploadMesh(verts, inds, cm.vertexCount, cm.materialIndex, cm.isSkinned, cm.nodeIndex)
        }

        val rawH = max(0.05f, loaded.boundsMax[1] - loaded.boundsMin[1])
        val autoScale = loaded.assetId.targetHeightMeters / rawH
        val groundOffset = -loaded.boundsMin[1] * autoScale

        // Free temporary CPU buffers & bitmaps immediately after GPU upload
        loaded.freeCpuCaches()

        return GpuModel(
            idName = loaded.assetId.name,
            meshes = gpuMeshes,
            materials = gpuMats,
            textureIds = texIds,
            nodes = loaded.nodes,
            rootNodes = loaded.rootNodes,
            skin = loaded.skin,
            animations = loaded.animations,
            boundsMin = loaded.boundsMin,
            boundsMax = loaded.boundsMax,
            isSkinned = loaded.isSkinned,
            windSwayAmount = loaded.windSwayAmount,
            autoScaleToGround = autoScale,
            groundOffsetY = groundOffset
        )
    }

    fun uploadBitmap(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    fun uploadMesh(
        verts: FloatArray,
        indices: IntArray,
        vertexCount: Int,
        materialIndex: Int,
        isSkinned: Boolean,
        nodeIndex: Int
    ): GpuMesh {
        val bufs = IntArray(2)
        GLES30.glGenBuffers(2, bufs, 0)
        val vbo = bufs[0]
        val ibo = bufs[1]

        val vBuf = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vBuf.put(verts).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        val useInt = vertexCount > 65530
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        if (useInt) {
            val iBuf: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
            iBuf.put(indices).position(0)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)
        } else {
            val shortArr = ShortArray(indices.size) { indices[it].toShort() }
            val sBuf: ShortBuffer = ByteBuffer.allocateDirect(shortArr.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
            sBuf.put(shortArr).position(0)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, shortArr.size * 2, sBuf, GLES30.GL_STATIC_DRAW)
        }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

        return GpuMesh(vbo, ibo, indices.size, useInt, materialIndex, isSkinned, nodeIndex)
    }

    fun createBoxMesh(hx: Float, hy: Float, hz: Float, materialIndex: Int = 0): GpuMesh {
        val v = floatArrayOf(
            // Front (+Z)
            -hx, -hy, hz, 0f, 0f, 1f, 0f, 1f,
            hx, -hy, hz, 0f, 0f, 1f, 1f, 1f,
            hx, hy, hz, 0f, 0f, 1f, 1f, 0f,
            -hx, hy, hz, 0f, 0f, 1f, 0f, 0f,
            // Back (-Z)
            hx, -hy, -hz, 0f, 0f, -1f, 0f, 1f,
            -hx, -hy, -hz, 0f, 0f, -1f, 1f, 1f,
            -hx, hy, -hz, 0f, 0f, -1f, 1f, 0f,
            hx, hy, -hz, 0f, 0f, -1f, 0f, 0f,
            // Left (-X)
            -hx, -hy, -hz, -1f, 0f, 0f, 0f, 1f,
            -hx, -hy, hz, -1f, 0f, 0f, 1f, 1f,
            -hx, hy, hz, -1f, 0f, 0f, 1f, 0f,
            -hx, hy, -hz, -1f, 0f, 0f, 0f, 0f,
            // Right (+X)
            hx, -hy, hz, 1f, 0f, 0f, 0f, 1f,
            hx, -hy, -hz, 1f, 0f, 0f, 1f, 1f,
            hx, hy, -hz, 1f, 0f, 0f, 1f, 0f,
            hx, hy, hz, 1f, 0f, 0f, 0f, 0f,
            // Top (+Y)
            -hx, hy, hz, 0f, 1f, 0f, 0f, 1f,
            hx, hy, hz, 0f, 1f, 0f, 1f, 1f,
            hx, hy, -hz, 0f, 1f, 0f, 1f, 0f,
            -hx, hy, -hz, 0f, 1f, 0f, 0f, 0f,
            // Bottom (-Y)
            -hx, -hy, -hz, 0f, -1f, 0f, 0f, 1f,
            hx, -hy, -hz, 0f, -1f, 0f, 1f, 1f,
            hx, -hy, hz, 0f, -1f, 0f, 1f, 0f,
            -hx, -hy, hz, 0f, -1f, 0f, 0f, 0f
        )
        val idx = IntArray(36)
        for (f in 0 until 6) {
            val b = f * 4
            val o = f * 6
            idx[o] = b; idx[o + 1] = b + 1; idx[o + 2] = b + 2
            idx[o + 3] = b; idx[o + 4] = b + 2; idx[o + 5] = b + 3
        }
        return uploadMesh(v, idx, 24, materialIndex, false, -1)
    }

    fun createCylinderMesh(radiusTop: Float, radiusBottom: Float, height: Float, segments: Int = 16, materialIndex: Int = 0): GpuMesh {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        val halfH = height * 0.5f
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * 2f * PI.toFloat()
            val ca = cos(a)
            val sa = sin(a)
            val u = i.toFloat() / segments
            // Top ring
            verts.addAll(listOf(ca * radiusTop, halfH, sa * radiusTop, ca, 0.15f, sa, u, 0f))
            // Bottom ring
            verts.addAll(listOf(ca * radiusBottom, -halfH, sa * radiusBottom, ca, 0.15f, sa, u, 1f))
        }
        for (i in 0 until segments) {
            val b = i * 2
            inds.addAll(listOf(b, b + 1, b + 3, b, b + 3, b + 2))
        }
        // Top cap center
        val topCenter = verts.size / 8
        verts.addAll(listOf(0f, halfH, 0f, 0f, 1f, 0f, 0.5f, 0.5f))
        for (i in 0 until segments) {
            val a = (i.toFloat() / segments) * 2f * PI.toFloat()
            verts.addAll(listOf(cos(a) * radiusTop, halfH, sin(a) * radiusTop, 0f, 1f, 0f, 0.5f, 0.5f))
        }
        for (i in 0 until segments) {
            val c1 = topCenter + 1 + i
            val c2 = topCenter + 1 + ((i + 1) % segments)
            inds.addAll(listOf(topCenter, c2, c1))
        }
        return uploadMesh(verts.toFloatArray(), inds.toIntArray(), verts.size / 8, materialIndex, false, -1)
    }

    fun createSphereMesh(radius: Float, stacks: Int = 18, slices: Int = 24, hemiOnly: Boolean = false, materialIndex: Int = 0): GpuMesh {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        val maxStack = if (hemiOnly) stacks / 2 else stacks
        for (i in 0..maxStack) {
            val v = i.toFloat() / stacks
            val phi = v * PI.toFloat()
            val y = cos(phi)
            val r = sin(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * 2f * PI.toFloat()
                val x = r * cos(theta)
                val z = r * sin(theta)
                verts.addAll(listOf(x * radius, y * radius, z * radius, x, y, z, u, v))
            }
        }
        val ring = slices + 1
        for (i in 0 until maxStack) {
            for (j in 0 until slices) {
                val a = i * ring + j
                val b = a + ring
                inds.addAll(listOf(a, b, a + 1, a + 1, b, b + 1))
            }
        }
        return uploadMesh(verts.toFloatArray(), inds.toIntArray(), verts.size / 8, materialIndex, false, -1)
    }

    fun buildFallbackModel(assetId: GlbAssetId): GpuModel {
        val meshes = mutableListOf<GpuMesh>()
        val mats = mutableListOf<GpuMaterial>()
        when (assetId) {
            GlbAssetId.HERO_ARYAVEER -> {
                mats.add(GpuMaterial(floatArrayOf(0.18f, 0.34f, 0.68f, 1f), 0.1f, 0.5f, 0, false, 0f))
                mats.add(GpuMaterial(floatArrayOf(0.92f, 0.78f, 0.64f, 1f), 0.0f, 0.6f, 0, false, 0f))
                mats.add(GpuMaterial(floatArrayOf(0.90f, 0.72f, 0.30f, 1f), 0.4f, 0.4f, 0, false, 0f))
                meshes.add(createBoxMesh(0.22f, 0.36f, 0.14f, 0)) // torso
                meshes.add(createSphereMesh(0.17f, 10, 14, false, 1)) // head placeholder
                meshes.add(createCylinderMesh(0.08f, 0.09f, 0.7f, 10, 2))
            }
            GlbAssetId.HOUSE_ABANDONED, GlbAssetId.HOUSE_ADOBE, GlbAssetId.HOUSE_MINKA,
            GlbAssetId.HOUSE_MODERN, GlbAssetId.HOUSE_OLD -> {
                val wallCol = when (assetId) {
                    GlbAssetId.HOUSE_ADOBE -> floatArrayOf(0.84f, 0.66f, 0.46f, 1f)
                    GlbAssetId.HOUSE_MINKA -> floatArrayOf(0.55f, 0.39f, 0.25f, 1f)
                    GlbAssetId.HOUSE_MODERN -> floatArrayOf(0.86f, 0.88f, 0.90f, 1f)
                    GlbAssetId.HOUSE_ABANDONED -> floatArrayOf(0.52f, 0.50f, 0.44f, 1f)
                    else -> floatArrayOf(0.74f, 0.62f, 0.48f, 1f)
                }
                mats.add(GpuMaterial(wallCol, 0f, 0.8f, 0, false, 0f))
                mats.add(GpuMaterial(floatArrayOf(0.45f, 0.23f, 0.16f, 1f), 0.1f, 0.7f, 0, false, 0f))
                meshes.add(createBoxMesh(0.42f, 0.32f, 0.36f, 0))
                meshes.add(createCylinderMesh(0.05f, 0.55f, 0.36f, 4, 1))
            }
            GlbAssetId.ROCK_WALL, GlbAssetId.PICTISH_STONE -> {
                mats.add(GpuMaterial(floatArrayOf(0.48f, 0.46f, 0.44f, 1f), 0.05f, 0.9f, 0, false, 0f))
                meshes.add(createBoxMesh(0.45f, 0.5f, 0.28f, 0))
            }
            GlbAssetId.MEDIEVAL_CART, GlbAssetId.HAND_CART -> {
                mats.add(GpuMaterial(floatArrayOf(0.54f, 0.35f, 0.19f, 1f), 0.05f, 0.75f, 0, false, 0f))
                meshes.add(createBoxMesh(0.42f, 0.32f, 0.68f, 0))
            }
            GlbAssetId.VILLAGE_COW -> {
                mats.add(GpuMaterial(floatArrayOf(0.92f, 0.88f, 0.80f, 1f), 0f, 0.7f, 0, false, 0f))
                meshes.add(createBoxMesh(0.28f, 0.38f, 0.65f, 0))
            }
            GlbAssetId.TREE_ASPEN, GlbAssetId.TREE_WILLOW, GlbAssetId.TREE_PINK_WIND -> {
                val leafCol = when (assetId) {
                    GlbAssetId.TREE_PINK_WIND -> floatArrayOf(0.95f, 0.58f, 0.72f, 1f)
                    GlbAssetId.TREE_WILLOW -> floatArrayOf(0.26f, 0.55f, 0.25f, 1f)
                    else -> floatArrayOf(0.32f, 0.64f, 0.24f, 1f)
                }
                mats.add(GpuMaterial(floatArrayOf(0.40f, 0.26f, 0.16f, 1f), 0f, 0.9f, 0, false, 0f))
                mats.add(GpuMaterial(leafCol, 0f, 0.7f, 0, true, 0f))
                meshes.add(createCylinderMesh(0.06f, 0.10f, 0.6f, 8, 0))
                meshes.add(createSphereMesh(0.38f, 10, 12, false, 1))
            }
            GlbAssetId.YARD_GRASS -> {
                mats.add(GpuMaterial(floatArrayOf(0.28f, 0.62f, 0.22f, 1f), 0f, 0.8f, 0, true, 0f))
                meshes.add(createCylinderMesh(0.02f, 0.35f, 0.8f, 6, 0))
            }
        }
        return GpuModel(
            idName = "${assetId.name}_FALLBACK",
            meshes = meshes,
            materials = mats,
            textureIds = IntArray(0),
            nodes = emptyList(),
            rootNodes = IntArray(0),
            skin = null,
            animations = emptyList(),
            boundsMin = floatArrayOf(-0.5f, 0f, -0.5f),
            boundsMax = floatArrayOf(0.5f, 1f, 0.5f),
            isSkinned = false,
            windSwayAmount = if (assetId.name.contains("TREE") || assetId == GlbAssetId.YARD_GRASS) 0.16f else 0f,
            autoScaleToGround = assetId.targetHeightMeters,
            groundOffsetY = assetId.targetHeightMeters * 0.45f
        )
    }

    fun deleteModel(model: GpuModel) {
        val buffers = IntArray(model.meshes.size * 2)
        var k = 0
        for (m in model.meshes) {
            buffers[k++] = m.vboId
            buffers[k++] = m.iboId
        }
        if (buffers.isNotEmpty()) GLES30.glDeleteBuffers(buffers.size, buffers, 0)
        if (model.textureIds.isNotEmpty()) {
            GLES30.glDeleteTextures(model.textureIds.size, model.textureIds, 0)
        }
    }
}
