package mana.mobile.app.domain.card

import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.test.Test
import kotlin.test.assertEquals

/** PTS-NF3: el QR propio lo decodifica ZXing (el lector de referencia), con corrección M y en distintas versiones. */
class QrCodeTest {

    private fun decode(qr: QrCode) = Decoder().decode(
        BitMatrix(qr.size).apply {
            for (y in 0 until qr.size) for (x in 0 until qr.size) if (qr[x, y]) set(x, y)
        },
    )

    @Test
    fun memberCodeDecodesWithEccM() {
        val text = "CAFE1:0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b:482913"
        val qr = QrCode.encode(text, QrEcc.M)

        val result = decode(qr)

        assertEquals(text, result.text)
        assertEquals(ErrorCorrectionLevel.M.name, result.ecLevel)
        assertEquals(4, qr.version) // 49 bytes con corrección M entran en la versión 4 (33×33)
    }

    @Test
    fun decodesAcrossVersionsAndLevels() {
        val lengths = listOf(1, 10, 17, 30, 55, 80, 120, 200, 300, 500)
        for (ecc in QrEcc.entries) {
            for (length in lengths) {
                val text = (0 until length).joinToString("") { ('a' + it % 26).toString() }
                val qr = QrCode.encode(text, ecc)
                assertEquals(text, decode(qr).text, "largo=$length ecc=$ecc versión=${qr.version}")
            }
        }
    }

    @Test
    fun utf8Text() {
        val text = "Maná · café & juegos ☕"
        assertEquals(text, decode(QrCode.encode(text)).text)
    }
}
