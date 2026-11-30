package com.example.jarviscontrol

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.webkit.*
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, JarvisDeviceAdmin::class.java)

        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)

        if (!dpm.isAdminActive(adminComponent)) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            startActivity(intent)
        }

        val webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.grant(request.resources)
            }
        }

        webView.addJavascriptInterface(JarvisBridge(), "AndroidControl")

        webView.loadUrl("https://vg2517106-gif.github.io/jarvis-apk/")
    }

    inner class JarvisBridge {
        @JavascriptInterface
        fun lockScreen() {
            if (dpm.isAdminActive(adminComponent)) {
                dpm.lockNow()
            } else {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Pehle Device Admin ON karein", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openApp(packageName: String) {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "App nahi mila", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun pressHome() {
            JarvisAccessibilityService.instance?.goHome()
        }

        @JavascriptInterface
        fun pressBack() {
            JarvisAccessibilityService.instance?.goBack()
        }

        @JavascriptInterface
        fun openAccessibilitySettings() {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
}
