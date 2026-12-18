@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.palmdesk

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

val palette @Composable get() = MaterialTheme.colorScheme
val corner = RoundedCornerShape(5.dp)
val panelShape = RoundedCornerShape(10.dp)
val sheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

@Composable
fun DeskTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) darkColorScheme(
        primary = Color(0xff60cdff), onPrimary = Color(0xff002536),
        background = Color(0xff1d2024), onBackground = Color(0xfff4f5f7),
        surface = Color(0xff2a2d31), onSurface = Color(0xfff4f5f7),
        surfaceContainer = Color(0xff303338), surfaceContainerLow = Color(0xff24272b),
        surfaceContainerHigh = Color(0xff36393d), surfaceVariant = Color(0xff3a3e42),
        onSurfaceVariant = Color(0xffc2c7cd), outline = Color(0xff999fa7),
        outlineVariant = Color(0xff43464b), surfaceTint = Color.Transparent
    ) else lightColorScheme(
        primary = Color(0xff0067b8), onPrimary = Color.White,
        background = Color(0xfff3f5f8), onBackground = Color(0xff1b1c1f),
        surface = Color(0xfffefefe), onSurface = Color(0xff1b1c1f),
        surfaceContainer = Color.White, surfaceContainerLow = Color(0xfff7f9fc),
        surfaceContainerHigh = Color.White, surfaceVariant = Color(0xffe7edf4),
        onSurfaceVariant = Color(0xff535b65), outline = Color(0xff767e86),
        outlineVariant = Color(0xffdce1e7), surfaceTint = Color.Transparent
    )
    val base = Typography()
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(extraSmall = corner, small = corner, medium = panelShape,
            large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(14.dp)),
        typography = base.copy(
            bodyLarge = base.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
            bodyMedium = base.bodyMedium.copy(letterSpacing = 0.sp),
            labelLarge = base.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp),
            headlineSmall = base.headlineSmall.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}

@Composable
fun Primary(label: String, run: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    Button(
        onClick = run, shape = corner, interactionSource = source,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.primary.copy(if (down) .82f else 1f)),
        border = BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.16f),Color.Black.copy(.16f))))
    ) { Text(label, fontWeight = FontWeight.Medium) }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    val offset by animateDpAsState(if (checked) 22.dp else 4.dp, tween(140), label = "thumb")
    val track by animateColorAsState(if (checked) palette.primary else Color.Transparent, tween(140), label = "track")
    Row(Modifier.fillMaxWidth().clip(corner).toggleable(checked, role = Role.Switch, onValueChange = change)
        .heightIn(min = 54.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Box(Modifier.size(40.dp,22.dp).background(track,CircleShape)
            .border(1.dp, if (checked) palette.primary else palette.outline, CircleShape)) {
            Box(Modifier.align(Alignment.CenterStart).offset(x = offset).size(14.dp)
                .background(if (checked) palette.onPrimary else palette.onSurfaceVariant, CircleShape))
        }
    }
}

@Composable
fun DeskSlider(label: String, value: Float, bounds: ClosedFloatingPointRange<Float>,
               modifier: Modifier = Modifier, change: (Float) -> Unit, finish: () -> Unit) {
    val primary = palette.primary
    val inactive = palette.outline.copy(.55f)
    val fraction = (value - bounds.start) / (bounds.endInclusive - bounds.start)
    Slider(value, change, modifier.semantics { contentDescription = label }, valueRange = bounds,
        onValueChangeFinished = finish,
        thumb = {
            Box(Modifier.size(22.dp).shadow(2.dp,CircleShape).background(palette.surface,CircleShape)
                .border(1.dp,palette.outlineVariant,CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).background(primary,CircleShape))
            }
        },
        track = {
            Box(Modifier.fillMaxWidth().height(4.dp).background(inactive,CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight().background(primary,CircleShape))
            }
        })
}
