package com.example.engine.glb

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.Matrix
import com.example.engine.math.Math3D
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

object GlbParser {
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942
    private const val MAX_GPU_JOINTS = 54

    private class BufferViewDesc(
        val byteOffset: Int,
        val byteLength: Int,
        val byteStride: Int
    )

    private class AccessorDesc(
        val bufferView: Int,
        val byteOffset: Int,
        val componentType: Int,
        val count: Int,
        val type: String
    ) {
        val numComponents: Int
            get() = when (type) {
                "SCALAR" -> 1
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "MAT4" -> 16
                else -> 1
            }
    }

    fun parseFile(file: File, spec: GlbAssetId): LoadedGlbData {
        val bytes = RandomAccessFile(file, "r").use { raf ->
            val len = raf.length().toInt()
            ByteArray(len).also { raf.readFully(it) }
        }
        return parseBytes(bytes, spec)
    }

    private fun parseBytes(glbBytes: ByteArray, spec: GlbAssetId): LoadedGlbData {
        val buf = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.getInt()
        if (magic != GLB_MAGIC) error("Not a valid GLB header")
        val version = buf.getInt()
        if (version != 2) error("Unsupported glTF version $version")
        buf.getInt() // totalLength

        var jsonStr: String? = null
        var binStart = 0
        var binLen = 0

        while (buf.remaining() >= 8) {
            val chunkLen = buf.getInt()
            val chunkType = buf.getInt()
            val pos = buf.position()
            if (chunkType == CHUNK_JSON) {
                jsonStr = String(glbBytes, pos, chunkLen, Charsets.UTF_8)
            } else if (chunkType == CHUNK_BIN) {
                binStart = pos
                binLen = chunkLen
            }
            buf.position(pos + chunkLen)
        }

        val root = JSONObject(jsonStr ?: error("Missing JSON chunk"))
        val bin = ByteBuffer.wrap(glbBytes, binStart, binLen).order(ByteOrder.LITTLE_ENDIAN)

        val bufferViews = parseBufferViews(root.optJSONArray("bufferViews"))
        val accessors = parseAccessors(root.optJSONArray("accessors"))
        val textures = decodeDownscaledTextures(root, glbBytes, binStart, bufferViews, spec.maxTexturePx)
        val materials = parseMaterials(root)
        val nodes = parseNodes(root.optJSONArray("nodes"))
        val rootNodes = parseRootNodes(root, nodes.size)

        val skinsArr = root.optJSONArray("skins")
        val rawSkin = if (!spec.stripHeavySkeleton && skinsArr != null && skinsArr.length() > 0) {
            parseSkin(skinsArr.getJSONObject(0), accessors, bufferViews, bin)
        } else {
            null
        }
        val (activeSkin, jointRemap) = if (rawSkin != null) {
            if (rawSkin.jointNodes.size <= MAX_GPU_JOINTS) {
                rawSkin to IntArray(rawSkin.jointNodes.size) { it }
            } else if (spec == GlbAssetId.HERO_ARYAVEER) {
                compactSkinToLimit(rawSkin, nodes, MAX_GPU_JOINTS)
            } else {
                null to IntArray(0)
            }
        } else {
            null to IntArray(0)
        }

        val animations = if (!spec.flattenStatic && (activeSkin != null || nodes.size <= 64)) {
            parseAnimations(root.optJSONArray("animations"), accessors, bufferViews, bin)
        } else {
            emptyList()
        }

        val meshesJson = root.optJSONArray("meshes") ?: JSONArray()
        val worldMatrices = computeRestWorldMatrices(nodes, rootNodes)

        val cpuMeshes = mutableListOf<CpuMesh>()
        val boundsMin = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        val boundsMax = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

        val shouldFlatten = spec.flattenStatic || (nodes.size > 72 && activeSkin == null)
        if (shouldFlatten) {
            flattenStaticMeshes(
                root = root,
                meshesJson = meshesJson,
                nodes = nodes,
                worldMatrices = worldMatrices,
                accessors = accessors,
                bufferViews = bufferViews,
                bin = bin,
                outMeshes = cpuMeshes,
                boundsMin = boundsMin,
                boundsMax = boundsMax
            )
        } else {
            extractDynamicMeshes(
                root = root,
                meshesJson = meshesJson,
                nodes = nodes,
                worldMatrices = worldMatrices,
                hasSkin = activeSkin != null,
                jointRemap = jointRemap,
                accessors = accessors,
                bufferViews = bufferViews,
                bin = bin,
                outMeshes = cpuMeshes,
                boundsMin = boundsMin,
                boundsMax = boundsMax
            )
        }

        if (boundsMin[0].isInfinite()) {
            boundsMin[0] = -0.5f; boundsMin[1] = 0f; boundsMin[2] = -0.5f
            boundsMax[0] = 0.5f; boundsMax[1] = 1f; boundsMax[2] = 0.5f
        }

        val windSway = when (spec) {
            GlbAssetId.TREE_ASPEN -> 0.14f
            GlbAssetId.TREE_WILLOW -> 0.18f
            GlbAssetId.TREE_PINK_WIND -> 0.22f
            GlbAssetId.YARD_GRASS -> 0.24f
            else -> 0f
        }

        return LoadedGlbData(
            assetId = spec,
            textures = textures,
            materials = materials,
            meshes = cpuMeshes,
            nodes = nodes,
            rootNodes = rootNodes,
            skin = activeSkin,
            animations = animations,
            boundsMin = boundsMin,
            boundsMax = boundsMax,
            isSkinned = activeSkin != null,
            windSwayAmount = windSway
        )
    }

