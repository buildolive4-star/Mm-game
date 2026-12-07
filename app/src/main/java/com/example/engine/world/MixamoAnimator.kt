package com.example.engine.glb

import android.opengl.Matrix
import com.example.engine.math.Math3D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class MixamoRigIndices(nodes: List<GltfNodeData>) {
    val hips = findBone(nodes, "hips", "pelvis")
    val spine = findBone(nodes, "spine")
    val spine1 = findBone(nodes, "spine1")
    val spine2 = findBone(nodes, "spine2", "chest")
    val neck = findBone(nodes, "neck")
    val head = findBone(nodes, "head")

    val leftArm = findBone(nodes, "leftarm", "left_arm", "l_upperarm")
    val leftForeArm = findBone(nodes, "leftforearm", "left_forearm", "l_forearm")
    val rightArm = findBone(nodes, "rightarm", "right_arm", "r_upperarm")
    val rightForeArm = findBone(nodes, "rightforearm", "right_forearm", "r_forearm")

    val leftUpLeg = findBone(nodes, "leftupleg", "left_upleg", "l_thigh")
    val leftLeg = findBone(nodes, "leftleg", "left_leg", "l_calf")
    val leftFoot = findBone(nodes, "leftfoot", "left_foot", "l_foot")
    val rightUpLeg = findBone(nodes, "rightupleg", "right_upleg", "r_thigh")
    val rightLeg = findBone(nodes, "rightleg", "right_leg", "r_calf")
    val rightFoot = findBone(nodes, "rightfoot", "right_foot", "r_foot")

    private fun findBone(nodes: List<GltfNodeData>, vararg keys: String): Int {
        for (k in keys) {
            val exact = nodes.indexOfFirst {
                val lower = it.name.lowercase().replace("mixamorig:", "").replace("mixamorig_", "")
                lower == k
            }
            if (exact >= 0) return exact
        }
        for (k in keys) {
            val partial = nodes.indexOfFirst {
                val lower = it.name.lowercase()
                lower.endsWith(k) || lower.contains(k)
            }
            if (partial >= 0) return partial
        }
        return -1
    }
}

class SkeletonEvaluator(private val model: GpuModel) {
    private val nodeCount = model.nodes.size
    private val localTs = Array(nodeCount) { i -> model.nodes[i].localT.copyOf() }
    private val localRs = Array(nodeCount) { i -> model.nodes[i].localR.copyOf() }
    private val localSs = Array(nodeCount) { i -> model.nodes[i].localS.copyOf() }
    val worldMatrices = Array(nodeCount) { FloatArray(16).apply { Matrix.setIdentityM(this, 0) } }
    val jointMatrices = FloatArray(80 * 16).apply {
        for (j in 0 until 80) Matrix.setIdentityM(this, j * 16)
    }

    private val tempLocal = FloatArray(16)
    private val tempMul = FloatArray(16)
    private val tempQuat = FloatArray(4)
    private val addQuat = FloatArray(4)
    private val mixamoRig = if (nodeCount > 0) MixamoRigIndices(model.nodes) else null

    fun evaluateGltfClip(clip: GltfAnimClip?, timeSec: Float) {
        if (nodeCount == 0) return
        resetToRestPose()
        if (clip != null && clip.duration > 0f) {
            val t = timeSec % clip.duration
            for (ch in clip.channels) {
                val nodeIdx = ch.targetNode
                if (nodeIdx !in 0 until nodeCount) continue
                sampleChannel(ch.sampler, t, ch.path, nodeIdx)
            }
        }
        updateWorldAndJoints()
    }

