package com.magneto.spotyy.mascot

import java.awt.*
import java.awt.geom.*

/**
 * Draws Spotyy's mascots ([MascotCharacter]): round, fluffy little animals in green headphones with big
 * shiny eyes, pink cheeks, tiny paws and a tail. Original characters, drawn with plain Java2D so they work
 * on every IDE version and OS. Coordinates are a 100×100 design grid (shared with vscode/media/mascot.js);
 * [paint] scales them to the box it's given.
 *
 * The 3D look is all shading, no 3D engine: every round part is lit like a ball (light from the top left,
 * [ball]), the body gets fur tufts, a soft sheen and darker fur where it meets the ground, and a contact
 * shadow on the floor shrinks as the mascot jumps. The headphones are glossy plastic with cushions.
 */
object MascotPainter {

    private val EYE = Color(0x2E2230)
    private val CHEEK = Color(255, 150, 170, 140)
    private val PHONES = Color(0x1ED760)
    private val PHONES_DARK = Color(0x139C47)
    private val Z = Color(0x9FB4C8)
    private val SPARKLES = arrayOf(Color(0xFFD54A), Color(0x1ED760), Color(0xFF8FB1), Color(0x7FD3FF))
    /** Spare room above the mascot (in design units) so the big jump and long ears stay inside the box. */
    private const val FIT = 0.9

    private const val CX = 50.0
    private const val CY = 62.0
    private const val GROUND = 93.0

    /** Round body with a scalloped, fluffy edge. */
    private val body: Area by lazy {
        val a = Area(Ellipse2D.Double(CX - 27, CY - 27, 54.0, 54.0))
        val n = 18
        for (i in 0 until n) {
            val ang = 2 * Math.PI * i / n
            val x = CX + 26.0 * Math.cos(ang)
            val y = CY + 25.0 * Math.sin(ang)
            a.add(Area(Ellipse2D.Double(x - 5.5, y - 5.5, 11.0, 11.0)))
        }
        a
    }

    private val tailShape: Area by lazy {
        val a = Area(Ellipse2D.Double(73.0, 66.0, 16.0, 16.0))
        for ((dx, dy) in listOf(0.0 to -3.0, 5.0 to 1.0, 1.0 to 5.0, -3.0 to 2.0)) a.add(Area(Ellipse2D.Double(76.0 + dx, 69.0 + dy, 10.0, 10.0)))
        a
    }

