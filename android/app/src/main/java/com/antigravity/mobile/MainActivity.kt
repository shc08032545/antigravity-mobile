package com.antigravity.mobile

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    companion object {
        const val ANTIGRAVITY_URL = "https://antigravity.google.com/"
        const val STUDIO_PWA_URL = "https://shc08032545.github.io/antigravity-mobile/"
        private const val PREFS_NAME = "antigravity_mobile_prefs"
        private const val KEY_AUTO_LAUNCH = "auto_launch"
        private const val STATE_AUTO_LAUNCHED = "state_auto_launched"

        private val PREFERRED_BROWSERS = listOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
        )
    }

    private var activeUrl: String = ANTIGRAVITY_URL
    private var hasAutoLaunched = false

    private var customTabsSession: CustomTabsSession? = null
    private var customTabsConnection: CustomTabsServiceConnection? = null
    private var customTabsBound = false
    private var preferredBrowserPkg: String? = null

    private lateinit var tvStatus: TextView
    private lateinit var tvTargetUrl: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root_scroll)
        val container = findViewById<View>(R.id.main_container)
        val initialTop = container.paddingTop
        val initialBottom = container.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            container.setPadding(
                container.paddingLeft,
                initialTop + bars.top,
                container.paddingRight,
                initialBottom + bars.bottom
            )
            insets
        }

        tvStatus = findViewById(R.id.tv_status)
        tvTargetUrl = findViewById(R.id.tv_target_url)

        activeUrl = extractSafeAntigravityUrl(intent)
        hasAutoLaunched = savedInstanceState?.getBoolean(STATE_AUTO_LAUNCHED, false) ?: false
        preferredBrowserPkg = CustomTabsClient.getPackageName(this, PREFERRED_BROWSERS, true)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val autoLaunchSwitch = findViewById<MaterialSwitch>(R.id.switch_auto_launch)
        val autoLaunchEnabled = prefs.getBoolean(KEY_AUTO_LAUNCH, true)
        autoLaunchSwitch.isChecked = autoLaunchEnabled
        autoLaunchSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_AUTO_LAUNCH, isChecked).apply()
        }

        findViewById<MaterialButton>(R.id.btn_open_antigravity).setOnClickListener {
            launchCustomTab(activeUrl)
        }

        findViewById<MaterialButton>(R.id.btn_open_webview).setOnClickListener {
            startActivity(
                Intent(this, WebViewActivity::class.java).putExtra(WebViewActivity.EXTRA_URL, activeUrl)
            )
        }

        findViewById<MaterialButton>(R.id.btn_open_chrome).setOnClickListener {
            openInBrowser(activeUrl)
        }

        findViewById<MaterialButton>(R.id.btn_open_studio).setOnClickListener {
            startActivity(
                Intent(this, WebViewActivity::class.java).putExtra(WebViewActivity.EXTRA_URL, STUDIO_PWA_URL)
            )
        }

        warmupCustomTabs(activeUrl)
        refreshUi()

        val isDeepLink = intent?.action == Intent.ACTION_VIEW && intent.data != null
        if (isDeepLink || (savedInstanceState == null && autoLaunchEnabled && !hasAutoLaunched && isOnline())) {
            hasAutoLaunched = true
            launchCustomTab(activeUrl)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeUrl = extractSafeAntigravityUrl(intent)
        refreshUi()
        if (intent.action == Intent.ACTION_VIEW) {
            launchCustomTab(activeUrl)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AUTO_LAUNCHED, hasAutoLaunched)
    }

    override fun onDestroy() {
        if (customTabsBound && customTabsConnection != null) {
            try {
                unbindService(customTabsConnection!!)
            } catch (_: IllegalArgumentException) {
                // Already unbound.
            }
            customTabsBound = false
        }
        super.onDestroy()
    }

    private fun refreshUi() {
        tvTargetUrl.text = activeUrl
        if (isOnline()) {
            val label = if (preferredBrowserPkg != null) {
                "● ออนไลน์ • พร้อมเปิดผ่าน Chrome Custom Tab"
            } else {
                "● ออนไลน์ • พร้อมเปิดผ่านเบราว์เซอร์"
            }
            tvStatus.text = label
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.ag_accent_teal))
        } else {
            tvStatus.text = "● ไม่มีอินเทอร์เน็ต • กรุณาตรวจสอบการเชื่อมต่อ"
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.ag_primary))
        }
    }

    private fun launchCustomTab(url: String) {
        if (!isOnline()) {
            refreshUi()
            Toast.makeText(this, "ไม่มีอินเทอร์เน็ต กรุณาลองใหม่อีกครั้ง", Toast.LENGTH_SHORT).show()
            return
        }

        val uri = Uri.parse(url)
        val darkParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(ContextCompat.getColor(this, R.color.custom_tab_toolbar_dark))
            .setNavigationBarColor(ContextCompat.getColor(this, R.color.custom_tab_nav_dark))
            .build()

        val intent = CustomTabsIntent.Builder(customTabsSession)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(darkParams)
            .setUrlBarHidingEnabled(true)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setInstantAppsEnabled(false)
            .build()

        preferredBrowserPkg?.let { intent.intent.setPackage(it) }

        try {
            intent.launchUrl(this, uri)
        } catch (_: ActivityNotFoundException) {
            openInBrowser(url)
        }
    }

    private fun openInBrowser(url: String) {
        val uri = Uri.parse(url)
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            preferredBrowserPkg?.let { setPackage(it) }
        }
        try {
            startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "ไม่พบเบราว์เซอร์ในเครื่อง", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun warmupCustomTabs(url: String) {
        val pkg = preferredBrowserPkg ?: return
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(
                name: ComponentName,
                client: CustomTabsClient
            ) {
                client.warmup(0L)
                customTabsSession = client.newSession(null)?.also { session ->
                    session.mayLaunchUrl(Uri.parse(url), null, null)
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                customTabsSession = null
            }
        }

        try {
            if (CustomTabsClient.bindCustomTabsService(this, pkg, connection)) {
                customTabsConnection = connection
                customTabsBound = true
            }
        } catch (_: SecurityException) {
            // Ignore if restricted.
        }
    }

    private fun extractSafeAntigravityUrl(intent: Intent?): String {
        val raw = intent?.dataString?.trim().orEmpty()
        if (raw.startsWith("https://antigravity.google.com")) {
            return raw
        }
        return ANTIGRAVITY_URL
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
