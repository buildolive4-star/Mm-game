package com.example.engine.math

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz; return this
    }

    fun copyFrom(o: Vec3): Vec3 {
        x = o.x; y = o.y; z = o.z; return this
    }

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthXZ(): Float = sqrt(x * x + z * z)
}

data class AabbCollider(
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float
)

data class CircleCollider(
    val cx: Float,
    val cz: Float,
    val radius: Float
)

object Math3D {
    fun clamp(v: Float, minV: Float, maxV: Float): Float = max(minV, min(maxV, v))

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun lerpAngle(fromRad: Float, toRad: Float, t: Float): Float {
        var diff = (toRad - fromRad) % (2f * Math.PI.toFloat())
        if (diff > Math.PI.toFloat()) diff -= 2f * Math.PI.toFloat()
        if (diff < -Math.PI.toFloat()) diff += 2f * Math.PI.toFloat()
        return fromRad + diff * t
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun composeTRS(
        out: FloatArray,
        tx: Float, ty: Float, tz: Float,
        qx: Float, qy: Float, qz: Float, qw: Float,
        sx: Float, sy: Float, sz: Float
    ) {
        val x2 = qx + qx
        val y2 = qy + qy
        val z2 = qz + qz
        val xx = qx * x2
        val xy = qx * y2
        val xz = qx * z2
        val yy = qy * y2
        val yz = qy * z2
        val zz = qz * z2
        val wx = qw * x2
        val wy = qw * y2
        val wz = qw * z2

        out[0] = (1f - (yy + zz)) * sx
        out[1] = (xy + wz) * sx
        out[2] = (xz - wy) * sx
        out[3] = 0f

        out[4] = (xy - wz) * sy
        out[5] = (1f - (xx + zz)) * sy
        out[6] = (yz + wx) * sy
        out[7] = 0f

        out[8] = (xz + wy) * sz
        out[9] = (yz - wx) * sz
        out[10] = (1f - (xx + yy)) * sz
        out[11] = 0f

        out[12] = tx
        out[13] = ty
        out[14] = tz
        out[15] = 1f
    }

    fun eulerToQuat(pitchRad: Float, yawRad: Float, rollRad: Float, outQuat: FloatArray) {
        val cy = cos(yawRad * 0.5f)
        val sy = sin(yawRad * 0.5f)
        val cp = cos(pitchRad * 0.5f)
        val sp = sin(pitchRad * 0.5f)
        val cr = cos(rollRad * 0.5f)
        val sr = sin(rollRad * 0.5f)

        outQuat[3] = cr * cp * cy + sr * sp * sy // w
        outQuat[0] = sr * cp * cy - cr * sp * sy // x
        outQuat[1] = cr * sp * cy + sr * cp * sy // y
        outQuat[2] = cr * cp * sy - sr * sp * cy // z
    }

    fun slerpQuat(
        ax: Float, ay: Float, az: Float, aw: Float,
        bxIn: Float, byIn: Float, bzIn: Float, bwIn: Float,
        t: Float,
        out: FloatArray
    ) {
        var bx = bxIn
        var by = byIn
        var bz = bzIn
        var bw = bwIn
        var dot = ax * bx + ay * by + az * bz + aw * bw
        if (dot < 0f) {
            dot = -dot
            bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        val k0: Float
        val k1: Float
        if (dot > 0.9995f) {
            k0 = 1f - t
            k1 = t
        } else {
            val theta0 = acos(clamp(dot, -1f, 1f))
            val sinTheta0 = sin(theta0)
            val theta = theta0 * t
            val sinTheta = sin(theta)
            k0 = cos(theta) - dot * sinTheta / sinTheta0
            k1 = sinTheta / sinTheta0
        }
        val rx = ax * k0 + bx * k1
        val ry = ay * k0 + by * k1
        val rz = az * k0 + bz * k1
        val rw = aw * k0 + bw * k1
        val invLen = 1f / max(1e-6f, sqrt(rx * rx + ry * ry + rz * rz + rw * rw))
        out[0] = rx * invLen
        out[1] = ry * invLen
        out[2] = rz * invLen
        out[3] = rw * invLen
    }

    fun mulQuat(
        ax: Float, ay: Float, az: Float, aw: Float,
        bx: Float, by: Float, bz: Float, bw: Float,
        out: FloatArray
    ) {
        out[0] = aw * bx + ax * bw + ay * bz - az * by
        out[1] = aw * by - ax * bz + ay * bw + az * bx
        out[2] = aw * bz + ax * by - ay * bx + az * bw
        out[3] = aw * bw - ax * bx - ay * by - az * bz
    }

    fun resolveAabbCircle(x: Float, z: Float, radius: Float, box: AabbCollider, outPos: FloatArray): Boolean {
        val closestX = clamp(x, box.minX, box.maxX)
        val closestZ = clamp(z, box.minZ, box.maxZ)
        val dx = x - closestX
        val dz = z - closestZ
        val distSq = dx * dx + dz * dz
        if (distSq >= radius * radius) return false

        if (distSq > 1e-6f) {
            val dist = sqrt(distSq)
            val push = radius - dist
            outPos[0] = x + (dx / dist) * push
            outPos[1] = z + (dz / dist) * push
        } else {
            val left = abs(x - box.minX)
            val right = abs(box.maxX - x)
            val top = abs(z - box.minZ)
            val bottom = abs(box.maxZ - z)
            val minPen = min(min(left, right), min(top, bottom))
            when (minPen) {
                left -> { outPos[0] = box.minX - radius; outPos[1] = z }
                right -> { outPos[0] = box.maxX + radius; outPos[1] = z }
                top -> { outPos[0] = x; outPos[1] = box.minZ - radius }
                else -> { outPos[0] = x; outPos[1] = box.maxZ + radius }
            }
        }
        return true
    }

    fun resolveCircleCollision(x: Float, z: Float, r1: Float, c: CircleCollider, outPos: FloatArray): Boolean {
        val dx = x - c.cx
        val dz = z - c.cz
        val minDist = r1 + c.radius
        val distSq = dx * dx + dz * dz
        if (distSq >= minDist * minDist) return false
        val dist = max(1e-4f, sqrt(distSq))
        val push = minDist - dist
        outPos[0] = x + (dx / dist) * push
        outPos[1] = z + (dz / dist) * push
        return true
    }

    fun setLookAt(
        rm: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float
    ) {
        Matrix.setLookAtM(rm, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, 0f, 1f, 0f)
    }

    fun angleDiff(a: Float, b: Float): Float = atan2(sin(a - b), cos(a - b))
}
