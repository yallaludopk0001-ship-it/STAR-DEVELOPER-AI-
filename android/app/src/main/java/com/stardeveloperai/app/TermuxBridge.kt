package com.stardeveloperai.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Starts the paired worker using Termux RUN_COMMAND after one-time user opt-in. */
object TermuxBridge {
    fun startWorker(context: Context) {
        // Read the project root from the private Termux env file, with known paths as fallbacks.
        val command = "CONFIG=\"\$HOME/.config/star-relay/env\"; " +
            "if [ -f \"\$CONFIG\" ]; then set -a; . \"\$CONFIG\"; set +a; fi; " +
            "ROOT=\"\${STAR_RELAY_PROJECT_ROOT:-\$HOME/star-key/STAR-DEVELOPER-AI-}\"; " +
            "[ -d \"\$ROOT/termux_agent\" ] || ROOT=\"\$HOME/STAR-DEVELOPER-AI-\"; " +
            "exec /data/data/com.termux/files/usr/bin/bash \"\$ROOT/termux_agent/start_worker.sh\""
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            component = ComponentName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
            putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        }
        try {
            context.startService(intent)
            Toast.makeText(context, "Termux worker start requested.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Install Termux and enable Allow external apps in Termux settings.", Toast.LENGTH_LONG).show()
        }
    }
}
