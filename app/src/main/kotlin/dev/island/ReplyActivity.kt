package dev.island

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import dev.island.designsystem.IslandTheme
import dev.island.designsystem.PillButton
import javax.inject.Inject

/** Small dialog for quick reply. The text goes straight to the app's RemoteInput and is not kept. */
@AndroidEntryPoint
class ReplyActivity : ComponentActivity() {
    @Inject lateinit var runtime: IslandRuntime

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val activityId = intent.getStringExtra(EXTRA_ACTIVITY) ?: return finish()
        val actionId = intent.getStringExtra(EXTRA_ACTION) ?: return finish()
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "Reply"
        setContent {
            val s by runtime.settings.collectAsStateWithLifecycle()
            IslandTheme(s.themeMode, s.customAccent, largeText = s.largeText) {
                var text by remember { mutableStateOf("") }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Message") })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("Cancel", onClick = { finish() })
                            PillButton("Send", primary = true, enabled = text.isNotBlank(), onClick = {
                                val ok = runtime.reply(activityId, actionId, text.trim())
                                if (!ok) Toast.makeText(this@ReplyActivity, "Reply failed: the notification is gone", Toast.LENGTH_SHORT).show()
                                finish()
                            })
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_ACTIVITY = "activity"
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_LABEL = "label"
        fun intent(c: Context, activityId: String, actionId: String, label: String) =
            Intent(c, ReplyActivity::class.java).putExtra(EXTRA_ACTIVITY, activityId).putExtra(EXTRA_ACTION, actionId).putExtra(EXTRA_LABEL, label)
    }
}