    /** Paints one frame into a [w]×[h] box (top-left at 0,0). The mascot stands on the bottom edge. */
    fun paint(g0: Graphics2D, w: Int, h: Int, pose: MascotPose, character: MascotCharacter = MascotCharacter.DEFAULT) {
        if (pose.alpha < 1 && w > 0 && h > 0) {
            // fade the finished picture as a whole, so overlapping parts don't show through each other
            val scale = g0.transform.scaleX.coerceIn(1.0, 4.0)
            val img = java.awt.image.BufferedImage((w * scale).toInt(), (h * scale).toInt(), java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val gi = img.createGraphics()
            gi.scale(scale, scale)
            paint(gi, w, h, pose.copy(alpha = 1.0), character)
            gi.dispose()
            val g = g0.create() as Graphics2D
            g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pose.alpha.toFloat())
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(img, 0, 0, w, h, null)
            g.dispose()
            return
        }
        val look = character.look
        val g = g0.create() as Graphics2D
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            val s = minOf(w, h) / 100.0 * FIT
            g.translate((w - 100 * s) / 2, h - 100 * s)
            g.scale(s, s)

            // "z z" floats up beside a sleeping mascot, sparkles around a happy one (not rotated with the body)
            if (pose.zPhase >= 0) paintZ(g, pose.zPhase)
            if (pose.sparkle >= 0) paintSparkles(g, pose.sparkle)

            groundShadow(g, pose)

            g.translate(pose.shiftX, -pose.hop * 16)
            // squash/stretch and breathing, anchored at the feet
            g.translate(CX, GROUND)
            g.scale(pose.squash * pose.breathe * look.bodyW, (2 - pose.squash) * pose.breathe * look.bodyH)
            g.translate(-CX, -GROUND)
            g.rotate(Math.toRadians(pose.rotation), CX, CY)

            val outline = BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

            // tail (behind the body), wagging around its root
            withRotation(g, pose.tail, 72.0, 76.0) {
                when (look.tail) {
                    TailStyle.PUFF -> fillBall(g, tailShape, 81.0, 74.0, 9.0, look.fur, look, outline)
                    TailStyle.CURL -> {
                        val curl = CubicCurve2D.Double(71.0, 82.0, 88.0, 86.0, 95.0, 70.0, 87.0, 58.0)
                        g.color = edge(look)
                        g.stroke = BasicStroke(8.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g.draw(curl)
                        // a tube: lit along one side, shaded along the other
                        g.paint = GradientPaint(80f, 62f, lighten(look.fur, 0.35), 90f, 76f, darken(look.shade, 0.12))
                        g.stroke = BasicStroke(5.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g.draw(curl)
                    }
                    // a big fluffy fox tail sweeping up behind, with a white tip
                    TailStyle.BUSHY -> withRotation(g, 35.0, 80.0, 74.0) {
                        val tail = Ellipse2D.Double(72.0, 44.0, 18.0, 36.0)
                        fillBall(g, tail, 81.0, 62.0, 18.0, look.fur, look, outline)
                        val oldClip = g.clip
                        g.clip(tail)
                        g.paint = ballPaint(81.0, 47.0, 8.0, Color(0xFFF7EE), Color(0xE8DCCF))
                        g.fill(Ellipse2D.Double(70.0, 40.0, 22.0, 14.0))
                        g.clip = oldClip
                        g.color = edge(look)
                        g.stroke = outline
                        g.draw(tail)
                    }
                    TailStyle.NONE -> {}
                }
            }
            // ears, behind the head, wiggling around their base; they tip over with the head
            withRotation(g, pose.headTilt, CX, CY) {
                ear(g, look, false, pose.earLeft, outline)
                ear(g, look, true, pose.earRight, outline)
            }

            // body: a lit ball of fur
            g.paint = ballPaint(CX, CY, 32.0, look.fur, look.shade)
            g.fill(body)
            furDetails(g, look)
            g.color = edge(look)
            g.stroke = outline
            g.draw(body)
            // soft, lighter belly
            g.paint = RadialGradientPaint(Point2D.Double(50.0, 75.0), 15f, floatArrayOf(0f, 0.6f, 1f),
                arrayOf(Color(255, 255, 255, 150), Color(255, 255, 255, 80), Color(255, 255, 255, 0)))
            g.fill(Ellipse2D.Double(35.0, 63.0, 30.0, 25.0))
            look.chest?.let { c ->
                // fluffy chest patch with a scalloped top edge
                val patch = Area(Ellipse2D.Double(38.0, 70.0, 24.0, 16.0))
                for (x in doubleArrayOf(41.0, 47.0, 53.0)) patch.add(Area(Ellipse2D.Double(x, 67.5, 6.0, 6.0)))
                g.paint = ballPaint(50.0, 76.0, 12.0, c, darken(c, 0.1))
                g.fill(patch)
            }
            if (look.cheekPuffs) for (cx in doubleArrayOf(28.0, 72.0)) {
                fillBall(g, Ellipse2D.Double(cx - 11, 55.5, 22.0, 17.0), cx, 64.0, 11.0, lighten(look.fur, 0.15), look, outline)
            }

            val limbs = look.limbs ?: look.fur
            val limbShade = if (look.limbs != null) darken(look.limbs, 0.35) else look.shade
            // feet
            for ((fx, lift) in listOf(40.0 to pose.footLeft, 60.0 to pose.footRight)) {
                val fy = 87.0 - 5 * lift // a walking step
                fillBall(g, Ellipse2D.Double(fx - 7, fy, 14.0, 8.0), fx, fy + 4, 7.5, limbs, look, outline, limbShade)
            }
            // paws, raised in turn while dancing
            paw(g, 29.0, 73.0, pose.pawLeft, -1, limbs, limbShade, look, outline)
            paw(g, 71.0, 73.0, pose.pawRight, 1, limbs, limbShade, look, outline)

            withRotation(g, pose.headTilt, CX, CY) {
                val saved = g.transform
                g.translate(pose.lookX, 0.0)
                face(g, look, pose.eyesClosed, pose.happy)
                g.transform = saved
                headphones(g)
            }
        } finally {
            g.dispose()
        }
    }

    /** One ear; [right] mirrors the left-ear geometry across x = 50. */
    private fun ear(g: Graphics2D, look: MascotLook, right: Boolean, angle: Double, outline: Stroke) {
        val saved = g.transform
        if (right) { g.translate(100.0, 0.0); g.scale(-1.0, 1.0) }
        val fill = look.earFill ?: look.fur
        val fillShade = if (look.earFill != null) darken(look.earFill, 0.4) else look.shade
        // mirrored side rotates the other way, so the angle keeps its on-screen meaning
        val a = if (right) -angle else angle
        // the right ear is mirrored, so its light would come from the right: move the highlight back left
        val lx = if (right) 1.0 else -1.0
        when (look.ears) {
            EarStyle.ROUND -> withRotation(g, a, 36.0, 43.0) {
                fillBall(g, Ellipse2D.Double(18.0, 23.0, 20.0, 20.0), 28.0, 33.0, 10.0, fill, look, outline, fillShade, lx)
                innerEar(g, Ellipse2D.Double(22.5, 27.5, 11.0, 11.0), 28.0, 33.0, 6.0, look)
            }
            EarStyle.POINTY -> withRotation(g, a, 34.0, 40.0) {
                fillBall(g, path(20.0, 45.0, 23.0, 17.0, 43.0, 33.0), 29.0, 33.0, 14.0, fill, look, outline, fillShade, lx)
                innerEar(g, path(25.0, 38.0, 26.0, 25.0, 36.0, 33.0), 29.0, 33.0, 8.0, look)
                look.earTip?.let {
                    g.color = it
                    g.fill(path(21.5, 31.0, 23.0, 17.0, 33.0, 25.0))
                }
            }
            // long bunny ears lean outwards a little, and stay low enough not to leave the box mid-hop
            EarStyle.LONG -> withRotation(g, a - 12, 40.0, 38.0) {
                fillBall(g, Ellipse2D.Double(31.0, 12.0, 14.0, 30.0), 38.0, 27.0, 15.0, fill, look, outline, fillShade, lx)
                innerEar(g, Ellipse2D.Double(34.5, 17.0, 7.0, 21.0), 38.0, 27.5, 11.0, look)
            }
            // puppy ears hang down beside the head and only swing a little from the top
            EarStyle.FLOPPY -> withRotation(g, a * 0.5, 26.0, 33.0) {
                fillBall(g, Ellipse2D.Double(8.0, 35.0, 13.0, 27.0), 14.5, 48.5, 13.5, fill, look, outline, fillShade, lx)
            }
            // small hamster ears peek over the top of the head
            EarStyle.SMALL -> withRotation(g, a, 34.0, 38.0) {
                fillBall(g, Ellipse2D.Double(24.5, 24.5, 13.0, 13.0), 31.0, 31.0, 6.5, fill, look, outline, fillShade, lx)
                innerEar(g, Ellipse2D.Double(27.5, 27.5, 7.0, 7.0), 31.0, 31.0, 3.5, look)
            }
            // big fluffy koala ears
            EarStyle.BIG -> withRotation(g, a, 36.0, 43.0) {
                fillBall(g, Ellipse2D.Double(12.0, 20.0, 26.0, 26.0), 25.0, 33.0, 13.0, fill, look, outline, fillShade, lx)
                innerEar(g, Ellipse2D.Double(17.0, 25.0, 16.0, 16.0), 25.0, 33.0, 8.0, look)
            }
        }
        g.transform = saved
    }

    private fun path(vararg xy: Double): Path2D {
        val p = Path2D.Double()
        p.moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) { p.lineTo(xy[i], xy[i + 1]); i += 2 }
        p.closePath()
        return p
    }

