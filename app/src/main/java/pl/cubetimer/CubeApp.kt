package pl.cubetimer

import android.app.Application
import pl.cubetimer.data.CubeDatabase
import pl.cubetimer.data.SettingsStore
import pl.cubetimer.scramble.ScrambleProvider

/** Pojedyncze instancje współdzielone przez całą aplikację. */
class CubeApp : Application() {
    val db: CubeDatabase by lazy { CubeDatabase(this) }
    val settings: SettingsStore by lazy { SettingsStore(this) }
    val scrambles: ScrambleProvider by lazy { ScrambleProvider() }
    val feedback: Feedback by lazy { Feedback(this) }
}
