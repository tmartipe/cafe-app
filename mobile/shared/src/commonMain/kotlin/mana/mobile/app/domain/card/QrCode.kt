package mana.mobile.app.domain.card

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Nivel de corrección de errores. `bits` es el valor del formato (ISO/IEC 18004). */
enum class QrEcc(internal val bits: Int, internal val index: Int) { L(1, 0), M(0, 1), Q(3, 2), H(2, 3) }

/**
 * Código QR en modo byte (UTF-8), generado en `commonMain` para que Android e iOS dibujen exactamente lo mismo sin
 * dependencias por plataforma (PTS-NF3: corrección M). Sigue el algoritmo de ISO/IEC 18004 en la forma de la
 * implementación de referencia de Project Nayuki (MIT): elige la versión más chica que alcance y la máscara de
 * menor penalidad.
 *
 * @property size lado en módulos (sin la zona silenciosa de 4 módulos, que dibuja quien lo muestre)
 */
class QrCode private constructor(val version: Int, val ecc: QrEcc, val size: Int, private val modules: Array<BooleanArray>) {

    /** `true` si el módulo (x, y) es oscuro. */
    operator fun get(x: Int, y: Int): Boolean = modules[y][x]

    var mask: Int = -1
        private set

    companion object {
        const val MIN_VERSION = 1
        const val MAX_VERSION = 40

        fun encode(text: String, ecc: QrEcc = QrEcc.M): QrCode {
            val data = text.encodeToByteArray()
            var version = MIN_VERSION
            while (true) {
                val countBits = if (version <= 9) 8 else 16
                if (4 + countBits + 8 * data.size <= dataCodewords(version, ecc) * 8) break
                version++
                require(version <= MAX_VERSION) { "El texto no entra en un código QR" }
            }
            val bits = BitBuffer()
            bits.append(0x4, 4) // modo byte
            bits.append(data.size, if (version <= 9) 8 else 16)
            data.forEach { bits.append(it.toInt() and 0xff, 8) }
            val capacity = dataCodewords(version, ecc) * 8
            bits.append(0, min(4, capacity - bits.size))
            bits.append(0, (8 - bits.size % 8) % 8)
            var pad = 0xEC
            while (bits.size < capacity) {
                bits.append(pad, 8)
                pad = pad xor 0xEC xor 0x11
            }
            val codewords = IntArray(bits.size / 8) { i -> (0 until 8).fold(0) { acc, j -> (acc shl 1) or bits[i * 8 + j] } }
            val size = version * 4 + 17
            return QrCode(version, ecc, size, Array(size) { BooleanArray(size) }).apply { build(codewords) }
        }

        internal fun rawDataModules(version: Int): Int {
            var result = (16 * version + 128) * version + 64
            if (version >= 2) {
                val numAlign = version / 7 + 2
                result -= (25 * numAlign - 10) * numAlign - 55
                if (version >= 7) result -= 36
            }
            return result
        }

        internal fun dataCodewords(version: Int, ecc: QrEcc): Int =
            rawDataModules(version) / 8 - ECC_CODEWORDS_PER_BLOCK[ecc.index][version] * NUM_ERROR_CORRECTION_BLOCKS[ecc.index][version]

        // Tablas de ISO/IEC 18004 (índice 0 sin uso), por nivel L, M, Q, H.
        private val ECC_CODEWORDS_PER_BLOCK = arrayOf(
            intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
            intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        )
        private val NUM_ERROR_CORRECTION_BLOCKS = arrayOf(
            intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
            intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
            intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
            intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81),
        )

        private fun gfMultiply(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = ((z shl 1) xor ((z ushr 7) * 0x11D)) and 0xff
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }

        private fun reedSolomonDivisor(degree: Int): IntArray {
            val result = IntArray(degree)
            result[degree - 1] = 1
            var root = 1
            repeat(degree) {
                for (j in 0 until degree) {
                    result[j] = gfMultiply(result[j], root)
                    if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
                }
                root = gfMultiply(root, 0x02)
            }
            return result
        }

