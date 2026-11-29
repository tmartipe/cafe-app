package mana.mobile.app.ui.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import mana.mobile.app.KeepScreenBright
import mana.mobile.app.domain.card.QrCode
import mana.mobile.app.domain.card.Totp
import mana.mobile.app.presentation.card.MemberCardUiState
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.back
import mana.mobile.app.resources.card_hint
import mana.mobile.app.resources.card_member_number
import mana.mobile.app.resources.card_no_secret
import mana.mobile.app.resources.card_qr_description
import mana.mobile.app.resources.card_renews_in
import mana.mobile.app.resources.card_title
import mana.mobile.app.ui.theme.ManaColors
import org.jetbrains.compose.resources.stringResource

/**
 * "Mi tarjeta" (SCRUM-72): QR rotativo para mostrar en caja (PTS-R1, NF3), barra de 30 s, número de socio de respaldo
 * y brillo al máximo mientras está abierta (PTS-R2). Funciona sin conexión.
 */
@Composable
fun MemberCardScreen(state: MemberCardUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    KeepScreenBright()
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) { Text(stringResource(Res.string.back)) }
        Text(stringResource(Res.string.card_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(Res.string.card_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        val qr = state.qr
        if (qr == null || state.memberNumber == null) {
            Text(stringResource(Res.string.card_no_secret), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            return@Column
        }

        val description = stringResource(Res.string.card_qr_description)
        // El QR va siempre oscuro sobre blanco, también en tema oscuro: es lo que leen los lectores (PTS-NF3).
        Box(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(ManaColors.Blanco, RoundedCornerShape(16.dp))
                .padding(12.dp)
                .semantics { contentDescription = description },
        ) {
            QrImage(qr, Modifier.fillMaxSize())
        }

        LinearProgressIndicator(
            progress = { state.secondsLeft / Totp.STEP_SECONDS.toFloat() },
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
        )
        Text(
            stringResource(Res.string.card_renews_in, state.secondsLeft),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(Res.string.card_member_number, state.memberNumber.toString()),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

/** Dibuja los módulos con la zona silenciosa de 4 módulos que pide el estándar. */
@Composable
private fun QrImage(qr: QrCode, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val quiet = 4
        val cells = qr.size + quiet * 2
        val cell = size.minDimension / cells
        for (y in 0 until qr.size) for (x in 0 until qr.size) {
            if (qr[x, y]) {
                // +0.5 px para que no queden líneas entre módulos por redondeo
                drawRect(
                    color = ManaColors.Negro,
                    topLeft = Offset((x + quiet) * cell, (y + quiet) * cell),
                    size = Size(cell + 0.5f, cell + 0.5f),
                )
            }
        }
    }
}
