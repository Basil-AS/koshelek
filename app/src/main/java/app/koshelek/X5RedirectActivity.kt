package app.koshelek

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class X5RedirectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        lifecycleScope.launch {
            val result = try {
                requireNotNull(uri) { "X5 ID redirect URI missing" }
                (application as KoshelekApplication).x5IdRepository.completeRedirect(uri)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                error.message ?: "Вход X5 не выполнен"
            }
            startActivity(Intent(this@X5RedirectActivity, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                .putExtra(MainActivity.EXTRA_X5_RESULT, result)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
        }
    }
}
