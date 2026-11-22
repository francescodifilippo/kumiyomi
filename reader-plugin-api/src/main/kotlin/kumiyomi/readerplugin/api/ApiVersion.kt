package kumiyomi.readerplugin.api

/**
 * A reader plugin API version. A minor version adds to the API, a major version breaks it.
 */
data class ApiVersion(val major: Int, val minor: Int) : Comparable<ApiVersion> {

    override fun compareTo(other: ApiVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor })

    override fun toString(): String = "$major.$minor"

    companion object {
        /** The version of this module, which is the version the app implements. */
        val CURRENT = ApiVersion(1, 0)

        /** Parses `major.minor`, or returns null when [value] isn't in that form. */
        fun parse(value: String): ApiVersion? {
            val parts = value.trim().split('.')
            if (parts.size != 2) return null
            val major = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val minor = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return ApiVersion(major, minor)
        }
    }
}
