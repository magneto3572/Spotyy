package com.magneto.spotyy.help

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.HTMLEditorKitBuilder
import com.magneto.spotyy.history.SongHistory
import com.magneto.spotyy.lyrics.script.LyricsScript
import com.magneto.spotyy.mascot.MascotCharacter
import java.awt.Dimension
import javax.swing.Action
import javax.swing.JComponent
import javax.swing.JEditorPane
import javax.swing.event.HyperlinkEvent

/**
 * "How to use Spotyy": one page that explains every feature and where to find it. Opened from the ⓘ button
 * on the Spotyy side panel and from Tools → Spotyy: How to Use. Lists (scripts, characters, history size)
 * come from the code, so the guide never falls out of date. VS Code mirror: vscode/src/guide.ts.
 */
object SpotyyGuide {

    fun show(project: Project?) = GuideDialog(project).show()

    /** The guide as simple HTML (Swing's HTML renderer understands only basic tags and inline CSS). */
    internal fun html(): String {
        val scripts = LyricsScript.entries.filter { it != LyricsScript.ORIGINAL }.joinToString(", ") { it.label }
        val characters = MascotCharacter.entries.joinToString(", ") { "${it.displayName} (${it.animal})" }
        return """
        <html><body style="font-family: sans-serif; margin: 4px 8px;">
        <h2>How to use Spotyy</h2>
        <p>Start the <b>Spotify desktop app</b> and play a song. Spotyy finds it on its own; no login or setup is needed.</p>

        <h3>&#9654; Status bar controls (bottom of the IDE)</h3>
        <ul>
          <li><b>Song name</b>: the artist and song playing now.</li>
          <li><b>&#9198; &#9199; &#9197;</b>: previous, play/pause and next. The ring around play shows how far into the song you are.</li>
          <li><b>Volume icon</b>: click it for a slider. It closes by itself after 5 seconds.</li>
          <li>Press play while Spotify is closed and Spotyy opens it.</li>
        </ul>

        <h3>&#128101; Team music (same Wi-Fi)</h3>
        <p>Click the <b>team button</b> next to the controls.</p>
        <ul>
          <li><b>Listening nearby</b>: teammates on your network running Spotyy (JetBrains or VS Code) and what they play.</li>
          <li><b>Vibe match</b>: &#10022; when you play the same song as a teammate, &#8764; for the same artist.</li>
          <li><b>Focus Room</b>: pick 25, 45 or 60 minutes, then <b>Invite</b> a teammate. Only they get the invite. The host can remove people or end the room.</li>
          <li><b>Ghost mode</b>: stop sharing what you listen to (you still see others). Locked while you're in a Focus Room.</li>
        </ul>

        <h3>&#127908; Lyrics (Spotyy panel, right edge)</h3>
        <ul>
          <li>Open it with the <b>Spotyy</b> button on the right edge, or <b>Tools &rarr; Spotyy: Toggle Lyrics Panel</b>.</li>
          <li>On macOS and Linux the line being sung is highlighted and the lyrics scroll along. Scroll yourself and it pauses for a few seconds. Windows shows the full lyrics without the highlight.</li>
          <li><b>Aa button</b>: read the lyrics in another script. Only the letters change, not the words: $scripts. English songs stay as they are.</li>
        </ul>

        <h3>&#128339; History (Spotyy panel, History tab)</h3>
        <ul>
          <li>Keeps your <b>last ${SongHistory.MAX_ENTRIES} songs</b> from the past 7 days, grouped by day. Older songs drop off as you play new ones.</li>
          <li>Double-click a song to copy &ldquo;Artist - Title&rdquo;. <b>Clear</b> deletes the history.</li>
          <li>History stays on your computer and is never uploaded.</li>
        </ul>

        <h3>&#128059; Dancing mascot</h3>
        <ul>
          <li>Dances above the Spotyy status bar while music plays, jumps when the song changes, and naps when you pause.</li>
          <li>Change it in <b>Settings &rarr; Tools &rarr; Spotyy Mascot</b>: $characters, or <b>your own image or GIF</b>.</li>
          <li>Same page: size (small, medium, large or a slider), movement (roaming or fixed), or turn it off.</li>
          <li><b>Tools &rarr; Spotyy: Preview Mascot Dance</b> makes it dance for 15 seconds without music.</li>
        </ul>

        <h3>&#128295; If something doesn't work</h3>
        <ul>
          <li><b>macOS</b>: allow your IDE in System Settings &rarr; Privacy &amp; Security &rarr; Automation &rarr; Spotify.</li>
          <li><b>Linux</b>: install <code>playerctl</code>. The Snap version of Spotify can't be read; Spotyy shows how to switch.</li>
          <li><b>Windows</b>: needs Windows 10 version 1903 or later. The volume slider changes the system volume.</li>
          <li><b>Team features</b>: everyone must be on the same network, with UDP port 57372 allowed.</li>
          <li>The Spotify web player isn't supported, only the desktop app.</li>
        </ul>

        <h3>&#128274; Privacy</h3>
        <p>Team features share your computer username and current song on your local network only (Ghost mode turns this off).
        The only internet request is the lyrics lookup on <a href="https://lrclib.net">LRCLIB</a> while the Lyrics panel is open.</p>

        <p><a href="https://github.com/magneto3572/Spotyy">Spotyy on GitHub</a> &middot;
        <a href="https://github.com/magneto3572/Spotyy/issues">Report a problem</a></p>
        </body></html>
        """.trimIndent()
    }

    private class GuideDialog(project: Project?) : DialogWrapper(project, true) {
        init {
            title = "How to Use Spotyy"
            isModal = false
            init()
        }

        override fun createCenterPanel(): JComponent {
            val pane = JEditorPane().apply {
                editorKit = HTMLEditorKitBuilder().build()
                text = html()
                isEditable = false
                caretPosition = 0
                border = JBUI.Borders.empty(8)
                getAccessibleContext().accessibleName = "How to use Spotyy"
                addHyperlinkListener { e -> if (e.eventType == HyperlinkEvent.EventType.ACTIVATED) e.url?.let { BrowserUtil.browse(it) } }
            }
            return JBScrollPane(pane).apply { preferredSize = Dimension(JBUI.scale(560), JBUI.scale(600)) }
        }

        override fun createActions(): Array<Action> = arrayOf(okAction.apply { putValue(Action.NAME, "Got It") })
    }
}

/** Tools → Spotyy: How to Use, and the ⓘ button on the Spotyy side panel. */
class ShowGuideAction : AnAction("How to Use Spotyy", "Open the Spotyy guide: every feature and where to find it", AllIcons.General.Information), DumbAware {
    override fun actionPerformed(e: AnActionEvent) = SpotyyGuide.show(e.project)
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
}
