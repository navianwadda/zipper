package com.livetvpro.app.ui.webview

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import androidx.core.content.ContextCompat
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Proxy
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.livetvpro.app.MainActivity

class WebActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private val popupWebViews = mutableListOf<WebView>()
    private var countDownTimer: CountDownTimer? = null
    private var pageLoaded = false
    private var timerStarted = false
    private var usingCustomTabs = false
    private var validated = false
    private var customTabLaunched = false
    private var customTabLaunchTimeMs = 0L

    private lateinit var timerLabel: TextView
    private var customTabDurationSeconds = 0L
    private var customTabStartTimeMs = 0L
    private var timerReceiverRegistered = false
    private val timerDoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == TimerService.ACTION_TIMER_DONE) onCustomTabTimerFinished()
        }
    }

    companion object {
        private const val EXTRA_URL              = "extra_url"
        private const val EXTRA_DURATION         = "extra_duration"
        private const val EXTRA_HIDE_AD_CONTENT  = "extra_hide_ad_content"
        private const val EXTRA_EXTERNAL_BROWSER = "extra_external_browser"
        const val RESULT_VALIDATED               = 100

        private val CUSTOM_TABS_BROWSERS = listOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
            "com.chrome.canary", "org.mozilla.firefox", "org.mozilla.firefox_beta",
            "com.microsoft.emmx", "com.brave.browser", "com.opera.browser",
            "com.opera.mini.native", "com.sec.android.app.sbrowser", "com.UCMobile.intl"
        )

        fun isCustomTabsSupported(context: Context): Boolean {
            val pm = context.packageManager
            val serviceIntent = Intent("android.support.customtabs.action.CustomTabsService")
            if (pm.queryIntentServices(serviceIntent, 0).isNotEmpty()) return true
            return CUSTOM_TABS_BROWSERS.any {
                try { pm.getPackageInfo(it, 0); true }
                catch (e: PackageManager.NameNotFoundException) { false }
            }
        }

        fun getCustomTabsPackage(context: Context): String? {
            val pm = context.packageManager
            val serviceIntent = Intent("android.support.customtabs.action.CustomTabsService")
            val resolved = pm.queryIntentServices(serviceIntent, 0)
            if (resolved.isNotEmpty()) return resolved.first().serviceInfo.packageName
            return CUSTOM_TABS_BROWSERS.firstOrNull {
                try { pm.getPackageInfo(it, 0); true }
                catch (e: PackageManager.NameNotFoundException) { false }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val url              = intent.getStringExtra(EXTRA_URL) ?: ""
        val durationSeconds  = intent.getLongExtra(EXTRA_DURATION, 10L)
        val hideAdContent    = intent.getBooleanExtra(EXTRA_HIDE_AD_CONTENT, true)
        val externalBrowser  = intent.getBooleanExtra(EXTRA_EXTERNAL_BROWSER, false)

        if (isVpnOrProxyActive()) {
            Toast.makeText(this, "Please disable VPN/Proxy to continue", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED); finish(); return
        }
        if (!hasInternet()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED); finish(); return
        }

        try {
            ContextCompat.registerReceiver(
                this, timerDoneReceiver,
                IntentFilter(TimerService.ACTION_TIMER_DONE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            timerReceiverRegistered = true
        } catch (_: Exception) {}

        when {
            externalBrowser && isCustomTabsSupported(this) -> {
                usingCustomTabs = true
                startCustomTabFlow(url, durationSeconds, inApp = false)
            }
            !hideAdContent && isCustomTabsSupported(this) -> {
                usingCustomTabs = true
                startCustomTabFlow(url, durationSeconds, inApp = true)
            }
            else -> {
                if (!isWebViewAvailable()) {
                    if (isCustomTabsSupported(this)) {
                        usingCustomTabs = true
                        startCustomTabFlow(url, durationSeconds, inApp = true)
                    } else {
                        Toast.makeText(this, "WebView is not available on this device", Toast.LENGTH_LONG).show()
                        setResult(RESULT_CANCELED)
                        finish()
                    }
                    return
                }
                launchWebView(url, durationSeconds, hideAdContent)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (usingCustomTabs && customTabLaunched && !validated) {
            if (System.currentTimeMillis() - customTabLaunchTimeMs < 2000L) return
            val elapsedSeconds = (System.currentTimeMillis() - customTabStartTimeMs) / 1000L
            if (elapsedSeconds >= customTabDurationSeconds) {
                TimerService.stop(this)
                onCustomTabTimerFinished()
            } else {
                TimerService.stop(this)
                setResult(RESULT_CANCELED)
                finish()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        TimerService.stop(this)
        if (timerReceiverRegistered) {
            try { unregisterReceiver(timerDoneReceiver) } catch (_: Exception) {}
            timerReceiverRegistered = false
        }
        countDownTimer?.cancel()
        webView?.stopLoading()
        webView?.destroy()
        webView = null
        popupWebViews.forEach { it.stopLoading(); it.destroy() }
        popupWebViews.clear()
    }

    override fun onBackPressed() {
        when {
            usingCustomTabs && !validated -> {
                TimerService.stop(this)
                setResult(RESULT_CANCELED)
                finish()
            }
            !usingCustomTabs && webView?.canGoBack() == true -> {
                webView?.goBack()
            }
            else -> {
                TimerService.stop(this)
                setResult(RESULT_CANCELED)
                finish()
            }
        }
    }

    private fun startCustomTabFlow(url: String, durationSeconds: Long, inApp: Boolean = false) {
        customTabDurationSeconds = durationSeconds
        customTabStartTimeMs     = System.currentTimeMillis()
        setContentView(View(this))

        customTabLaunched = true
        customTabLaunchTimeMs = System.currentTimeMillis()
        val launched = launchCustomTab(url, inApp)
        if (!launched) {
            usingCustomTabs = false
            launchWebView(url, durationSeconds, hideAdContent = false)
            return
        }

        TimerService.start(this, durationSeconds)
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) {
                Toast.makeText(applicationContext, "Ad started. Please wait ${durationSeconds}s…", Toast.LENGTH_LONG).show()
            }
        }, 3000L)
    }

    private fun launchCustomTab(url: String, inApp: Boolean = false): Boolean {
        val colorSchemeParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(Color.parseColor("#CC000000"))
            .build()
        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorSchemeParams)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .build()
        val pkg = getCustomTabsPackage(this)
        if (pkg != null) customTabsIntent.intent.setPackage(pkg)
        if (!inApp) {
            customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            customTabsIntent.launchUrl(this, Uri.parse(url))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun onCustomTabTimerFinished() {
        if (validated) return
        validated = true
        TimerService.stop(this)
        Toast.makeText(applicationContext, "Timer completed! You can go back now.", Toast.LENGTH_LONG).show()
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        })
        setResult(RESULT_VALIDATED)
        finish()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun launchWebView(url: String, durationSeconds: Long, hideAdContent: Boolean = true) {
        val dp   = resources.displayMetrics.density
        val root = FrameLayout(this)
        setContentView(root)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, (4 * dp).toInt()
            ).also { it.topMargin = (40 * dp).toInt() }
        }

        timerLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#AA000000"))
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
            text = "Waiting for page..."
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).also {
                it.gravity = Gravity.TOP or Gravity.END
                it.topMargin = (44 * dp).toInt()
                it.marginEnd = (8 * dp).toInt()
            }
        }

        val topBar = View(this).apply {
            setBackgroundColor(Color.parseColor("#CC000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, (40 * dp).toInt()
            )
        }

        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            val outValue = android.util.TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
            setBackgroundResource(outValue.resourceId)
            setColorFilter(Color.WHITE)
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = FrameLayout.LayoutParams(
                (48 * dp).toInt(), (48 * dp).toInt()
            ).also { it.gravity = Gravity.TOP or Gravity.END }
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
            post { requestFocus() }
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val userAgent = buildUserAgent()
        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            if (isTvDevice()) {
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
            cookieManager.setAcceptThirdPartyCookies(this, true)
            settings.apply {
                javaScriptEnabled                = true
                domStorageEnabled                = true
                databaseEnabled                  = true
                loadWithOverviewMode             = true
                useWideViewPort                  = true
                setSupportMultipleWindows(true)
                setSupportZoom(true)
                builtInZoomControls              = true
                displayZoomControls              = false
                allowFileAccess                  = true
                allowContentAccess               = true
                loadsImagesAutomatically         = true
                mixedContentMode                 = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = true
                setGeolocationEnabled(true)
                userAgentString = userAgent
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    view.loadUrl(request.url.toString()); return true
                }
                override fun onPageFinished(view: WebView, url: String) {
                    if (!pageLoaded && url != "about:blank") {
                        pageLoaded = true
                        if (!timerStarted) {
                            timerStarted = true
                            Toast.makeText(this@WebActivity,
                                "Ad started. Please wait ${durationSeconds}s…",
                                Toast.LENGTH_LONG).show()
                            startWebViewTimer(durationSeconds)
                        }
                    }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame && !pageLoaded)
                        Toast.makeText(this@WebActivity, "Failed to load page", Toast.LENGTH_SHORT).show()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                }
                override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                    callback.invoke(origin, true, false)
                }
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.grant(request.resources)
                }
                override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean {
                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                    val newWebView = WebView(view.context).apply {
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                                view.loadUrl(request.url.toString())
                                return true
                            }
                            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                                if (url != "about:blank") {
                                    view.loadUrl(url)
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCloseWindow(window: WebView) {
                                window.stopLoading()
                                window.destroy()
                                popupWebViews.remove(window)
                            }
                        }
                    }
                    popupWebViews.add(newWebView)
                    transport.webView = newWebView
                    resultMsg.sendToTarget()
                    return true
                }
            }
            loadUrl(url.ifEmpty { "about:blank" })
        }

        root.addView(webView)

        if (hideAdContent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                webView?.setRenderEffect(
                    android.graphics.RenderEffect.createBlurEffect(
                        40f, 40f, android.graphics.Shader.TileMode.CLAMP
                    )
                )
            }

            val blurScrim = FrameLayout(this).apply {
                setBackgroundColor(Color.parseColor("#D9000000"))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                isClickable = !isTvDevice()
                isFocusable = !isTvDevice()
            }

            val blurMessage = TextView(this).apply {
                text = "Ad content hidden\nPlease wait for the timer to finish"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).also { it.gravity = Gravity.CENTER }
            }

            root.addView(blurScrim)
            root.addView(blurMessage)
        }
        root.addView(topBar)
        root.addView(progressBar)
        root.addView(timerLabel)
        root.addView(closeBtn)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val statusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            (topBar.layoutParams as FrameLayout.LayoutParams).height = (40 * dp).toInt() + statusBarTop
            topBar.requestLayout()
            (progressBar.layoutParams as FrameLayout.LayoutParams).topMargin = (40 * dp).toInt() + statusBarTop
            progressBar.requestLayout()
            (timerLabel.layoutParams as FrameLayout.LayoutParams).topMargin = (44 * dp).toInt() + statusBarTop
            timerLabel.requestLayout()
            (closeBtn.layoutParams as FrameLayout.LayoutParams).topMargin = statusBarTop
            closeBtn.requestLayout()
            insets
        }
    }

    private fun startWebViewTimer(durationSeconds: Long) {
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(durationSeconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                timerLabel.text = "Closing in ${millisUntilFinished / 1000}s"
            }
            override fun onFinish() {
                if (isFinishing || isDestroyed) return
                timerLabel.text = "Done!"
                Toast.makeText(applicationContext, "Thank you for your support!", Toast.LENGTH_SHORT).show()
                setResult(RESULT_VALIDATED)
                finish()
            }
        }.start()
    }

    private fun buildUserAgent(): String =
        WebSettings.getDefaultUserAgent(this).replace(" wv", "")

    private fun isTvDevice(): Boolean {
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        return uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
            || packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
    }

    private fun isVpnOrProxyActive(): Boolean {
        val cm   = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true
        if (isTvDevice()) return false
        if (!Proxy.getDefaultHost().isNullOrEmpty()) return true
        if (!System.getProperty("http.proxyHost").isNullOrEmpty()) return true
        if (!System.getProperty("https.proxyHost").isNullOrEmpty()) return true
        return false
    }

    private fun isWebViewAvailable(): Boolean {
        return try {
            android.webkit.WebView(this).destroy()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun hasInternet(): Boolean {
        val cm   = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
