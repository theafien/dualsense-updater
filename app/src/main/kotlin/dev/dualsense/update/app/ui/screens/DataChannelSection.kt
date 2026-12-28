package dev.dualsense.update.app.ui.screens

import androidx.compose.runtime.Composable
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Card
import dev.dualsense.update.app.ui.components.CardDivider
import dev.dualsense.update.app.ui.components.InfoRow
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.PrimaryButton
import dev.dualsense.update.app.ui.components.SectionTitle
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.FirmwareVersion

/** Compara a versão já lida pelo canal de controle com o que chega pelo canal de dados. */
@Composable
fun DataChannelSection(test: DataChannelTest?, knownVersion: FirmwareVersion, onTest: () -> Unit) {
    val running = test == DataChannelTest.Running
    SectionTitle(textOf(R.string.data_title))
    BodyText(textOf(R.string.data_text))
    PrimaryButton(textOf(if (running) R.string.data_running else R.string.data_button), enabled = !running, onClick = onTest)
    when (test) {
        null, DataChannelTest.Running -> Unit
        DataChannelTest.Failed -> Notice(textOf(R.string.data_failed))
        is DataChannelTest.Finished -> Card {
            InfoRow(textOf(R.string.data_control), knownVersion.toString())
            CardDivider()
            InfoRow(textOf(R.string.data_data), test.firmware?.toString() ?: textOf(R.string.data_no_reply))
            CardDivider()
            InfoRow(
                textOf(R.string.data_request),
                textOf(if (test.requestSent) R.string.data_sent else R.string.data_refused),
            )
            CardDivider()
            val received = test.received.entries.joinToString("\n") { (id, count) -> "0x%02X: %d".format(id, count) }
            InfoRow(textOf(R.string.data_received), received.ifEmpty { textOf(R.string.none) })
        }
    }
}