        private fun reedSolomonRemainder(data: IntArray, divisor: IntArray): IntArray {
            val result = IntArray(divisor.size)
            for (b in data) {
                val factor = b xor result[0]
                for (i in 0 until result.size - 1) result[i] = result[i + 1]
                result[result.size - 1] = 0
                for (i in result.indices) result[i] = result[i] xor gfMultiply(divisor[i], factor)
            }
            return result
        }
    }

    private val isFunction = Array(size) { BooleanArray(size) }

    private fun build(dataCodewords: IntArray) {
        drawFunctionPatterns()
        drawCodewords(addEccAndInterleave(dataCodewords))
        var best = 0
        var bestPenalty = Int.MAX_VALUE
        for (m in 0 until 8) {
            applyMask(m)
            drawFormatBits(m)
            val penalty = penaltyScore()
            if (penalty < bestPenalty) {
                best = m
                bestPenalty = penalty
            }
            applyMask(m) // XOR: deshace la máscara
        }
        applyMask(best)
        drawFormatBits(best)
        mask = best
    }

    private fun setFunction(x: Int, y: Int, dark: Boolean) {
        modules[y][x] = dark
        isFunction[y][x] = true
    }

    private fun drawFunctionPatterns() {
        for (i in 0 until size) {
            setFunction(6, i, i % 2 == 0)
            setFunction(i, 6, i % 2 == 0)
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)
        val positions = alignmentPositions()
        val n = positions.size
        for (i in 0 until n) {
            for (j in 0 until n) {
                if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                drawAlignment(positions[i], positions[j])
            }
        }
        drawFormatBits(0) // reserva los módulos; el valor real se escribe al elegir la máscara
        drawVersion()
    }

    private fun drawFinder(x: Int, y: Int) {
        for (dy in -4..4) for (dx in -4..4) {
            val dist = max(abs(dx), abs(dy))
            val xx = x + dx
            val yy = y + dy
            if (xx in 0 until size && yy in 0 until size) setFunction(xx, yy, dist != 2 && dist != 4)
        }
    }

    private fun drawAlignment(x: Int, y: Int) {
        for (dy in -2..2) for (dx in -2..2) setFunction(x + dx, y + dy, max(abs(dx), abs(dy)) != 1)
    }

    private fun alignmentPositions(): IntArray {
        if (version == 1) return IntArray(0)
        val numAlign = version / 7 + 2
        val step = if (version == 32) 26 else (version * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2
        val result = IntArray(numAlign)
        result[0] = 6
        var pos = size - 7
        for (i in numAlign - 1 downTo 1) {
            result[i] = pos
            pos -= step
        }
        return result
    }

    private fun drawFormatBits(mask: Int) {
        val data = (ecc.bits shl 3) or mask
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412
        fun bit(i: Int) = ((bits ushr i) and 1) != 0
        for (i in 0..5) setFunction(8, i, bit(i))
        setFunction(8, 7, bit(6))
        setFunction(8, 8, bit(7))
        setFunction(7, 8, bit(8))
        for (i in 9 until 15) setFunction(14 - i, 8, bit(i))
        for (i in 0 until 8) setFunction(size - 1 - i, 8, bit(i))
        for (i in 8 until 15) setFunction(8, size - 15 + i, bit(i))
        setFunction(8, size - 8, true) // módulo oscuro fijo
    }

    private fun drawVersion() {
        if (version < 7) return
        var rem = version
        repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val bit = ((bits ushr i) and 1) != 0
            val a = size - 11 + i % 3
            val b = i / 3
            setFunction(a, b, bit)
            setFunction(b, a, bit)
        }
    }

    private fun addEccAndInterleave(data: IntArray): IntArray {
        val numBlocks = NUM_ERROR_CORRECTION_BLOCKS[ecc.index][version]
        val blockEccLen = ECC_CODEWORDS_PER_BLOCK[ecc.index][version]
        val rawCodewords = rawDataModules(version) / 8
        val numShortBlocks = numBlocks - rawCodewords % numBlocks
        val shortBlockLen = rawCodewords / numBlocks
        val divisor = reedSolomonDivisor(blockEccLen)
        val blocks = ArrayList<IntArray>(numBlocks)
        var k = 0
        for (i in 0 until numBlocks) {
            val length = shortBlockLen - blockEccLen + if (i < numShortBlocks) 0 else 1
            val dat = data.copyOfRange(k, k + length)
            k += length
            val eccBytes = reedSolomonRemainder(dat, divisor)
            val padded = if (i < numShortBlocks) dat + 0 else dat
            blocks.add(padded + eccBytes)
        }
        val result = ArrayList<Int>(rawCodewords)
        for (i in blocks[0].indices) {
            for (j in 0 until numBlocks) {
                if (i != shortBlockLen - blockEccLen || j >= numShortBlocks) result.add(blocks[j][i])
            }
        }
        return result.toIntArray()
    }

    private fun drawCodewords(data: IntArray) {
        var i = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && i < data.size * 8) {
                        modules[y][x] = ((data[i ushr 3] ushr (7 - (i and 7))) and 1) != 0
                        i++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(mask: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            val invert = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                else -> ((x + y) % 2 + x * y % 3) % 2 == 0
            }
            if (invert && !isFunction[y][x]) modules[y][x] = !modules[y][x]
        }
    }

    /** Penalidad de ISO/IEC 18004 §7.8.3: rachas, bloques 2×2, patrones parecidos a un finder y balance. */
    private fun penaltyScore(): Int {
        var penalty = 0
        val finderLike = booleanArrayOf(true, false, true, true, true, false, true)
        fun scoreLine(line: BooleanArray) {
            var run = 1
            for (k in 1..size) {
                if (k < size && line[k] == line[k - 1]) {
                    run++
                } else {
                    if (run >= 5) penalty += 3 + run - 5
                    run = 1
                }
            }
            for (k in 0..size - 7) {
                if ((0 until 7).all { line[k + it] == finderLike[it] }) {
                    val before = k >= 4 && (k - 4 until k).none { line[it] }
                    val after = k + 11 <= size && (k + 7 until k + 11).none { line[it] }
                    if (before || after) penalty += 40
                }
            }
        }
        for (y in 0 until size) scoreLine(modules[y])
        for (x in 0 until size) scoreLine(BooleanArray(size) { modules[it][x] })
        for (y in 0 until size - 1) for (x in 0 until size - 1) {
            val c = modules[y][x]
            if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) penalty += 3
        }
        val dark = modules.sumOf { row -> row.count { it } }
        val total = size * size
        val k = (abs(dark * 20 - total * 10) + total - 1) / total - 1
        return penalty + k * 10
    }
}

/** Bits en orden, para armar el flujo de datos del QR. */
private class BitBuffer {
    private val bits = ArrayList<Int>()
    val size: Int get() = bits.size

    operator fun get(index: Int): Int = bits[index]

    fun append(value: Int, length: Int) {
        for (i in length - 1 downTo 0) bits.add((value ushr i) and 1)
    }
}