    fun evaluateMixamoProcedural(
        timeSec: Float,
        speedMps: Float,
        isGrounded: Boolean,
        verticalVel: Float
    ) {
        if (nodeCount == 0) return
        resetToRestPose()
        val rig = mixamoRig ?: return

        val runFactor = Math3D.clamp(speedMps / 6.5f, 0f, 1f)
        val strideFreq = if (speedMps > 3.8f) 9.8f else 6.8f
        val phase = timeSec * strideFreq

        // Idle breathing when nearly still
        val idleWeight = 1f - Math3D.clamp(speedMps / 0.8f, 0f, 1f)
        val breath = sin(timeSec * 2.1f) * 0.032f * idleWeight

        if (!isGrounded) {
            // Dynamic athletic jump pose!
            val lift = Math3D.clamp((verticalVel + 6f) / 12f, 0f, 1f)
            applyBoneOffset(rig.spine, -0.14f, 0f, 0f)
            applyBoneOffset(rig.spine2, 0.10f, 0f, 0f)
            applyBoneOffset(rig.leftUpLeg, -0.68f * lift - 0.25f, 0f, 0.08f)
            applyBoneOffset(rig.leftLeg, 0.92f * lift + 0.25f, 0f, 0f)
            applyBoneOffset(rig.rightUpLeg, -0.34f * lift - 0.12f, 0f, -0.08f)
            applyBoneOffset(rig.rightLeg, 0.55f * lift + 0.18f, 0f, 0f)
            applyBoneOffset(rig.leftArm, -0.45f * lift, 0f, 0.55f)
            applyBoneOffset(rig.rightArm, -0.45f * lift, 0f, -0.55f)
            applyBoneOffset(rig.leftForeArm, -0.35f, 0f, 0f)
            applyBoneOffset(rig.rightForeArm, -0.35f, 0f, 0f)
        } else {
            val legAmp = 0.62f * runFactor
            val armAmp = 0.54f * runFactor
            val s = sin(phase)
            val c = cos(phase)

            // Hips vertical bob & gentle torso yaw counter-twist
            if (rig.hips in 0 until nodeCount) {
                val bob = abs(s) * 0.045f * runFactor
                localTs[rig.hips][1] += bob
                applyBoneOffset(rig.hips, 0.04f * runFactor, -s * 0.07f * runFactor, 0f)
            }

            applyBoneOffset(rig.spine, breath + 0.08f * runFactor, s * 0.08f * runFactor, 0f)
            applyBoneOffset(rig.spine2, breath * 0.8f, s * 0.10f * runFactor, 0f)
            applyBoneOffset(rig.head, -breath * 0.6f, -s * 0.04f * runFactor, 0f)

            // Legs + knees
            applyBoneOffset(rig.leftUpLeg, s * legAmp, 0f, 0f)
            applyBoneOffset(rig.rightUpLeg, -s * legAmp, 0f, 0f)
            val leftKnee = max(0f, -c * 0.72f * runFactor)
            val rightKnee = max(0f, c * 0.72f * runFactor)
            applyBoneOffset(rig.leftLeg, leftKnee, 0f, 0f)
            applyBoneOffset(rig.rightLeg, rightKnee, 0f, 0f)

            // Arms swing opposite to legs + natural rest angle
            val restSwing = sin(timeSec * 1.8f) * 0.03f * idleWeight
            applyBoneOffset(rig.leftArm, -s * armAmp + restSwing, 0f, 0.10f)
            applyBoneOffset(rig.rightArm, s * armAmp - restSwing, 0f, -0.10f)
            applyBoneOffset(rig.leftForeArm, -0.18f - max(0f, -s) * 0.35f * runFactor, 0f, 0f)
            applyBoneOffset(rig.rightForeArm, -0.18f - max(0f, s) * 0.35f * runFactor, 0f, 0f)
        }

        updateWorldAndJoints()
    }

    private fun applyBoneOffset(nodeIdx: Int, pitch: Float, yaw: Float, roll: Float) {
        if (nodeIdx !in 0 until nodeCount) return
        if (abs(pitch) < 1e-4f && abs(yaw) < 1e-4f && abs(roll) < 1e-4f) return
        Math3D.eulerToQuat(pitch, yaw, roll, addQuat)
        val base = localRs[nodeIdx]
        Math3D.mulQuat(base[0], base[1], base[2], base[3], addQuat[0], addQuat[1], addQuat[2], addQuat[3], tempQuat)
        base[0] = tempQuat[0]; base[1] = tempQuat[1]; base[2] = tempQuat[2]; base[3] = tempQuat[3]
    }