    private fun paw(g: Graphics2D, x: Double, y: Double, lift: Double, side: Int, fill: Color, shade: Color, look: MascotLook, outline: Stroke) {
        withRotation(g, side * 35 * lift, x, y + 4) {
            val cy = y - 8 * lift
            fillBall(g, Ellipse2D.Double(x - 5, cy - 6, 10.0, 12.0), x, cy, 6.5, fill, look, outline, shade)
        }
    }

    private fun innerEar(g: Graphics2D, shape: Shape, cx: Double, cy: Double, r: Double, look: MascotLook) {
        // the inside of the ear sits deeper, so it's darker at the top and lighter at the bottom
        g.paint = RadialGradientPaint(Point2D.Double(cx, cy + r * 0.5), (r * 1.4).toFloat(), floatArrayOf(0f, 1f),
            arrayOf(lighten(look.earInner, 0.15), darken(look.earInner, 0.25)))
        g.fill(shape)
    }

    private fun face(g: Graphics2D, look: MascotLook, closed: Boolean, happy: Boolean) {
        look.eyePatches?.let { patch ->
            for ((cx, deg) in listOf(40.0 to 25.0, 60.0 to -25.0)) withRotation(g, deg, cx, 55.0) {
                g.paint = ballPaint(cx, 55.0, 10.0, lighten(patch, 0.12), darken(patch, 0.3))
                g.fill(Ellipse2D.Double(cx - 8.5, 45.0, 17.0, 20.0))
            }
        }
        look.bib?.let { c ->
            // light cheeks and chin, like a fox's face
            val bib = Area(Ellipse2D.Double(29.0, 57.0, 22.0, 15.0))
            bib.add(Area(Ellipse2D.Double(49.0, 57.0, 22.0, 15.0)))
            bib.add(Area(Ellipse2D.Double(40.0, 60.0, 20.0, 14.0)))
            bib.intersect(body)
            g.paint = ballPaint(50.0, 64.0, 16.0, c, darken(c, 0.08))
            g.fill(bib)
        }
        look.eyeSpot?.let { c ->
            g.paint = ballPaint(59.0, 54.0, 10.0, lighten(c, 0.1), darken(c, 0.25))
            g.fill(Ellipse2D.Double(50.5, 44.5, 17.0, 18.0))
        }
        look.muzzle?.let {
            g.paint = ballPaint(50.0, 63.5, 9.5, it, darken(it, 0.12))
            g.fill(Ellipse2D.Double(41.0, 57.0, 18.0, 13.0))
        }
        if (look.catFace) {
            g.color = look.shade.darker()
            g.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Line2D.Double(44.0, 37.0, 44.0, 42.5))
            g.draw(Line2D.Double(50.0, 35.5, 50.0, 42.0))
            g.draw(Line2D.Double(56.0, 37.0, 56.0, 42.5))
            g.color = look.outline
            g.stroke = BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            for ((y1, y2) in listOf(62.0 to 60.0, 65.0 to 66.5)) {
                g.draw(Line2D.Double(30.0, y1, 19.0, y2))
                g.draw(Line2D.Double(70.0, y1, 81.0, y2))
            }
        }
        // soft blush
        for (cx in doubleArrayOf(33.5, 66.5)) {
            g.paint = RadialGradientPaint(Point2D.Double(cx, 64.0), 6.5f, floatArrayOf(0f, 1f),
                arrayOf(Color(255, 140, 165, 170), Color(255, 140, 165, 0)))
            g.fill(Ellipse2D.Double(cx - 7, 59.5, 14.0, 9.0))
        }
        if (happy) {
            // ^ ^
            g.color = look.closedEyes
            g.stroke = BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Arc2D.Double(35.0, 50.0, 12.0, 10.0, 20.0, 140.0, Arc2D.OPEN))
            g.draw(Arc2D.Double(53.0, 50.0, 12.0, 10.0, 20.0, 140.0, Arc2D.OPEN))
        } else if (closed) {
            g.color = look.closedEyes
            g.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Arc2D.Double(35.0, 50.0, 12.0, 9.0, 200.0, 140.0, Arc2D.OPEN))
            g.draw(Arc2D.Double(53.0, 50.0, 12.0, 9.0, 200.0, 140.0, Arc2D.OPEN))
        } else {
            for (ex in doubleArrayOf(41.0, 59.0)) {
                // glassy eyes: deep at the top, a warm glow at the bottom, two reflections
                g.paint = RadialGradientPaint(Point2D.Double(ex, 58.0), 9f, floatArrayOf(0f, 0.45f, 1f),
                    arrayOf(Color(0x7A5A86), Color(0x3A2A40), EYE))
                g.fill(Ellipse2D.Double(ex - 6, 47.0, 12.0, 14.0))
                g.color = Color.WHITE
                g.fill(Ellipse2D.Double(ex - 1.5, 49.0, 5.0, 5.0))
                g.fill(Ellipse2D.Double(ex - 4, 56.0, 2.4, 2.4))
                g.color = Color(255, 255, 255, 70)
                g.fill(Ellipse2D.Double(ex - 4.5, 48.5, 3.0, 2.0))
            }
        }
        val nose = when {
            look.bigNose -> Ellipse2D.Double(44.5, 53.0, 11.0, 10.0)
            look.muzzle != null -> Ellipse2D.Double(47.2, 59.6, 5.6, 4.0)
            else -> Ellipse2D.Double(48.0, 60.5, 4.0, 3.0)
        }
        g.paint = RadialGradientPaint(Point2D.Double(nose.centerX - 0.6, nose.centerY - 0.8), (nose.width * 0.7).toFloat(),
            floatArrayOf(0f, 1f), arrayOf(lighten(look.nose, 0.3), darken(look.nose, 0.15)))
        g.fill(nose)
        g.color = Color(255, 255, 255, 170)
        g.fill(Ellipse2D.Double(nose.centerX - nose.width * 0.28, nose.y + 0.5, nose.width * 0.3, nose.height * 0.3))
        // little "w" mouth
        g.color = EYE
        g.stroke = BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(Arc2D.Double(45.5, 61.5, 4.5, 4.0, 180.0, 180.0, Arc2D.OPEN))
        g.draw(Arc2D.Double(50.0, 61.5, 4.5, 4.0, 180.0, 180.0, Arc2D.OPEN))
        if (look.tongue) {
            val tongue = RoundRectangle2D.Double(47.6, 64.2, 4.8, 5.6, 4.0, 4.0)
            g.paint = GradientPaint(0f, 64f, Color(0xFF8FA3), 0f, 70f, Color(0xE85C78))
            g.fill(tongue)
            g.color = Color(0xC94763)
            g.stroke = BasicStroke(0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Line2D.Double(50.0, 65.0, 50.0, 67.8))
        }
        if (look.teeth) {
            g.color = Color.WHITE
            g.fill(Rectangle2D.Double(48.0, 64.0, 1.9, 2.8))
            g.fill(Rectangle2D.Double(50.1, 64.0, 1.9, 2.8))
            g.color = withAlpha(look.outline, 160)
            g.stroke = BasicStroke(0.5f)
            g.draw(Rectangle2D.Double(48.0, 64.0, 1.9, 2.8))
            g.draw(Rectangle2D.Double(50.1, 64.0, 1.9, 2.8))
        }
    }

    /** Glossy plastic headphones: a lit band with a shine line, cushions and rounded cups. */
    private fun headphones(g: Graphics2D) {
        val band = Arc2D.Double(22.0, 30.0, 56.0, 48.0, 10.0, 160.0, Arc2D.OPEN)
        g.color = Color(0, 0, 0, 40) // soft shadow on the fur under the band
        g.stroke = BasicStroke(7.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(Arc2D.Double(22.0, 31.5, 56.0, 48.0, 14.0, 152.0, Arc2D.OPEN))
        g.color = PHONES_DARK
        g.stroke = BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(band)
        g.paint = GradientPaint(0f, 28f, lighten(PHONES, 0.25), 0f, 52f, PHONES)
        g.stroke = BasicStroke(4.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(band)
        g.color = Color(255, 255, 255, 140) // shine along the top
        g.stroke = BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(Arc2D.Double(23.0, 29.6, 54.0, 46.0, 55.0, 75.0, Arc2D.OPEN))
        for (x in doubleArrayOf(17.0, 73.0)) {
            val inner = if (x < 50) x + 7.0 else x - 2.0
            // cushion where the cup meets the head
            g.paint = GradientPaint(inner.toFloat(), 0f, Color(0x3A3F44), (inner + 5).toFloat(), 0f, Color(0x22262A))
            g.fill(RoundRectangle2D.Double(inner, 46.5, 5.0, 14.0, 4.0, 4.0))
            val cup = RoundRectangle2D.Double(x, 45.0, 10.0, 17.0, 7.0, 7.0)
            g.paint = RadialGradientPaint(Point2D.Double(x + 3.0, 49.0), 12f, floatArrayOf(0f, 0.5f, 1f),
                arrayOf(lighten(PHONES, 0.35), PHONES, darken(PHONES_DARK, 0.15)))
            g.fill(cup)
            g.color = darken(PHONES_DARK, 0.2)
            g.stroke = BasicStroke(1.2f)
            g.draw(cup)
            g.color = Color(255, 255, 255, 180)
            g.fill(Ellipse2D.Double(x + 2.2, 47.5, 2.6, 6.0))
        }
    }

    /** A soft contact shadow on the floor: smaller and lighter the higher the mascot jumps. */
    private fun groundShadow(g: Graphics2D, pose: MascotPose) {
        val up = (pose.hop / 1.35).coerceIn(0.0, 1.0)
        val w = 48 * (1 - 0.4 * up)
        val alpha = (95 * (1 - 0.55 * up)).toInt()
        val cx = CX + pose.shiftX
        g.paint = RadialGradientPaint(Point2D.Double(cx, 95.0), (w / 2).toFloat(), floatArrayOf(0f, 0.6f, 1f),
            arrayOf(Color(0, 0, 0, alpha), Color(0, 0, 0, alpha / 3), Color(0, 0, 0, 0)), )
        val saved = g.transform
        g.translate(cx, 95.0)
        g.scale(1.0, 0.16)
        g.translate(-cx, -95.0)
        g.fill(Ellipse2D.Double(cx - w / 2, 95.0 - w / 2, w, w))
        g.transform = saved
    }

    /** Fur tufts around the edge, a darker underside where light doesn't reach, and a sheen on top. */
    private fun furDetails(g: Graphics2D, look: MascotLook) {
        val oldClip = g.clip
        g.clip(body)
        // ambient occlusion near the floor
        g.paint = GradientPaint(0f, 74f, Color(0, 0, 0, 0), 0f, 94f, withAlpha(darken(look.shade, 0.45), 120))
        g.fill(body)
        // tufts: short strokes that follow the fur, darker in shadow, lighter in the light
        g.stroke = BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        for (i in 0 until 40) {
            val ang = 2 * Math.PI * i / 40 + 0.05
            val r = 22.5 + 2.5 * ((i * 7) % 3)
            val x = CX + r * Math.cos(ang)
            val y = CY + r * 0.93 * Math.sin(ang)
            val lit = Math.cos(ang - Math.PI * 1.25) // 1 towards the light (top left)
            g.color = if (lit > 0.2) withAlpha(lighten(look.fur, 0.6), (90 * lit).toInt()) else withAlpha(darken(look.shade, 0.25), (70 * (0.4 - lit)).toInt().coerceIn(0, 110))
            val dx = 3.2 * Math.cos(ang + 0.5)
            val dy = 3.2 * Math.sin(ang + 0.5)
            g.draw(QuadCurve2D.Double(x - dx, y - dy, x + 0.8 * Math.cos(ang), y + 0.8 * Math.sin(ang), x + dx, y + dy))
        }
        // glossy sheen
        g.paint = RadialGradientPaint(Point2D.Double(37.0, 44.0), 15f, floatArrayOf(0f, 1f),
            arrayOf(Color(255, 255, 255, 120), Color(255, 255, 255, 0)))
        g.fill(Ellipse2D.Double(22.0, 30.0, 30.0, 28.0))
        g.clip = oldClip
    }

    /** Ball lighting: highlight up and to the left of the centre, darker towards the far edge. */
    private fun ballPaint(cx: Double, cy: Double, r: Double, base: Color, shade: Color, lightX: Double = -1.0): Paint =
        RadialGradientPaint(Point2D.Double(cx + lightX * 0.35 * r, cy - 0.4 * r), (1.45 * r).toFloat(),
            floatArrayOf(0f, 0.3f, 0.72f, 1f),
            arrayOf(lighten(base, 0.45), base, shade, darken(shade, 0.25)))

    private fun fillBall(g: Graphics2D, shape: Shape, cx: Double, cy: Double, r: Double, base: Color, look: MascotLook,
                         outline: Stroke, shade: Color = look.shade, lightX: Double = -1.0) {
        g.paint = ballPaint(cx, cy, r, base, shade, lightX)
        g.fill(shape)
        g.color = edge(look)
        g.stroke = outline
        g.draw(shape)
    }

    /** Outline: the character's line colour, a little see-through so the shading does most of the work. */
    private fun edge(look: MascotLook) = withAlpha(look.outline, 190)

    private fun lighten(c: Color, f: Double) = Color(
        (c.red + (255 - c.red) * f).toInt(), (c.green + (255 - c.green) * f).toInt(), (c.blue + (255 - c.blue) * f).toInt(), c.alpha)

    private fun darken(c: Color, f: Double) = Color(
        (c.red * (1 - f)).toInt(), (c.green * (1 - f)).toInt(), (c.blue * (1 - f)).toInt(), c.alpha)

    private fun withAlpha(c: Color, a: Int) = Color(c.red, c.green, c.blue, a.coerceIn(0, 255))

    private fun paintZ(g0: Graphics2D, phase: Double) {
        val g = g0.create() as Graphics2D
        try {
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 14)
            for (k in 0..1) {
                val p = (phase + k * 0.5) % 1.0
                val alpha = (255 * (if (p < 0.2) p / 0.2 else 1 - (p - 0.2) / 0.8)).toInt().coerceIn(0, 255)
                g.color = Color(Z.red, Z.green, Z.blue, alpha)
                val size = 9 + 7 * p
                g.font = g.font.deriveFont(size.toFloat())
                g.drawString("z", (76 + 10 * p).toFloat(), (42 - 24 * p).toFloat())
            }
        } finally {
            g.dispose()
        }
    }

    /** Four twinkling stars that pop out around the mascot. */
    private fun paintSparkles(g0: Graphics2D, u: Double) {
        val g = g0.create() as Graphics2D
        try {
            val spots = arrayOf(doubleArrayOf(12.0, 40.0), doubleArrayOf(88.0, 34.0), doubleArrayOf(22.0, 14.0), doubleArrayOf(80.0, 10.0))
            spots.forEachIndexed { i, (x, y) ->
                val p = ((u * 2 + i * 0.25) % 1.0)
                val r = 7.5 * Math.sin(Math.PI * p)
                if (r <= 0.2) return@forEachIndexed
                val star = Path2D.Double()
                star.moveTo(x, y - r); star.quadTo(x, y, x + r, y); star.quadTo(x, y, x, y + r)
                star.quadTo(x, y, x - r, y); star.quadTo(x, y, x, y - r); star.closePath()
                g.color = SPARKLES[i]
                g.fill(star)
            }
        } finally {
            g.dispose()
        }
    }

    private inline fun withRotation(g: Graphics2D, deg: Double, x: Double, y: Double, block: () -> Unit) {
        val saved = g.transform
        g.rotate(Math.toRadians(deg), x, y)
        block()
        g.transform = saved
    }
}
