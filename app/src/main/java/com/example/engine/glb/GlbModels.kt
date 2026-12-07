package com.example.engine.glb

import android.graphics.Bitmap

enum class GlbAssetId(
    val fileName: String,
    val displayName: String,
    val url: String,
    val maxTexturePx: Int,
    val flattenStatic: Boolean,
    val stripHeavySkeleton: Boolean,
    val targetHeightMeters: Float,
    val expectedClipName: String? = null
) {
    HERO_ARYAVEER(
        fileName = "anime_student_character_3d_model_Clone1.glb",
        displayName = "Hero Aryaveer (Mixamo 65-bone)",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663952/anime_student_character_3d_model_Clone1.glb",
        maxTexturePx = 384,
        flattenStatic = false,
        stripHeavySkeleton = false,
        targetHeightMeters = 1.75f
    ),
    HOUSE_ABANDONED(
        fileName = "abandoned_house-reduced.glb",
        displayName = "Abandoned House",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796657928/abandoned_house-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 8.4f
    ),
    HOUSE_ADOBE(
        fileName = "stylized_adobe_house__tier_i-reduced-reduced.glb",
        displayName = "Stylized Adobe House",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796658074/stylized_adobe_house__tier_i-reduced-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 7.8f
    ),
    HOUSE_MINKA(
        fileName = "japanese_house_minka-reduced.glb",
        displayName = "Japanese Minka House",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796660056/japanese_house_minka-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 8.2f
    ),
    HOUSE_MODERN(
        fileName = "modern_house-reduced.glb",
        displayName = "Modern Village Villa",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796660138/modern_house-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 8.0f
    ),
    HOUSE_OLD(
        fileName = "old_house.glb",
        displayName = "Old Sandstone House",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796660221/old_house.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 8.6f
    ),
    ROCK_WALL(
        fileName = "rock_wall_retopo-reduced.glb",
        displayName = "Rock Boundary Wall",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663141/rock_wall_retopo-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 3.8f
    ),
    PICTISH_STONE(
        fileName = "broomend_of_crichie_pictish_symbol_stone-reduced-reduced.glb",
        displayName = "Pictish Symbol Stone",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796660186/broomend_of_crichie_pictish_symbol_stone-reduced-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 2.4f
    ),
    MEDIEVAL_CART(
        fileName = "medieval_wooden_cart-reduced.glb",
        displayName = "Medieval Wooden Cart",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796661091/medieval_wooden_cart-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 1.65f
    ),
    HAND_CART(
        fileName = "hand_cart-reduced.glb",
        displayName = "Animated Hand Cart",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796661465/hand_cart-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = false,
        stripHeavySkeleton = false,
        targetHeightMeters = 1.35f,
        expectedClipName = "Cart_Pull"
    ),
    VILLAGE_COW(
        fileName = "cow-reduced.glb",
        displayName = "Village Cow",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796661513/cow-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = false,
        stripHeavySkeleton = false,
        targetHeightMeters = 1.48f,
        expectedClipName = "Animation"
    ),
    TREE_ASPEN(
        fileName = "tree_aspen-reduced.glb",
        displayName = "Aspen Tree",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663105/tree_aspen-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 9.5f,
        expectedClipName = "Object_0"
    ),
    TREE_WILLOW(
        fileName = "willow_tree.glb",
        displayName = "Willow Tree",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663159/willow_tree.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 10.5f,
        expectedClipName = "Take 001"
    ),
    TREE_PINK_WIND(
        fileName = "laying_under_a_tree_with_pink_leaves_and_wind.glb",
        displayName = "Pink Blossom Wind Tree",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663171/laying_under_a_tree_with_pink_leaves_and_wind.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 8.2f,
        expectedClipName = "windAction.001"
    ),
    YARD_GRASS(
        fileName = "yard_grass-reduced.glb",
        displayName = "Animated Yard Grass",
        url = "https://res.cloudinary.com/qv3ejner/image/upload/v1796663171/yard_grass-reduced.glb",
        maxTexturePx = 256,
        flattenStatic = true,
        stripHeavySkeleton = true,
        targetHeightMeters = 0.65f,
        expectedClipName = "Object_0"
    )
}

data class CpuMaterial(
    val baseColor: FloatArray = floatArrayOf(1f, 1f, 1f, 1f),
    val metallic: Float = 0f,
    val roughness: Float = 0.6f,
    val textureIndex: Int = -1,
    val doubleSided: Boolean = false,
    val alphaModeMask: Boolean = false
)

/**
 * Interleaved vertex layout:
 * - Static: pos(3) + norm(3) + uv(2) = 8 floats (32 bytes)
 * - Skinned: pos(3) + norm(3) + uv(2) + joints(4) + weights(4) = 16 floats (64 bytes)
 */
class CpuMesh(
    var vertices: FloatArray?,
    var indices: IntArray?,
    val vertexCount: Int,
    val indexCount: Int,
    val materialIndex: Int,
    val isSkinned: Boolean,
    val nodeIndex: Int = -1
)

class GltfNodeData(
    val name: String,
    val children: IntArray,
    val localT: FloatArray,
    val localR: FloatArray,
    val localS: FloatArray,
    val baseMatrix: FloatArray? = null
)

class GltfAnimSampler(
    val times: FloatArray,
    val values: FloatArray,
    val componentsPerKey: Int,
    val isCubicSpline: Boolean
)

class GltfAnimChannel(
    val targetNode: Int,
    val path: String, // "translation", "rotation", "scale"
    val sampler: GltfAnimSampler
)

class GltfAnimClip(
    val name: String,
    val duration: Float,
    val channels: List<GltfAnimChannel>
)

class GltfSkinData(
    val jointNodes: IntArray,
    val inverseBindMatrices: FloatArray // jointCount * 16
)

class LoadedGlbData(
    val assetId: GlbAssetId,
    var textures: ArrayList<Bitmap?>,
    val materials: List<CpuMaterial>,
    val meshes: MutableList<CpuMesh>,
    val nodes: List<GltfNodeData>,
    val rootNodes: IntArray,
    val skin: GltfSkinData?,
    val animations: List<GltfAnimClip>,
    val boundsMin: FloatArray,
    val boundsMax: FloatArray,
    val isSkinned: Boolean,
    val windSwayAmount: Float
) {
    fun freeCpuCaches() {
        textures.forEachIndexed { idx, bmp ->
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
            textures[idx] = null
        }
        textures.clear()
        meshes.forEach {
            it.vertices = null
            it.indices = null
        }
    }
}

class GpuMaterial(
    val baseColor: FloatArray,
    val metallic: Float,
    val roughness: Float,
    val textureId: Int,
    val doubleSided: Boolean,
    val alphaCutoff: Float
)

class GpuMesh(
    val vboId: Int,
    val iboId: Int,
    val indexCount: Int,
    val useIntIndices: Boolean,
    val materialIndex: Int,
    val isSkinned: Boolean,
    val nodeIndex: Int
)

class GpuModel(
    val idName: String,
    val meshes: List<GpuMesh>,
    val materials: List<GpuMaterial>,
    val textureIds: IntArray,
    val nodes: List<GltfNodeData>,
    val rootNodes: IntArray,
    val skin: GltfSkinData?,
    val animations: List<GltfAnimClip>,
    val boundsMin: FloatArray,
    val boundsMax: FloatArray,
    val isSkinned: Boolean,
    val windSwayAmount: Float,
    val autoScaleToGround: Float,
    val groundOffsetY: Float
)
