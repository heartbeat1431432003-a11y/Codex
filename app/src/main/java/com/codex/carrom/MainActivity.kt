package com.codex.carrom

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val button = Button(this).apply {
            text = "Start Codex Carrom Overlay"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    startService(Intent(this@MainActivity, OverlayService::class.java))
                    packageManager.getLaunchIntentForPackage("com.miniclip.carrom")?.let { startActivity(it) }
                    Toast.makeText(
                        this@MainActivity,
                        "Codex Overlay Started",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        setContentView(button)
    }
}

