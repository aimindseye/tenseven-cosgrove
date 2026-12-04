package io.github.aimindseye.tenseven.cosgrove.ui.design

import android.app.Activity
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.aimindseye.tenseven.cosgrove.core.Appearance

private val TouchTarget = 48.dp
private val ListRowHeight = 56.dp
private val AccentBarWidth = 3.dp

private val Accent = Color(0xFF2E9BD6)
private val Night = Color(0xFF000000)

private val DarkColors: ColorScheme =
    darkColorScheme(
        primary = Accent,
        onPrimary = Color.Black,
        background = Night,
        onBackground = Color(0xFFEDEDED),
        surface = Night,
        onSurface = Color(0xFFEDEDED),
        surfaceVariant = Color(0xFF161C24),
        onSurfaceVariant = Color(0xFFB8BEC6),
        outlineVariant = Color(0xFF2A323C),
    )

private val LightColors: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF16709F),
        onPrimary = Color.White,
        background = Color(0xFFFAFAFA),
        onBackground = Color(0xFF14181D),
        surface = Color(0xFFFAFAFA),
        onSurface = Color(0xFF14181D),
        surfaceVariant = Color(0xFFE8ECF0),
        onSurfaceVariant = Color(0xFF444B54),
        outlineVariant = Color(0xFFC4CAD2),
    )

/** The phone's colours (Material You, Android 12+) or TenSeven's black with the blue accent; both follow light/dark. */
@Composable
fun CosgroveTheme(
    window: Window,
    appearance: Appearance,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors =
        when {
            appearance == Appearance.Phone -> {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            dark -> {
                DarkColors
            }

            else -> {
                LightColors
            }
        }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            (view.context as? Activity)?.window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        }
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Screen padding on all sides. */
fun Modifier.screenPadding(): Modifier = padding(Spacing.ScreenHorizontal, Spacing.ScreenVertical)

@Composable
fun ScrollableScreen(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .screenPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.Lg),
            content = content,
        )
    }
}

@Composable
fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    onClick: () -> Unit,
) {
    if (primary) {
        Button(
            onClick = onClick,
            modifier = modifier.heightIn(min = TouchTarget),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(text)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = TouchTarget),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(text)
        }
    }
}

@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.Sm)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Box(
            Modifier
                .padding(top = Spacing.Xs)
                .width(Spacing.Xxxl)
                .height(AccentBarWidth)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val background = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(background)
                .clickable(onClick = onClick)
                .heightIn(min = ListRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(AccentBarWidth)
                .height(Spacing.Xxl)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
        )
        Column(Modifier.weight(1f).padding(horizontal = Spacing.Lg), verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
