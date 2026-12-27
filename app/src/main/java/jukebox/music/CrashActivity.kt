package jukebox.music

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity

/**
 * Shown after a crash (launched by [CrashHandler]): the report, with Share /
 * Copy / Restart. Plain views on purpose — this screen must come up even when
 * the Compose/theme machinery is exactly what just died.
 */
class CrashActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashLog = intent.getStringExtra(CrashHandler.EXTRA_CRASH_LOG)
            ?: CrashHandler.lastCrashLog(this)
            ?: "No crash log available."

        val bg = Color.rgb(18, 18, 20)
        val fg = Color.rgb(235, 235, 235)
        window.decorView.setBackgroundColor(bg)

        val title = TextView(this).apply {
            text = "Jukebox crashed"
            textSize = 20f
            setTextColor(fg)
            typeface = Typeface.DEFAULT_BOLD
        }
        val logView = TextView(this).apply {
            text = crashLog
            textSize = 12f
            setTextColor(fg)
            typeface = Typeface.MONOSPACE
            setPadding(0, 24, 0, 24)
        }
        val scroll = ScrollView(this).apply {
            addView(logView)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        fun button(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }
        val shareBtn = button("Share") {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Jukebox crash report")
                putExtra(Intent.EXTRA_TEXT, crashLog)
            }
            startActivity(Intent.createChooser(intent, "Share crash report"))
        }
        val copyBtn = button("Copy") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("CrashLog", crashLog))
            Toast.makeText(this, "Crash report copied", Toast.LENGTH_SHORT).show()
        }
        val restartBtn = button("Restart") {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
            finish()
        }
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(shareBtn)
            addView(copyBtn)
            addView(restartBtn)
        }

        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(bg)
                setPadding(48, 64, 48, 48)
                addView(title)
                addView(scroll)
                addView(row)
            }
        )
    }
}
