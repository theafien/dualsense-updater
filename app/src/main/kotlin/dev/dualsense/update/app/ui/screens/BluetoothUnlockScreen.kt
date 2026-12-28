package dev.dualsense.update.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Card
import dev.dualsense.update.app.ui.components.CardDivider
import dev.dualsense.update.app.ui.components.LinkButton
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.SectionTitle
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.theme.AppColors

/** Passo a passo para liberar o `getReport` pelo Termux, sem PC. */
@Composable
fun BluetoothUnlockScreen(unlockCommand: String, openTermuxPage: () -> Unit, onBack: () -> Unit) =
    AppScreen(title = textOf(R.string.unlock_title), onBack = onBack) {
        BodyText(textOf(R.string.unlock_intro))
        SectionTitle(textOf(R.string.unlock_once))
        Card {
            Step(1, R.string.unlock_1_title, R.string.unlock_1_text)
            LinkButton(textOf(R.string.unlock_1_button), openTermuxPage)
            CardDivider()
            Step(2, R.string.unlock_2_title, R.string.unlock_2_text)
            Command("pkg install android-tools")
            CardDivider()
            Step(3, R.string.unlock_3_title, R.string.unlock_3_text)
            CardDivider()
            Step(4, R.string.unlock_4_title, R.string.unlock_4_text)
            Command("adb pair localhost:PORTA")
        }
        SectionTitle(textOf(R.string.unlock_always))
        Card {
            Step(5, R.string.unlock_5_title, R.string.unlock_5_text)
            Command("adb connect localhost:PORTA")
            CardDivider()
            Step(6, R.string.unlock_6_title, R.string.unlock_6_text)
            Command(unlockCommand)
        }
        Notice(textOf(R.string.unlock_notice))
    }

@Composable
private fun Command(command: String) {
    val context = LocalContext.current
    val copied = textOf(R.string.copied)
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 14.dp), RoundedCornerShape(12.dp), color = AppColors.Background,
    ) {
        Row(
            Modifier.clickable {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(null, command))
                // A partir do Android 13 o próprio sistema avisa.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                }
            }.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(command, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            Text(textOf(R.string.copy), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
