package com.magneto.spotyy.mascot

import com.intellij.ide.util.PropertiesComponent
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Mascot preferences, app-wide. Settings → Tools → Spotyy Mascot. */
object MascotSettings {
    private const val ENABLED_KEY = "spotyy.mascot.enabled"
    private const val IMAGE_KEY = "spotyy.mascot.image"
    private const val CHARACTER_KEY = "spotyy.mascot.character"
    private const val SIZE_KEY = "spotyy.mascot.size"
    private const val MOVEMENT_KEY = "spotyy.mascot.movement"

    /** Mascot size in percent of the normal size (same setting and range as VS Code `spotyy.mascot.size`). */
    const val MIN_SIZE = 50
    const val MAX_SIZE = 200
    const val DEFAULT_SIZE = 100
    /** One-click sizes in the settings page. */
    val SIZE_PRESETS = listOf("Small" to 75, "Medium" to 100, "Large" to 140)

    /** Any stored or typed value → a usable size. Pure; unit-tested. */
    fun clampSize(percent: Int): Int = percent.coerceIn(MIN_SIZE, MAX_SIZE)
    /** Larger files are ignored (the chosen character is shown instead), so a huge GIF can't slow the IDE. */
    const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    val IMAGE_EXTENSIONS = setOf("png", "gif", "jpg", "jpeg")

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    var enabled: Boolean
        get() = PropertiesComponent.getInstance().getBoolean(ENABLED_KEY, true)
        set(v) { PropertiesComponent.getInstance().setValue(ENABLED_KEY, v, true); changed() }

    /**
     * Chosen character id ([MascotCharacter.id]) or [MascotCharacter.CUSTOM_ID] for the user's own image.
     * Before characters existed, a non-empty custom image meant "use it", so that's the default then.
     */
    var character: String
        get() = PropertiesComponent.getInstance().getValue(CHARACTER_KEY)
            ?: if (customImage.isNotBlank()) MascotCharacter.CUSTOM_ID else MascotCharacter.DEFAULT.id
        set(v) { PropertiesComponent.getInstance().setValue(CHARACTER_KEY, v); changed() }

    /** The character to draw: the chosen one, or the default if the user's own image is chosen (or unknown). */
    val drawnCharacter: MascotCharacter get() = MascotCharacter.fromId(character) ?: MascotCharacter.DEFAULT

    var sizePercent: Int
        get() = clampSize(PropertiesComponent.getInstance().getInt(SIZE_KEY, DEFAULT_SIZE))
        set(v) { PropertiesComponent.getInstance().setValue(SIZE_KEY, clampSize(v), DEFAULT_SIZE); changed() }

    /** Roaming (walks left and right over the Spotyy widget while dancing, the default) or fixed above its logo. */
    var movement: MascotMovement
        get() = MascotMovement.fromId(PropertiesComponent.getInstance().getValue(MOVEMENT_KEY))
        set(v) { PropertiesComponent.getInstance().setValue(MOVEMENT_KEY, v.id, MascotMovement.DEFAULT.id); changed() }

    /** Absolute path of the user's own PNG/GIF/JPG, used when [character] is [MascotCharacter.CUSTOM_ID]. */
    var customImage: String
        get() = PropertiesComponent.getInstance().getValue(IMAGE_KEY, "")
        set(v) { PropertiesComponent.getInstance().setValue(IMAGE_KEY, v.trim(), ""); changed() }

    /**
     * Dance without music for [PREVIEW_MS], then stop by itself (not saved). Tools → Spotyy: Preview Mascot Dance.
     * It must end on its own: left on, the mascot would keep dancing over a paused song.
     */
    @Volatile var preview: Boolean = false
        set(v) {
            field = v
            val run = ++previewRun
            if (v) com.intellij.util.concurrency.AppExecutorUtil.getAppScheduledExecutorService().schedule(
                { if (previewRun == run && preview) preview = false }, PREVIEW_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
            changed()
        }
    @Volatile private var previewRun = 0

    /** How long a preview dance lasts. */
    const val PREVIEW_MS = 15_000L

    /** Why [path] can't be used, or null if it's fine (or empty). Pure; unit-tested. */
    fun imageProblem(path: String): String? {
        if (path.isBlank()) return null
        val f = File(path.trim())
        return when {
            !f.isFile -> "File not found"
            f.extension.lowercase() !in IMAGE_EXTENSIONS -> "Use a PNG, GIF or JPG image"
            f.length() > MAX_IMAGE_BYTES -> "Image is larger than 8 MB"
            else -> null
        }
    }

    fun addListener(l: () -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }

    private fun changed() = listeners.forEach { it() }
}
