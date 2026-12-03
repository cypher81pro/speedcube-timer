package pl.cubetimer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.cubetimer.core.Wca
import pl.cubetimer.core.WcaProfile
import java.net.HttpURLConnection
import java.net.URL

object WcaClient {
    /** Pobiera profil zawodnika z publicznego API WCA. Zwraca (profil, surowy JSON). */
    suspend fun fetch(wcaId: String): Pair<WcaProfile, String> = withContext(Dispatchers.IO) {
        val conn = URL(Wca.personUrl(wcaId)).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SpeedcubeTimer-Android/0.1")
        try {
            when (val code = conn.responseCode) {
                200 -> {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    Wca.parsePerson(text) to text
                }
                404 -> throw IllegalStateException("Nie znaleziono zawodnika o WCA ID $wcaId")
                else -> throw IllegalStateException("Serwer WCA odpowiedział kodem $code")
            }
        } finally {
            conn.disconnect()
        }
    }
}
