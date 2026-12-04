package io.github.aimindseye.tenseven.cosgrove.core

/** Which colours Cosgrove uses. Both follow the phone's light or dark setting. */
enum class Appearance {
    /** The phone's own colours (Material You, from the wallpaper). */
    Phone,

    /** TenSeven's black with the blue accent. */
    TenSeven,
    ;

    companion object {
        fun byName(name: String?): Appearance = entries.firstOrNull { it.name == name } ?: Phone
    }
}
