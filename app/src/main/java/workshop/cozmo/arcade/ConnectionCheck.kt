package workshop.cozmo.arcade

import android.content.Intent
import android.net.ConnectivityManager
import android.provider.Settings
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

@Composable
internal fun ConnectionCheck() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) {
        Text("Open Wi-Fi settings")
    }
    OutlinedButton(enabled = !checking, onClick = {
        checking = true
        scope.launch {
            try {
                result = RobotProbe.check(context.getSystemService(ConnectivityManager::class.java))
            } finally { checking = false }
        }
    }) { Text(if (checking) "Checking…" else "Check Cozmo connection") }
    if (result.isNotEmpty()) Text(result)
}
