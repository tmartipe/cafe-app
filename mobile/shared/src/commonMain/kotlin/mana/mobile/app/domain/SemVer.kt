package mana.mobile.app.domain

/**
 * Versión semántica MAJOR.MINOR.PATCH. El sufijo (`-dev`, `+build`) se ignora al comparar: un build
 * `0.1.0-dev` cuenta como `0.1.0`, así los builds de desarrollo no quedan bloqueados por la versión mínima.
 */
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""^(\d+)\.(\d+)\.(\d+)(?:[-+][0-9A-Za-z.-]+)?$""")

        fun parse(value: String): SemVer? {
            val match = PATTERN.matchEntire(value.trim()) ?: return null
            val (major, minor, patch) = match.destructured
            return SemVer(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}
