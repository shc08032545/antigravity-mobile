package com.antigravity.mobile

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import androidx.activity.OnBackPressedCallback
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

class MainActivity : AppCompatActivity() {

    companion object {
        private const val START_URL = "https://shc08032545.github.io/antigravity-mobile/"
        private const val OFFLINE_FALLBACK_URL = "file:///android_asset/www/index.html"
        private const val ANTIGRAVITY_WEB_URL = "https://antigravity.google.com/"
        private const val IN_APP_HOST = "shc08032545.github.io"
    }

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private var loadedFallback = false

    private var customTabsSession: CustomTabsSession? = null
    private var customTabsConnection: CustomTabsServiceConnection? = null
    private var customTabsBound = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root_container)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webView = findViewById(R.id.web_view)
        progressBar = findViewById(R.id.progress_bar)

        configureWebView()
        warmupCustomTabs()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(START_URL)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.setBackgroundColor(Color.parseColor("#0E0F12"))
        webView.overScrollMode = View.OVER_SCROLL_NEVER

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.allowFileAccess = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                // Capture target="_blank" or window.open() URLs via a lightweight temp WebView
                val tempWebView = WebView(this@MainActivity)
                tempWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString()
                        if (!url.isNullOrBlank()) {
                            handleUrl(url)
                        }
                        tempWebView.destroy()
                        return true
                    }
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                return handleUrl(url)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progressBar.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true && !loadedFallback) {
                    loadedFallback = true
                    webView.loadUrl(OFFLINE_FALLBACK_URL)
                }
            }
        }
    }

    /**
     * Routes internal GitHub Pages URLs inside the WebView, Telegram links to the native
     * Telegram app, and external HTTPS sites (like antigravity.google.com, Drive, GitHub)
     * to Chrome Custom Tabs so Google OAuth & passkeys work seamlessly.
     */
    private fun handleUrl(url: String): Boolean {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()

        // Keep bundled offline assets and our GitHub Pages apps inside the WebView.
        if (scheme == "file" || host == IN_APP_HOST) {
            if (webView.url != url) {
                webView.loadUrl(url)
            }
            return true
        }

        // Open Telegram deep links directly in the native Telegram app.
        if (scheme == "tg" || host == "t.me" || host == "telegram.me") {
            return openExternalApp(uri)
        }

        // Open HTTPS URLs (Antigravity Web, Google Drive, GitHub) in Chrome Custom Tabs.
        if (scheme == "https" || scheme == "http") {
            openCustomTab(uri)
            return true
        }

        return openExternalApp(uri)
    }

    private fun openCustomTab(uri: Uri) {
        val darkParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(ContextCompat.getColor(this, R.color.custom_tab_toolbar_dark))
            .setNavigationBarColor(ContextCompat.getColor(this, R.color.custom_tab_nav_dark))
            .build()

        val customTabsIntent = CustomTabsIntent.Builder(customTabsSession)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(darkParams)
            .setUrlBarHidingEnabled(true)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .build()

        try {
            customTabsIntent.launchUrl(this, uri)
        } catch (_: ActivityNotFoundException) {
            openExternalApp(uri)
        }
    }

    private fun openExternalApp(uri: Uri): Boolean {
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun warmupCustomTabs() {
        val pkg = CustomTabsClient.getPackageName(this, null) ?: return
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(
                name: ComponentName,
                client: CustomTabsClient
            ) {
                client.warmup(0L)
                customTabsSession = client.newSession(null)?.also { session ->
                    session.mayLaunchUrl(Uri.parse(ANTIGRAVITY_WEB_URL), null, null)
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
            // Ignore if restricted by device policy.
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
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
        webView.destroy()
        super.onDestroy()
    }
}