    private fun compactSkinToLimit(
        rawSkin: GltfSkinData,
        nodes: List<GltfNodeData>,
        limit: Int
    ): Pair<GltfSkinData, IntArray> {
        val total = rawSkin.jointNodes.size
        val parentOf = IntArray(nodes.size) { -1 }
        for (i in nodes.indices) {
            for (c in nodes[i].children) {
                if (c in parentOf.indices) parentOf[c] = i
            }
        }
        // Keep core non-finger bones first, then fill remaining up to limit
        val isFinger = BooleanArray(total) { j ->
            val name = nodes.getOrNull(rawSkin.jointNodes[j])?.name?.lowercase() ?: ""
            name.contains("thumb") || name.contains("index") || name.contains("middle") ||
                name.contains("ring") || name.contains("pinky") || name.contains("finger")
        }
        val keptIndices = ArrayList<Int>(limit)
        for (j in 0 until total) if (!isFinger[j] && keptIndices.size < limit) keptIndices.add(j)
        for (j in 0 until total) if (isFinger[j] && keptIndices.size < limit) keptIndices.add(j)

        val oldToNew = IntArray(total) { -1 }
        val newJointNodes = IntArray(keptIndices.size)
        val newIbms = FloatArray(keptIndices.size * 16)
        val nodeToNewJoint = HashMap<Int, Int>(keptIndices.size)
        for ((newIdx, oldIdx) in keptIndices.withIndex()) {
            oldToNew[oldIdx] = newIdx
            newJointNodes[newIdx] = rawSkin.jointNodes[oldIdx]
            nodeToNewJoint[rawSkin.jointNodes[oldIdx]] = newIdx
            System.arraycopy(rawSkin.inverseBindMatrices, oldIdx * 16, newIbms, newIdx * 16, 16)
        }
        for (oldIdx in 0 until total) {
            if (oldToNew[oldIdx] >= 0) continue
            var cur = rawSkin.jointNodes[oldIdx]
            var mapped = 0
            while (cur in parentOf.indices) {
                val p = parentOf[cur]
                if (p < 0) break
                val found = nodeToNewJoint[p]
                if (found != null) {
                    mapped = found
                    break
                }
                cur = p
            }
            oldToNew[oldIdx] = mapped
        }
        return GltfSkinData(newJointNodes, newIbms) to oldToNew
    }