    private fun resetToRestPose() {
        for (i in 0 until nodeCount) {
            val n = model.nodes[i]
            System.arraycopy(n.localT, 0, localTs[i], 0, 3)
            System.arraycopy(n.localR, 0, localRs[i], 0, 4)
            System.arraycopy(n.localS, 0, localSs[i], 0, 3)
        }
    }

    private fun sampleChannel(sampler: GltfAnimSampler, t: Float, path: String, nodeIdx: Int) {
        val times = sampler.times
        if (times.isEmpty()) return
        val lastIdx = times.size - 1
        var k0 = 0
        var k1 = 0
        var alpha = 0f

        if (t <= times[0] || times.size == 1) {
            k0 = 0; k1 = 0; alpha = 0f
        } else if (t >= times[lastIdx]) {
            k0 = lastIdx; k1 = lastIdx; alpha = 0f
        } else {
            // Binary search keyframe
            var lo = 0
            var hi = lastIdx
            while (lo < hi - 1) {
                val mid = (lo + hi) ushr 1
                if (times[mid] <= t) lo = mid else hi = mid
            }
            k0 = lo
            k1 = min(lastIdx, lo + 1)
            val dt = max(1e-5f, times[k1] - times[k0])
            alpha = Math3D.clamp((t - times[k0]) / dt, 0f, 1f)
        }

        val stride = if (sampler.isCubicSpline) sampler.componentsPerKey * 3 else sampler.componentsPerKey
        val offsetComp = if (sampler.isCubicSpline) sampler.componentsPerKey else 0
        val i0 = k0 * stride + offsetComp
        val i1 = k1 * stride + offsetComp

        when (path) {
            "translation" -> {
                val dst = localTs[nodeIdx]
                for (c in 0 until 3) {
                    dst[c] = Math3D.lerp(sampler.values[i0 + c], sampler.values[i1 + c], alpha)
                }
            }
            "scale" -> {
                val dst = localSs[nodeIdx]
                for (c in 0 until 3) {
                    dst[c] = Math3D.lerp(sampler.values[i0 + c], sampler.values[i1 + c], alpha)
                }
            }
            "rotation" -> {
                val dst = localRs[nodeIdx]
                Math3D.slerpQuat(
                    sampler.values[i0], sampler.values[i0 + 1], sampler.values[i0 + 2], sampler.values[i0 + 3],
                    sampler.values[i1], sampler.values[i1 + 1], sampler.values[i1 + 2], sampler.values[i1 + 3],
                    alpha,
                    dst
                )
            }
        }
    }

    private fun updateWorldAndJoints() {
        fun dfs(idx: Int, parentMat: FloatArray?) {
            if (idx !in 0 until nodeCount) return
            val n = model.nodes[idx]
            if (n.baseMatrix != null && model.skin == null) {
                System.arraycopy(n.baseMatrix, 0, tempLocal, 0, 16)
            } else {
                Math3D.composeTRS(
                    tempLocal,
                    localTs[idx][0], localTs[idx][1], localTs[idx][2],
                    localRs[idx][0], localRs[idx][1], localRs[idx][2], localRs[idx][3],
                    localSs[idx][0], localSs[idx][1], localSs[idx][2]
                )
            }
            if (parentMat != null) {
                Matrix.multiplyMM(worldMatrices[idx], 0, parentMat, 0, tempLocal, 0)
            } else {
                System.arraycopy(tempLocal, 0, worldMatrices[idx], 0, 16)
            }
            for (c in n.children) dfs(c, worldMatrices[idx])
        }
        for (r in model.rootNodes) dfs(r, null)

        val skin = model.skin ?: return
        val count = min(80, skin.jointNodes.size)
        for (j in 0 until count) {
            val jNode = skin.jointNodes[j]
            if (jNode in 0 until nodeCount) {
                System.arraycopy(skin.inverseBindMatrices, j * 16, tempMul, 0, 16)
                Matrix.multiplyMM(jointMatrices, j * 16, worldMatrices[jNode], 0, tempMul, 0)
            }
        }
    }
}
