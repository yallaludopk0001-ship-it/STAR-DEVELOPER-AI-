package ai.stardeveloper.connect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val secrets = SecretStore(this)
        setContent {
            MaterialTheme {
                ConnectScreen(secrets)
            }
        }
    }
}

@Composable
private fun ConnectScreen(secrets: SecretStore) {
    var endpoint by remember { mutableStateOf(secrets.read("endpoint") ?: "http://127.0.0.1:8765/mcp") }
    var token by remember { mutableStateOf(secrets.read("token") ?: "") }
    var status by remember { mutableStateOf("Not tested") }
    var tools by remember { mutableStateOf(emptyList<String>()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("STAR CONNECT AI", style = MaterialTheme.typography.headlineMedium)
            Text("Secure MCP connection manager", style = MaterialTheme.typography.titleMedium)
            Text("Configure your Termux gateway. Localhost is for this Android device only; remote access requires a separately secured HTTPS tunnel.")
            OutlinedTextField(
                value = endpoint, onValueChange = { endpoint = it },
                label = { Text("MCP endpoint") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = token, onValueChange = { token = it },
                label = { Text("Gateway bearer token") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, visualTransformation = PasswordVisualTransformation()
            )
            Button(
                onClick = {
                    secrets.write("endpoint", endpoint.trim())
                    secrets.write("token", token)
                    status = "Configuration saved on this device"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save securely") }

            Button(
                enabled = !busy && endpoint.isNotBlank() && token.length >= 40,
                onClick = {
                    busy = true
                    status = "Connecting…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { McpProbe.listTools(endpoint.trim(), token) }
                        }
                        result.onSuccess {
                            tools = it
                            status = "MCP connection verified · ${it.size} tools found"
                        }.onFailure {
                            status = "Connection failed: ${it.message ?: it.javaClass.simpleName}"
                            tools = emptyList()
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Testing…" else "Test MCP and list tools") }

            Text("Status: $status", style = MaterialTheme.typography.titleSmall)
            if (tools.isNotEmpty()) {
                Text("Available MCP tools", style = MaterialTheme.typography.titleMedium)
                tools.forEach { Text("• $it") }
            }
            HorizontalDivider()
            Text("Safety", style = MaterialTheme.typography.titleMedium)
            Text("This app only tests the configured MCP endpoint and lists tools. It does not run arbitrary shell commands, expose files, or automatically connect this ChatGPT conversation.")
            Text("Never share your bearer token. For remote use, require HTTPS and keep the Termux gateway bound to 127.0.0.1.")
        }
    }
}

private object McpProbe {
    fun listTools(endpoint: String, token: String): List<String> {
        val parsedEndpoint = URL(endpoint)
        val secureRemote = parsedEndpoint.protocol.equals("https", ignoreCase = true)
        val loopbackHttp = parsedEndpoint.protocol.equals("http", ignoreCase = true) &&
            parsedEndpoint.host.lowercase() in setOf("127.0.0.1", "localhost")
        require(secureRemote || loopbackHttp) {
            "Use HTTPS remotely, or exact localhost/127.0.0.1 for on-device testing."
        }
        val init = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "initialize")
            put("params", JSONObject().apply {
                put("protocolVersion", "2025-03-26")
                put("capabilities", JSONObject())
                put("clientInfo", JSONObject().put("name", "star-connect-android").put("version", "0.1.0"))
            })
        }
        val first = post(endpoint, token, init.toString(), null)
        val session = first.second
        val initialized = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", "notifications/initialized")
        }
        post(endpoint, token, initialized.toString(), session)
        val list = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 2)
            put("method", "tools/list")
            put("params", JSONObject())
        }
        val response = post(endpoint, token, list.toString(), session).first
        val json = extractJson(response)
        val array = json.optJSONObject("result")?.optJSONArray("tools")
            ?: error("MCP response did not contain a tools array")
        return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("name") }
    }

    private fun post(endpoint: String, token: String, body: String, session: String?): Pair<String, String?> {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            if (session != null) setRequestProperty("Mcp-Session-Id", session)
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            check(code in 200..299) { "HTTP $code: ${response.take(300)}" }
            return response to connection.getHeaderField("Mcp-Session-Id")
        } finally {
            connection.disconnect()
        }
    }

    private fun extractJson(body: String): JSONObject {
        val data = body.lineSequence().firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim()
        val candidate = data ?: body.trim()
        return JSONObject(candidate)
    }
}

private class SecretStore(private val activity: ComponentActivity) {
    private val prefs = activity.getSharedPreferences("star_connect_secure", MODE_PRIVATE)
    private val alias = "star-connect-aes-key"

    fun write(name: String, value: String) {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? javax.crypto.SecretKey
        val key = existing ?: run {
            val generator = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore")
            generator.init(
                android.security.keystore.KeyGenParameterSpec.Builder(
                    alias,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true).build()
            )
            generator.generateKey()
        }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        prefs.edit().putString(name, android.util.Base64.encodeToString(packed, android.util.Base64.NO_WRAP)).apply()
    }

    fun read(name: String): String? {
        val packed = prefs.getString(name, null) ?: return null
        return runCatching {
            val bytes = android.util.Base64.decode(packed, android.util.Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, 12)
            val encrypted = bytes.copyOfRange(12, bytes.size)
            val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = keyStore.getKey(alias, null) as javax.crypto.SecretKey
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object { private const val MODE_PRIVATE = android.content.Context.MODE_PRIVATE }
}
