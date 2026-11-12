package mana.mobile.app.domain

import mana.mobile.app.data.remote.dto.AppConfigDto

/** Qué hace la app al arrancar según `app-config` (arquitectura §5, versión mínima). */
sealed interface StartupDecision {
    /** La versión instalada ya no está soportada: pantalla de actualización obligatoria. */
    data class UpdateRequired(val storeUrl: String) : StartupDecision

    /**
     * Seguir. [config] es `null` si no se pudo consultar `app-config` (por ejemplo, sin conexión):
     * la app no se bloquea por eso.
     */
    data class Continue(val config: AppConfigDto?, val updateAvailable: Boolean) : StartupDecision

    companion object {
        fun from(installedVersion: String, config: AppConfigDto?): StartupDecision {
            if (config == null) return Continue(config = null, updateAvailable = false)
            val installed = SemVer.parse(installedVersion)
            val minimum = SemVer.parse(config.minSupportedVersion)
            val latest = SemVer.parse(config.latestVersion)
            // Si alguna versión no se puede leer, no se bloquea al usuario.
            if (installed != null && minimum != null && installed < minimum) {
                return UpdateRequired(config.storeUrl)
            }
            val updateAvailable = installed != null && latest != null && installed < latest
            return Continue(config, updateAvailable)
        }
    }
}
