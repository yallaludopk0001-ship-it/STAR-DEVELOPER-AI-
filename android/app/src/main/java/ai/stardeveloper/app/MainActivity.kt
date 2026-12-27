package ai.stardeveloper.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StarDeveloperHome()
                }
            }
        }
    }
}

@Composable
private fun StarDeveloperHome() {
    var endpoint by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not connected") }
    var detail by remember { mutableStateOf("Add your STAR DEVELOPER AI HTTPS server URL to check STAR CONNECT.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("STAR DEVELOPER AI", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Your AI development workspace", style = MaterialTheme.typography.bodyLarge)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Workspace", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Android app foundation")
                Text("Backend: FastAPI")
                Text("Secure transport: HTTPS")
            }
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("STAR CONNECT", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(status, style = MaterialTheme.typography.labelLarge)
                }
                Text("Connect this app to your STAR DEVELOPER AI backend.")
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Backend HTTPS URL") },
                    placeholder = { Text("https://your-domain.example") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            status = "Checking"
                            val result = checkStarConnect(endpoint)
                            status = result.first
                            detail = result.second
                            loading = false
                        }
                    },
                    enabled = !loading && endpoint.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (loading) CircularProgressIndicator()
                    else Text("Check connection")
                }
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            "Security: this first release checks connection status only. It does not execute terminal commands or expose credentials.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private suspend fun checkStarConnect(rawEndpoint: String): Pair<String, String> = withContext(Dispatchers.IO) {
    val base = rawEndpoint.trim().trimEnd('/')
    if (!base.startsWith("https://", ignoreCase = true)) {
        return@withContext "HTTPS required" to "For security, remote connections must use HTTPS."
    }
    try {
        val connection = (URL("$base/api/star-connect/status").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                "Server error" to "Backend returned HTTP $code."
            } else {
                val json = JSONObject(body)
                val connected = json.optBoolean("remote_gateway_connected", false)
                val state = json.optString("connection_status", "unknown")
                if (connected) "Connected" to "Backend reports an authenticated gateway connection."
                else "Backend reachable" to "STAR CONNECT API responded. Gateway state: $state."
            }
        } finally {
            connection.disconnect()
        }
    } catch (error: Exception) {
        "Connection failed" to (error.message ?: "Could not reach the backend.")
    }
}
