package dev.dualsense.update.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.theme.AppColors

/** Base das telas: conteúdo rolável em cima e ações fixas embaixo. */
@Composable
fun AppScreen(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    bottom: @Composable ColumnScope.() -> Unit = {},
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(color = AppColors.Background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (title != null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onBack) { AppIcon(R.drawable.ic_back, AppColors.Text, stringResource(R.string.back)) }
                    }
                    Text(
                        title, Modifier.weight(1f).semantics { heading() },
                        fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    action()
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(
                    14.dp, if (centered) Alignment.CenterVertically else Alignment.Top,
                ),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                content = content,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = bottom)
        }
    }
}

@Composable
fun AppIcon(@DrawableRes icon: Int, tint: Color = AppColors.TextSecondary, description: String? = null) =
    Icon(painterResource(icon), description, Modifier.size(22.dp), tint)

@Composable
fun ControllerImage(active: Boolean, modifier: Modifier = Modifier) = Image(
    painterResource(if (active) R.drawable.controller_on else R.drawable.controller_off),
    stringResource(R.string.controller_illustration),
    modifier,
)

@Composable
fun Headline(text: String, centered: Boolean = false) = Text(
    text, Modifier.semantics { heading() }, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
)

@Composable
fun BodyText(text: String, centered: Boolean = false) = Text(
    text, color = AppColors.TextSecondary, fontSize = 15.sp, lineHeight = 22.sp,
    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
)

@Composable
fun SectionTitle(text: String) =
    Text(text, Modifier.semantics { heading() }, fontSize = 15.sp, fontWeight = FontWeight.Bold)

private val ButtonShape = RoundedCornerShape(16.dp)
private val ButtonModifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, ButtonModifier, enabled, ButtonShape) { ButtonLabel(text) }

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) =
    OutlinedButton(onClick, ButtonModifier, shape = ButtonShape) { ButtonLabel(text) }

@Composable
fun LinkButton(text: String, onClick: () -> Unit) =
    TextButton(onClick, ButtonModifier, shape = ButtonShape) { ButtonLabel(text) }

@Composable
private fun ButtonLabel(text: String) =
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), color = AppColors.Surface, contentColor = AppColors.Text,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = content)
}

@Composable
fun CardDivider() = HorizontalDivider(color = AppColors.Divider)

@Composable
fun InfoRow(
    label: String,
    value: String? = null,
    @DrawableRes icon: Int? = null,
    valueColor: Color = AppColors.Text,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) AppIcon(icon)
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        if (value != null) {
            Text(value, color = valueColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        }
        if (onClick != null) AppIcon(R.drawable.ic_chevron)
    }
}

@Composable
fun Chip(@DrawableRes icon: Int, text: String, color: Color) =
    Surface(shape = CircleShape, color = AppColors.Surface, contentColor = color) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, color)
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }

@Composable
fun Notice(text: String) = Surface(
    Modifier.fillMaxWidth(), ButtonShape, color = Color.Transparent, contentColor = AppColors.Text,
    border = BorderStroke(1.dp, AppColors.Warning),
) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
        AppIcon(R.drawable.ic_warning, AppColors.Warning)
        Text(text, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
fun textOf(@StringRes id: Int, vararg args: Any): String = stringResource(id, *args)
