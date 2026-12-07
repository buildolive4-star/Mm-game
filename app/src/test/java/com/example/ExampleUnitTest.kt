package com.example

import com.example.data.MateriaMedicaCatalog
import com.example.data.PlayerProgressState
import com.example.engine.glb.GlbAssetId
import com.example.engine.math.AabbCollider
import com.example.engine.math.Math3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun glbCatalog_containsAllRequiredAssets_andTextureCaps() {
        assertEquals(15, GlbAssetId.entries.size)
        assertEquals(384, GlbAssetId.HERO_ARYAVEER.maxTexturePx)
        GlbAssetId.entries.filter { it != GlbAssetId.HERO_ARYAVEER }.forEach { asset ->
            assertEquals(256, asset.maxTexturePx)
        }
        assertTrue(GlbAssetId.HOUSE_ABANDONED.flattenStatic)
        assertTrue(GlbAssetId.TREE_WILLOW.flattenStatic)
        assertTrue(GlbAssetId.TREE_PINK_WIND.stripHeavySkeleton)
    }

    @Test
    fun mission01_progressionAndLevelCalculation() {
        val initial = PlayerProgressState()
        assertEquals(1, initial.level)
        assertEquals(0, initial.completedCount)
        assertFalse(initial.isMission01Complete)

        val completed = PlayerProgressState(
            xp = 450,
            exploredSquare = true,
            locatedAshram = true,
            spokeRishiVedant = true,
            collectedScroll01 = true,
            rangTempleBell = true,
            missionBonusAwarded = true
        )
        assertEquals(5, completed.completedCount)
        assertTrue(completed.isMission01Complete)
        assertEquals(4, completed.level)
        assertEquals(5, MateriaMedicaCatalog.defaultTasks.size)
        assertEquals("Aconitum napellus L.", MateriaMedicaCatalog.aconitumEntry.scientificName)
    }

    @Test
    fun aabbCollision_pushesPlayerOut() {
        val out = FloatArray(2)
        val box = AabbCollider(-5f, 5f, -5f, 5f)
        val hit = Math3D.resolveAabbCircle(5.2f, 0f, 0.5f, box, out)
        assertTrue(hit)
        assertEquals(5.5f, out[0], 0.01f)
    }
}
