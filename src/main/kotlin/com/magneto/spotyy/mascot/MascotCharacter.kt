package com.magneto.spotyy.mascot

import java.awt.Color

/**
 * Spotyy's mascot characters. All original designs: round, fluffy, big-eyed and in green headphones.
 * [id] is what gets saved (same ids as the VS Code setting `spotyy.mascot.character`), so don't change it.
 * Colours and shapes are mirrored in vscode/media/mascot.js.
 */
enum class MascotCharacter(val id: String, val displayName: String, val animal: String, val look: MascotLook) {
    TOFFEE("bear", "Toffee", "bear", MascotLook(
        fur = Color(0xD2A57A), shade = Color(0xAE7F55), outline = Color(0x6E4B33), earInner = Color(0xF0CFAE),
        ears = EarStyle.ROUND, nose = Color(0x4A3326), muzzle = Color(0xF3DCC3))),
    MISO("cat", "Miso", "cat", MascotLook(
        fur = Color(0xFFDDB5), shade = Color(0xF5B478), outline = Color(0xB0703E), earInner = Color(0xFFB0A8),
        ears = EarStyle.POINTY, tail = TailStyle.CURL, catFace = true)),
    MOCHI("bunny", "Mochi", "bunny", MascotLook(
        fur = Color(0xFFFFFF), shade = Color(0xE9E2F1), outline = Color(0x9C8BB0), earInner = Color(0xFFB6C8),
        ears = EarStyle.LONG)),
    BAO("panda", "Bao", "panda", MascotLook(
        fur = Color(0xFFFFFF), shade = Color(0xE4E8EC), outline = Color(0x555B63), earInner = Color(0x4A4A4A),
        ears = EarStyle.ROUND, earFill = Color(0x2E2E2E), limbs = Color(0x2E2E2E), eyePatches = Color(0x2E2E2E),
        closedEyes = Color(0xF2F2F2))),
    BISCUIT("dog", "Biscuit", "puppy", MascotLook(
        fur = Color(0xF2D0A4), shade = Color(0xD9A86C), outline = Color(0x8A5A33), earInner = Color(0xC98B55),
        ears = EarStyle.FLOPPY, earFill = Color(0xA8693D), nose = Color(0x3B2A22), muzzle = Color(0xFFF1DC),
        eyeSpot = Color(0xB57442), tongue = true)),
    JALEBI("fox", "Jalebi", "fox", MascotLook(
        fur = Color(0xF59A4A), shade = Color(0xD9752A), outline = Color(0x8E4718), earInner = Color(0xFFE9D6),
        ears = EarStyle.POINTY, nose = Color(0x2E2230), tail = TailStyle.BUSHY, earTip = Color(0x4A2A1C),
        bib = Color(0xFFF7EE), bodyW = 0.9, bodyH = 1.05)),
    LADDOO("hamster", "Laddoo", "hamster", MascotLook(
        fur = Color(0xF6C77C), shade = Color(0xE0A456), outline = Color(0x9C6B32), earInner = Color(0xFFB6B0),
        ears = EarStyle.SMALL, tail = TailStyle.NONE, cheekPuffs = true, teeth = true, chest = Color(0xFFF6E8),
        bodyW = 1.12, bodyH = 0.94)),
    KULFI("koala", "Kulfi", "koala", MascotLook(
        fur = Color(0xB9C0C8), shade = Color(0x939BA6), outline = Color(0x5C636D), earInner = Color(0xF4F1EC),
        ears = EarStyle.BIG, nose = Color(0x3A3A40), bigNose = true, tail = TailStyle.NONE, chest = Color(0xF4F1EC),
        bodyW = 1.05));

    companion object {
        /** Saved value for "use my own image or GIF". */
        const val CUSTOM_ID = "custom"
        /** The fluffy bear is the default mascot. */
        val DEFAULT = TOFFEE
        /** "bop" was a pre-release character; anyone who saved it gets the default bear. */
        fun fromId(id: String?): MascotCharacter? = entries.firstOrNull { it.id == id }
    }
}

enum class EarStyle { ROUND, POINTY, LONG, FLOPPY, SMALL, BIG }
enum class TailStyle { PUFF, CURL, BUSHY, NONE }

data class MascotLook(
    val fur: Color,
    val shade: Color,
    val outline: Color,
    val earInner: Color,
    val ears: EarStyle,
    val earFill: Color? = null,
    val limbs: Color? = null,
    val tail: TailStyle = TailStyle.PUFF,
    val nose: Color = Color(0xE77F8E),
    val muzzle: Color? = null,
    val eyePatches: Color? = null,
    val closedEyes: Color = Color(0x2E2230),
    val catFace: Boolean = false,
    /** A big koala nose instead of the small button nose. */
    val bigNose: Boolean = false,
    /** A patch of colour around the right eye (the puppy). */
    val eyeSpot: Color? = null,
    /** A little pink tongue sticking out (the puppy). */
    val tongue: Boolean = false,
    /** Dark tips on pointy ears (the fox). */
    val earTip: Color? = null,
    /** Light cheeks and chin around the muzzle (the fox). */
    val bib: Color? = null,
    /** A fluffy light patch on the chest (hamster, koala). */
    val chest: Color? = null,
    /** Big round cheek pouches (the hamster). */
    val cheekPuffs: Boolean = false,
    /** Two little front teeth (the hamster). */
    val teeth: Boolean = false,
    /** Body width and height, so the characters have different shapes: a slim fox, a chubby hamster. */
    val bodyW: Double = 1.0,
    val bodyH: Double = 1.0,
)
