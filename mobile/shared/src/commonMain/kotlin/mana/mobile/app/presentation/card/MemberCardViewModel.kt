package mana.mobile.app.presentation.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.domain.card.QrCode
import mana.mobile.app.domain.card.QrEcc
import mana.mobile.app.domain.card.Totp

/** Estado de "Mi tarjeta". `qr` es `null` si no hay secreto en este dispositivo (hay que volver a iniciar sesión). */
data class MemberCardUiState(
    val memberNumber: Long? = null,
    val firstName: String = "",
    val qr: QrCode? = null,
    /** Segundos que le quedan al código actual (PTS-R1: rota cada 30 s). */
    val secondsLeft: Int = Totp.STEP_SECONDS.toInt(),
)

/**
 * "Mi tarjeta" (SCRUM-72, PTS-R1): recalcula el QR cuando cambia el paso TOTP y actualiza la cuenta regresiva cada
 * segundo. Todo local: no usa la red.
 */
class MemberCardViewModel(
    private val session: SessionRepository,
    private val now: () -> Long = ::systemEpochSeconds,
) : ViewModel() {

    private val _state = MutableStateFlow(MemberCardUiState())
    val state: StateFlow<MemberCardUiState> = _state.asStateFlow()

    init {
        val card = session.memberCard()
        if (card == null) {
            _state.value = MemberCardUiState(memberNumber = null)
        } else {
            viewModelScope.launch {
                var lastStep = Long.MIN_VALUE
                while (isActive) {
                    val seconds = now()
                    val step = Totp.step(seconds)
                    val qr = if (step != lastStep) QrCode.encode(card.payload(seconds), QrEcc.M) else _state.value.qr
                    lastStep = step
                    _state.value = MemberCardUiState(card.memberNumber, card.firstName, qr, Totp.secondsLeft(seconds))
                    delay(1_000)
                }
            }
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun systemEpochSeconds(): Long = Clock.System.now().epochSeconds