    private fun parseBufferViews(arr: JSONArray?): List<BufferViewDesc> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            BufferViewDesc(
                byteOffset = o.optInt("byteOffset", 0),
                byteLength = o.optInt("byteLength", 0),
                byteStride = o.optInt("byteStride", 0)
            )
        }
    }

    private fun parseAccessors(arr: JSONArray?): List<AccessorDesc> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AccessorDesc(
                bufferView = o.optInt("bufferView", -1),
                byteOffset = o.optInt("byteOffset", 0),
                componentType = o.optInt("componentType", 5126),
                count = o.optInt("count", 0),
                type = o.optString("type", "SCALAR")
            )
        }
    }

    private fun decodeDownscaledTextures(
        root: JSONObject,
        glbBytes: ByteArray,
        binStart: Int,
        bufferViews: List<BufferViewDesc>,
        maxTexPx: Int
    ): ArrayList<Bitmap?> {
        val images = root.optJSONArray("images") ?: return ArrayList()
        val result = ArrayList<Bitmap?>(images.length())
        for (i in 0 until images.length()) {
            val imgObj = images.getJSONObject(i)
            val bvIdx = imgObj.optInt("bufferView", -1)
            if (bvIdx !in bufferViews.indices) {
                result.add(null)
                continue
            }
            val bv = bufferViews[bvIdx]
            val offset = binStart + bv.byteOffset
            val length = bv.byteLength
            if (offset < 0 || offset + length > glbBytes.size) {
                result.add(null)
                continue
            }
            var bmp: Bitmap? = null
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(glbBytes, offset, length, boundsOpts)
                val w = boundsOpts.outWidth
                val h = boundsOpts.outHeight
                if (w <= 0 || h <= 0) {
                    result.add(null)
                    continue
                }
                var sampleSize = 1
                while (max(w / sampleSize, h / sampleSize) > maxTexPx * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                bmp = BitmapFactory.decodeByteArray(glbBytes, offset, length, decodeOpts)
                if (bmp != null && max(bmp.width, bmp.height) > maxTexPx) {
                    val scale = maxTexPx.toFloat() / max(bmp.width, bmp.height).toFloat()
                    val nw = max(1, (bmp.width * scale).toInt())
                    val nh = max(1, (bmp.height * scale).toInt())
                    val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
                    if (scaled !== bmp) bmp.recycle()
                    bmp = scaled
                }
            } catch (_: Throwable) {
                bmp?.recycle()
                bmp = null
            }
            result.add(bmp)
        }
        return result
    }

    private fun parseMaterials(root: JSONObject): List<CpuMaterial> {
        val matsJson = root.optJSONArray("materials") ?: return listOf(CpuMaterial())
        val texturesJson = root.optJSONArray("textures")
        val list = ArrayList<CpuMaterial>(matsJson.length())
        for (i in 0 until matsJson.length()) {
            val m = matsJson.getJSONObject(i)
            val pbr = m.optJSONObject("pbrMetallicRoughness")
            val specGloss = m.optJSONObject("extensions")?.optJSONObject("KHR_materials_pbrSpecularGlossiness")
            val factorArr = pbr?.optJSONArray("baseColorFactor") ?: specGloss?.optJSONArray("diffuseFactor")
            val color = if (factorArr != null && factorArr.length() >= 4) {
                floatArrayOf(
                    factorArr.getDouble(0).toFloat(),
                    factorArr.getDouble(1).toFloat(),
                    factorArr.getDouble(2).toFloat(),
                    factorArr.getDouble(3).toFloat()
                )
            } else {
                floatArrayOf(1f, 1f, 1f, 1f)
            }
            val metallic = pbr?.optDouble("metallicFactor", 0.0)?.toFloat() ?: 0f
            val roughness = pbr?.optDouble("roughnessFactor", 0.65)?.toFloat() ?: 0.65f
            val baseTexObj = pbr?.optJSONObject("baseColorTexture") ?: specGloss?.optJSONObject("diffuseTexture")
            val texIndex = if (baseTexObj != null && texturesJson != null) {
                val ti = baseTexObj.optInt("index", -1)
                if (ti in 0 until texturesJson.length()) {
                    texturesJson.getJSONObject(ti).optInt("source", -1)
                } else -1
            } else -1
            val doubleSided = m.optBoolean("doubleSided", false)
            val alphaMode = m.optString("alphaMode", "OPAQUE")
            list.add(
                CpuMaterial(
                    baseColor = color,
                    metallic = metallic,
                    roughness = roughness,
                    textureIndex = texIndex,
                    doubleSided = doubleSided,
                    alphaModeMask = alphaMode == "MASK"
                )
            )
        }
        if (list.isEmpty()) list.add(CpuMaterial())
        return list
    }

    private fun parseNodes(arr: JSONArray?): List<GltfNodeData> {
        if (arr == null) return emptyList()
        val list = ArrayList<GltfNodeData>(arr.length())
        for (i in 0 until arr.length()) {
            val n = arr.getJSONObject(i)
            val name = n.optString("name", "node_$i")
            val chArr = n.optJSONArray("children")
            val children = if (chArr != null) IntArray(chArr.length()) { chArr.getInt(it) } else IntArray(0)

            val tArr = n.optJSONArray("translation")
            val localT = if (tArr != null && tArr.length() >= 3) {
                floatArrayOf(tArr.getDouble(0).toFloat(), tArr.getDouble(1).toFloat(), tArr.getDouble(2).toFloat())
            } else floatArrayOf(0f, 0f, 0f)

            val rArr = n.optJSONArray("rotation")
            val localR = if (rArr != null && rArr.length() >= 4) {
                floatArrayOf(
                    rArr.getDouble(0).toFloat(),
                    rArr.getDouble(1).toFloat(),
                    rArr.getDouble(2).toFloat(),
                    rArr.getDouble(3).toFloat()
                )
            } else floatArrayOf(0f, 0f, 0f, 1f)

            val sArr = n.optJSONArray("scale")
            val localS = if (sArr != null && sArr.length() >= 3) {
                floatArrayOf(sArr.getDouble(0).toFloat(), sArr.getDouble(1).toFloat(), sArr.getDouble(2).toFloat())
            } else floatArrayOf(1f, 1f, 1f)

            val mArr = n.optJSONArray("matrix")
            val baseMatrix = if (mArr != null && mArr.length() == 16) {
                FloatArray(16) { mArr.getDouble(it).toFloat() }
            } else null

            list.add(GltfNodeData(name, children, localT, localR, localS, baseMatrix))
        }
        return list
    }

    private fun parseRootNodes(root: JSONObject, nodeCount: Int): IntArray {
        val scenes = root.optJSONArray("scenes")
        val sceneIdx = root.optInt("scene", 0)
        if (scenes != null && sceneIdx in 0 until scenes.length()) {
            val nodesArr = scenes.getJSONObject(sceneIdx).optJSONArray("nodes")
            if (nodesArr != null && nodesArr.length() > 0) {
                return IntArray(nodesArr.length()) { nodesArr.getInt(it) }
            }
        }
        return if (nodeCount > 0) intArrayOf(0) else IntArray(0)
    }

    private fun computeRestWorldMatrices(nodes: List<GltfNodeData>, rootNodes: IntArray): Array<FloatArray> {
        val world = Array(nodes.size) { FloatArray(16).apply { Matrix.setIdentityM(this, 0) } }
        val local = FloatArray(16)
        fun dfs(idx: Int, parentMat: FloatArray?) {
            if (idx !in nodes.indices) return
            val n = nodes[idx]
            if (n.baseMatrix != null) {
                System.arraycopy(n.baseMatrix, 0, local, 0, 16)
            } else {
                Math3D.composeTRS(
                    local,
                    n.localT[0], n.localT[1], n.localT[2],
                    n.localR[0], n.localR[1], n.localR[2], n.localR[3],
                    n.localS[0], n.localS[1], n.localS[2]
                )
            }
            if (parentMat != null) {
                Matrix.multiplyMM(world[idx], 0, parentMat, 0, local, 0)
            } else {
                System.arraycopy(local, 0, world[idx], 0, 16)
            }
            for (c in n.children) {
                dfs(c, world[idx])
            }
        }
        for (r in rootNodes) dfs(r, null)
        return world
    }

    private class MaterialBatchBuilder(val materialIndex: Int) {
        var verts = FloatArray(1024 * 8)
        var vertFloats = 0
        var vertCount = 0
        var indices = IntArray(2048)
        var indexCount = 0

        fun ensureVertSpace(extraVerts: Int) {
            val needed = vertFloats + extraVerts * 8
            if (needed > verts.size) {
                verts = verts.copyOf(max(verts.size * 2, needed))
            }
        }

        fun ensureIndexSpace(extraIndices: Int) {
            val needed = indexCount + extraIndices
            if (needed > indices.size) {
                indices = indices.copyOf(max(indices.size * 2, needed))
            }
        }
    }

    private fun flattenStaticMeshes(
        root: JSONObject,
        meshesJson: JSONArray,
        nodes: List<GltfNodeData>,
        worldMatrices: Array<FloatArray>,
        accessors: List<AccessorDesc>,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer,
        outMeshes: MutableList<CpuMesh>,
        boundsMin: FloatArray,
        boundsMax: FloatArray
    ) {
        val nodesJson = root.optJSONArray("nodes") ?: return
        val batches = LinkedHashMap<Int, MaterialBatchBuilder>()

        for (nodeIdx in 0 until nodesJson.length()) {
            val nObj = nodesJson.getJSONObject(nodeIdx)
            val meshIdx = nObj.optInt("mesh", -1)
            if (meshIdx !in 0 until meshesJson.length()) continue
            val m = worldMatrices[nodeIdx]
            val prims = meshesJson.getJSONObject(meshIdx).optJSONArray("primitives") ?: continue
            for (p in 0 until prims.length()) {
                val prim = prims.getJSONObject(p)
                if (prim.optInt("mode", 4) != 4) continue
                val matIdx = prim.optInt("material", 0).coerceAtLeast(0)
                val attrs = prim.optJSONObject("attributes") ?: continue
                val posAccIdx = attrs.optInt("POSITION", -1)
                if (posAccIdx !in accessors.indices) continue
                val normAccIdx = attrs.optInt("NORMAL", -1)
                val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
                val idxAccIdx = prim.optInt("indices", -1)

                val posAcc = accessors[posAccIdx]
                val vCount = posAcc.count
                if (vCount <= 0) continue

                val batch = batches.getOrPut(matIdx) { MaterialBatchBuilder(matIdx) }
                val baseVertex = batch.vertCount
                batch.ensureVertSpace(vCount)

                val posArr = readFloatAccessor(posAcc, accessors, bufferViews, bin, 3)
                val normArr = if (normAccIdx in accessors.indices) {
                    readFloatAccessor(accessors[normAccIdx], accessors, bufferViews, bin, 3)
                } else null
                val uvArr = if (uvAccIdx in accessors.indices) {
                    readFloatAccessor(accessors[uvAccIdx], accessors, bufferViews, bin, 2)
                } else null

                val invT = FloatArray(16)
                val normalMat = FloatArray(16)
                if (Matrix.invertM(invT, 0, m, 0)) {
                    Matrix.transposeM(normalMat, 0, invT, 0)
                } else {
                    System.arraycopy(m, 0, normalMat, 0, 16)
                }

                for (v in 0 until vCount) {
                    val px = posArr[v * 3]
                    val py = posArr[v * 3 + 1]
                    val pz = posArr[v * 3 + 2]
                    val wx = m[0] * px + m[4] * py + m[8] * pz + m[12]
                    val wy = m[1] * px + m[5] * py + m[9] * pz + m[13]
                    val wz = m[2] * px + m[6] * py + m[10] * pz + m[14]

                    boundsMin[0] = min(boundsMin[0], wx)
                    boundsMin[1] = min(boundsMin[1], wy)
                    boundsMin[2] = min(boundsMin[2], wz)
                    boundsMax[0] = max(boundsMax[0], wx)
                    boundsMax[1] = max(boundsMax[1], wy)
                    boundsMax[2] = max(boundsMax[2], wz)

                    var nwx = 0f; var nwy = 1f; var nwz = 0f
                    if (normArr != null) {
                        val nx = normArr[v * 3]
                        val ny = normArr[v * 3 + 1]
                        val nz = normArr[v * 3 + 2]
                        nwx = normalMat[0] * nx + normalMat[4] * ny + normalMat[8] * nz
                        nwy = normalMat[1] * nx + normalMat[5] * ny + normalMat[9] * nz
                        nwz = normalMat[2] * nx + normalMat[6] * ny + normalMat[10] * nz
                        val nl = kotlin.math.sqrt(nwx * nwx + nwy * nwy + nwz * nwz)
                        if (nl > 1e-5f) {
                            nwx /= nl; nwy /= nl; nwz /= nl
                        }
                    }

                    val u = uvArr?.get(v * 2) ?: 0f
                    val tv = uvArr?.get(v * 2 + 1) ?: 0f

                    val outBase = batch.vertFloats
                    batch.verts[outBase] = wx
                    batch.verts[outBase + 1] = wy
                    batch.verts[outBase + 2] = wz
                    batch.verts[outBase + 3] = nwx
                    batch.verts[outBase + 4] = nwy
                    batch.verts[outBase + 5] = nwz
                    batch.verts[outBase + 6] = u
                    batch.verts[outBase + 7] = tv
                    batch.vertFloats += 8
                    batch.vertCount += 1
                }

                if (idxAccIdx in accessors.indices) {
                    val idxArr = readIndexAccessor(accessors[idxAccIdx], bufferViews, bin)
                    batch.ensureIndexSpace(idxArr.size)
                    for (idx in idxArr) {
                        batch.indices[batch.indexCount++] = baseVertex + idx
                    }
                } else {
                    batch.ensureIndexSpace(vCount)
                    for (v in 0 until vCount) {
                        batch.indices[batch.indexCount++] = baseVertex + v
                    }
                }
            }
        }

        for (batch in batches.values) {
            if (batch.indexCount == 0 || batch.vertCount == 0) continue
            outMeshes.add(
                CpuMesh(
                    vertices = batch.verts.copyOf(batch.vertFloats),
                    indices = batch.indices.copyOf(batch.indexCount),
                    vertexCount = batch.vertCount,
                    indexCount = batch.indexCount,
                    materialIndex = batch.materialIndex,
                    isSkinned = false,
                    nodeIndex = -1
                )
            )
        }
    }

    private fun extractDynamicMeshes(
        root: JSONObject,
        meshesJson: JSONArray,
        nodes: List<GltfNodeData>,
        worldMatrices: Array<FloatArray>,
        hasSkin: Boolean,
        jointRemap: IntArray,
        accessors: List<AccessorDesc>,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer,
        outMeshes: MutableList<CpuMesh>,
        boundsMin: FloatArray,
        boundsMax: FloatArray
    ) {
        val nodesJson = root.optJSONArray("nodes") ?: return
        for (nodeIdx in 0 until nodesJson.length()) {
            val nObj = nodesJson.getJSONObject(nodeIdx)
            val meshIdx = nObj.optInt("mesh", -1)
            if (meshIdx !in 0 until meshesJson.length()) continue
            val m = worldMatrices[nodeIdx]
            val prims = meshesJson.getJSONObject(meshIdx).optJSONArray("primitives") ?: continue
            for (p in 0 until prims.length()) {
                val prim = prims.getJSONObject(p)
                if (prim.optInt("mode", 4) != 4) continue
                val matIdx = prim.optInt("material", 0).coerceAtLeast(0)
                val attrs = prim.optJSONObject("attributes") ?: continue
                val posAccIdx = attrs.optInt("POSITION", -1)
                if (posAccIdx !in accessors.indices) continue
                val normAccIdx = attrs.optInt("NORMAL", -1)
                val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
                val jointsAccIdx = attrs.optInt("JOINTS_0", -1)
                val weightsAccIdx = attrs.optInt("WEIGHTS_0", -1)
                val idxAccIdx = prim.optInt("indices", -1)

                val posAcc = accessors[posAccIdx]
                val vCount = posAcc.count
                if (vCount <= 0) continue

                val primSkinned = hasSkin && jointsAccIdx in accessors.indices && weightsAccIdx in accessors.indices
                val stride = if (primSkinned) 16 else 8
                val verts = FloatArray(vCount * stride)

                val posArr = readFloatAccessor(posAcc, accessors, bufferViews, bin, 3, normalizeInt = false)
                val normArr = if (normAccIdx in accessors.indices) {
                    readFloatAccessor(accessors[normAccIdx], accessors, bufferViews, bin, 3, normalizeInt = true)
                } else null
                val uvArr = if (uvAccIdx in accessors.indices) {
                    readFloatAccessor(accessors[uvAccIdx], accessors, bufferViews, bin, 2, normalizeInt = true)
                } else null
                val jointsArr = if (primSkinned) {
                    readFloatAccessor(accessors[jointsAccIdx], accessors, bufferViews, bin, 4, normalizeInt = false)
                } else null
                val weightsArr = if (primSkinned) {
                    readFloatAccessor(accessors[weightsAccIdx], accessors, bufferViews, bin, 4, normalizeInt = true)
                } else null

                for (v in 0 until vCount) {
                    val px = posArr[v * 3]
                    val py = posArr[v * 3 + 1]
                    val pz = posArr[v * 3 + 2]

                    val wx = m[0] * px + m[4] * py + m[8] * pz + m[12]
                    val wy = m[1] * px + m[5] * py + m[9] * pz + m[13]
                    val wz = m[2] * px + m[6] * py + m[10] * pz + m[14]
                    boundsMin[0] = min(boundsMin[0], wx)
                    boundsMin[1] = min(boundsMin[1], wy)
                    boundsMin[2] = min(boundsMin[2], wz)
                    boundsMax[0] = max(boundsMax[0], wx)
                    boundsMax[1] = max(boundsMax[1], wy)
                    boundsMax[2] = max(boundsMax[2], wz)

                    val base = v * stride
                    verts[base] = px
                    verts[base + 1] = py
                    verts[base + 2] = pz
                    verts[base + 3] = normArr?.get(v * 3) ?: 0f
                    verts[base + 4] = normArr?.get(v * 3 + 1) ?: 1f
                    verts[base + 5] = normArr?.get(v * 3 + 2) ?: 0f
                    verts[base + 6] = uvArr?.get(v * 2) ?: 0f
                    verts[base + 7] = uvArr?.get(v * 2 + 1) ?: 0f

                    if (primSkinned && jointsArr != null && weightsArr != null) {
                        for (c in 0 until 4) {
                            val rawJ = jointsArr[v * 4 + c].toInt()
                            val mappedJ = if (rawJ in jointRemap.indices) jointRemap[rawJ] else 0
                            verts[base + 8 + c] = mappedJ.toFloat()
                        }
                        val w0 = weightsArr[v * 4]
                        val w1 = weightsArr[v * 4 + 1]
                        val w2 = weightsArr[v * 4 + 2]
                        val w3 = weightsArr[v * 4 + 3]
                        val wSum = w0 + w1 + w2 + w3
                        val invW = if (wSum > 1e-5f) 1f / wSum else 1f
                        verts[base + 12] = w0 * invW
                        verts[base + 13] = w1 * invW
                        verts[base + 14] = w2 * invW
                        verts[base + 15] = w3 * invW
                    }
                }

                val indices = if (idxAccIdx in accessors.indices) {
                    readIndexAccessor(accessors[idxAccIdx], bufferViews, bin)
                } else {
                    IntArray(vCount) { it }
                }

                outMeshes.add(
                    CpuMesh(
                        vertices = verts,
                        indices = indices,
                        vertexCount = vCount,
                        indexCount = indices.size,
                        materialIndex = matIdx,
                        isSkinned = primSkinned,
                        nodeIndex = if (primSkinned) -1 else nodeIdx
                    )
                )
            }
        }
    }

    private fun parseSkin(
        skinObj: JSONObject,
        accessors: List<AccessorDesc>,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer
    ): GltfSkinData {
        val jointsArr = skinObj.getJSONArray("joints")
        val jointNodes = IntArray(jointsArr.length()) { jointsArr.getInt(it) }
        val ibmIdx = skinObj.optInt("inverseBindMatrices", -1)
        val ibms = if (ibmIdx in accessors.indices) {
            readFloatAccessor(accessors[ibmIdx], accessors, bufferViews, bin, 16, normalizeInt = false)
        } else {
            FloatArray(jointNodes.size * 16).also { arr ->
                for (j in jointNodes.indices) Matrix.setIdentityM(arr, j * 16)
            }
        }
        return GltfSkinData(jointNodes, ibms)
    }

    private fun parseAnimations(
        animsJson: JSONArray?,
        accessors: List<AccessorDesc>,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer
    ): List<GltfAnimClip> {
        if (animsJson == null) return emptyList()
        val clips = ArrayList<GltfAnimClip>(animsJson.length())
        for (a in 0 until animsJson.length()) {
            val animObj = animsJson.getJSONObject(a)
            val name = animObj.optString("name", "Anim_$a")
            val samplersArr = animObj.optJSONArray("samplers") ?: continue
            val channelsArr = animObj.optJSONArray("channels") ?: continue

            val samplers = ArrayList<GltfAnimSampler>(samplersArr.length())
            var maxTime = 0f
            for (s in 0 until samplersArr.length()) {
                val sObj = samplersArr.getJSONObject(s)
                val inAcc = accessors[sObj.getInt("input")]
                val outAcc = accessors[sObj.getInt("output")]
                val interp = sObj.optString("interpolation", "LINEAR")
                val times = readFloatAccessor(inAcc, accessors, bufferViews, bin, 1, normalizeInt = false)
                if (times.isNotEmpty()) maxTime = max(maxTime, times.last())
                val comps = outAcc.numComponents
                val vals = readFloatAccessor(outAcc, accessors, bufferViews, bin, comps, normalizeInt = true)
                samplers.add(GltfAnimSampler(times, vals, comps, interp == "CUBICSPLINE"))
            }

            val channels = ArrayList<GltfAnimChannel>(channelsArr.length())
            for (c in 0 until channelsArr.length()) {
                val cObj = channelsArr.getJSONObject(c)
                val target = cObj.optJSONObject("target") ?: continue
                val nodeIdx = target.optInt("node", -1)
                val path = target.optString("path", "")
                val samplerIdx = cObj.optInt("sampler", -1)
                if (nodeIdx >= 0 && samplerIdx in samplers.indices && path in listOf("translation", "rotation", "scale")) {
                    channels.add(GltfAnimChannel(nodeIdx, path, samplers[samplerIdx]))
                }
            }

            if (channels.isNotEmpty() && maxTime > 0f) {
                clips.add(GltfAnimClip(name, maxTime, channels))
            }
        }
        return clips
    }

    private fun readFloatAccessor(
        acc: AccessorDesc,
        @Suppress("UNUSED_PARAMETER") accessors: List<AccessorDesc>,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer,
        expectedComponents: Int,
        normalizeInt: Boolean = true
    ): FloatArray {
        val out = FloatArray(acc.count * expectedComponents)
        if (acc.bufferView !in bufferViews.indices) return out
        val bv = bufferViews[acc.bufferView]
        val compSize = when (acc.componentType) {
            5126 -> 4 // FLOAT
            5120, 5121 -> 1 // BYTE / UBYTE
            5122, 5123 -> 2 // SHORT / USHORT
            5125 -> 4 // UINT
            else -> 4
        }
        val stride = max(bv.byteStride, acc.numComponents * compSize)
        val basePos = acc.byteOffset + bv.byteOffset
        val comps = min(expectedComponents, acc.numComponents)

        for (i in 0 until acc.count) {
            val row = basePos + i * stride
            for (c in 0 until comps) {
                val off = row + c * compSize
                val v = when (acc.componentType) {
                    5126 -> bin.getFloat(off)
                    5121 -> {
                        val raw = (bin.get(off).toInt() and 0xFF).toFloat()
                        if (normalizeInt) raw / 255f else raw
                    }
                    5120 -> {
                        val raw = bin.get(off).toFloat()
                        if (normalizeInt) max(-1f, raw / 127f) else raw
                    }
                    5123 -> {
                        val raw = (bin.getShort(off).toInt() and 0xFFFF).toFloat()
                        if (normalizeInt) raw / 65535f else raw
                    }
                    5122 -> {
                        val raw = bin.getShort(off).toFloat()
                        if (normalizeInt) max(-1f, raw / 32767f) else raw
                    }
                    else -> bin.getFloat(off)
                }
                out[i * expectedComponents + c] = v
            }
        }
        return out
    }

    private fun readIndexAccessor(
        acc: AccessorDesc,
        bufferViews: List<BufferViewDesc>,
        bin: ByteBuffer
    ): IntArray {
        val out = IntArray(acc.count)
        if (acc.bufferView !in bufferViews.indices) return out
        val bv = bufferViews[acc.bufferView]
        val basePos = acc.byteOffset + bv.byteOffset
        when (acc.componentType) {
            5121 -> {
                val stride = max(1, bv.byteStride)
                for (i in 0 until acc.count) out[i] = bin.get(basePos + i * stride).toInt() and 0xFF
            }
            5123 -> {
                val stride = max(2, bv.byteStride)
                for (i in 0 until acc.count) out[i] = bin.getShort(basePos + i * stride).toInt() and 0xFFFF
            }
            5125 -> {
                val stride = max(4, bv.byteStride)
                for (i in 0 until acc.count) out[i] = bin.getInt(basePos + i * stride)
            }
        }
        return out
    }
}
