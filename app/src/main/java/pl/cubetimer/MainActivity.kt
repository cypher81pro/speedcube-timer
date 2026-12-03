package pl.cubetimer

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.cubetimer.data.ThemeMode
import pl.cubetimer.ui.AppRoot
import pl.cubetimer.ui.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            CubeTheme(settings.themeMode, settings.accent) {
                AppRoot(vm)
            }
        }
    }
}

@Composable
fun CubeTheme(mode: ThemeMode, accent: Long, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val a = Color(accent)
    val scheme = if (dark) {
        darkColorScheme(
            primary = a, onPrimary = Color.White, secondary = a, tertiary = a,
            primaryContainer = a.copy(alpha = 0.25f), onPrimaryContainer = Color.White,
            secondaryContainer = a.copy(alpha = 0.25f), onSecondaryContainer = Color.White,
            background = Color(0xFF0B0B0C), onBackground = Color(0xFFEDEDED),
            surface = Color(0xFF0B0B0C), onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF1C1C1F), onSurfaceVariant = Color(0xFFBDBDBD),
            surfaceContainer = Color(0xFF1C1C1F), surfaceContainerHigh = Color(0xFF232327),
            surfaceContainerHighest = Color(0xFF2A2A2E), surfaceContainerLow = Color(0xFF161618),
            outline = Color(0xFF8A8A8E), outlineVariant = Color(0xFF2E2E32),
        )
    } else {
        lightColorScheme(
            primary = a, onPrimary = Color.White, secondary = a, tertiary = a,
            primaryContainer = a.copy(alpha = 0.18f), secondaryContainer = a.copy(alpha = 0.18f),
            surfaceContainer = Color(0xFFF1F1F3), surfaceVariant = Color(0xFFF1F1F3),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
