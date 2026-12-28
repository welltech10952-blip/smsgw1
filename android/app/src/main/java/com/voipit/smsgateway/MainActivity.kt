package com.voipit.smsgateway

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private val requiredPermissions = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.SEND_SMS)
        // Some devices (dual-SIM, certain OEM builds) need this for
        // SmsManager to resolve the right subscription even though it's
        // not in the official SmsManager docs as required.
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val serverUrlInput = findViewById<EditText>(R.id.serverUrlInput)
        val tokenInput = findViewById<EditText>(R.id.tokenInput)
        val statusText = findViewById<TextView>(R.id.statusText)

        serverUrlInput.setText(Config.getServerUrl(this))
        tokenInput.setText(Config.getToken(this))
        updateStatus(statusText)

        findViewById<Button>(R.id.saveButton).setOnClickListener {
            Config.save(this, serverUrlInput.text.toString(), tokenInput.text.toString())
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.grantPermissionsButton).setOnClickListener {
            requestPermissionsAndBatteryExemption()
        }

        findViewById<Button>(R.id.startButton).setOnClickListener {
            if (!Config.isConfigured(this)) {
                Toast.makeText(this, "Enter and save a server URL and token first", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (!hasAllPermissions()) {
                Toast.makeText(this, "Grant SMS permissions first", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            startForegroundService(Intent(this, RelayService::class.java))
            updateStatus(statusText, running = true)
        }

        findViewById<Button>(R.id.stopButton).setOnClickListener {
            stopService(Intent(this, RelayService::class.java))
            updateStatus(statusText, running = false)
        }

        requestPermissionsAndBatteryExemption()
    }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestPermissionsAndBatteryExemption() {
        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1001)
        }

        val powerManager = getSystemService(android.os.PowerManager::class.java)
        if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                ))
            } catch (_: Exception) {
                // Some OEMs restrict this intent; not fatal, just less reliable in the background.
            }
        }
    }

    private fun updateStatus(statusText: TextView, running: Boolean? = null) {
        statusText.text = when (running) {
            true -> "Status: running"
            false -> "Status: stopped"
            null -> "Status: unknown (tap Start)"
        }
    }
}
