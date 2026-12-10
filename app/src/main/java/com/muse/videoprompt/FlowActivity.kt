package com.muse.videoprompt

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * FlowActivity — WebView in-app untuk Flow / Gemini (Mode Flow v2.2).
 *
 * JUJUR — baca sebelum memakai:
 * 1. WebView ini hanya MEMBUKA situs Flow / Gemini di dalam APK, seperti
 *    pola NunoPlayerActivity di Moyejuluk (player resmi di WebView).
 *    App TIDAK generate video sendiri dan TIDAK mengklik/mengisi apa pun
 *    di halaman Google: upload frame + tekan Generate di Flow tetap
 *    manual oleh user. Kredit Google AI Pro kepotong di situs Google.
 * 2. Login Google di dalam WebView kadang diblokir Google
 *    ("disallowed_useragent"). Kalau login diblokir, pakai tombol
 *    BUKA DI CHROME — URL yang sama dibuka di aplikasi Chrome dengan
 *    login Google yang sudah ada di sana. TIDAK diklaim WebView pasti
 *    bisa login.
 * 3. Editor Flow dibuat untuk desktop — di layar HP mungkin ada fitur
 *    yang sempit. Tombol "Situs Desktop" mengganti user-agent ke Chrome
 *    desktop dan memuat ulang halaman.
 * 4. Cookie dipertahankan supaya login Google tersimpan antar sesi.
 *    File chooser diaktifkan supaya user bisa upload video/foto/frame
 *    dari WebView (mis. frame dari Downloads/VideoPromptMaker/).
 *
 * Tanpa AndroidX/dependensi tambahan, tanpa iklan, tanpa root.
 */
class FlowActivity : Activity() {

    companion object {
        const val EXTRA_URL = "url"
        const val URL_FLOW = "https://flow.google.com"
        const val URL_GEMINI = "https://gemini.google.com"
        private const val REQ_FILE_CHOOSER = 2001
        private const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }

    // --- warna tema gelap Material 3 (sama dengan MainActivity) ---
    private val COLOR_BG = 0xFF121212.toInt()
    private val COLOR_CARD = 0xFF1E1E1E.toInt()
    private val COLOR_ACCENT = 0xFFBB86FC.toInt()
    private val COLOR_TEXT = 0xFFFFFFFF.toInt()
    private val COLOR_DIM = 0xFFB3B3B3.toInt()

    private lateinit var webView: WebView
    private lateinit var tvTitle: TextView
    private lateinit var btnDesktop: Button
    private var startUrl: String = URL_FLOW
    private var mobileUa: String = ""
    private var desktopMode: Boolean = false
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Int, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }

    private fun smallButton(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(COLOR_ACCENT)
            background = roundedBg(Color.TRANSPARENT, 20, COLOR_ACCENT)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply { marginEnd = dp(6) }
            setOnClickListener { onClick() }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startUrl = intent.getStringExtra(EXTRA_URL) ?: URL_FLOW
        val startTitle = if (startUrl.contains("gemini")) "Gemini" else "Flow"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // ---------- Bar atas ----------
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_CARD)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        tvTitle = TextView(this).apply {
            text = "$startTitle — memuat…"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_TEXT)
        }
        bar.addView(tvTitle)
        bar.addView(TextView(this).apply {
            text = "Login dengan akun Google Pro kamu di sini. Google kadang " +
                "memblokir login di dalam WebView — kalau diblokir, tekan " +
                "BUKA DI CHROME."
            textSize = 13f
            setTextColor(COLOR_DIM)
            setPadding(0, dp(4), 0, dp(2))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val btnFlow = smallButton("Flow") { loadSite(URL_FLOW) }
        val btnGemini = smallButton("Gemini") { loadSite(URL_GEMINI) }
        btnDesktop = smallButton("Situs Desktop: OFF") { toggleDesktop() }
        val btnChrome = smallButton("Buka di Chrome") { openInChrome() }
        row.addView(btnFlow)
        row.addView(btnGemini)
        row.addView(btnDesktop)
        row.addView(btnChrome)
        bar.addView(row)
        root.addView(bar)

        // ---------- WebView ----------
        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1f
            )
        }
        root.addView(webView)
        setupWebView()
        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(startUrl)
        }
        setContentView(root)
    }

    private fun setupWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        mobileUa = settings.userAgentString

        // Cookie dipertahankan supaya login Google tersimpan antar sesi.
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                view?.loadUrl(url)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                tvTitle.text = view?.title?.takeIf { it.isNotEmpty() } ?: (url ?: "")
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            // File chooser: user bisa upload video/foto/frame dari WebView.
            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
                try {
                    startActivityForResult(
                        Intent.createChooser(intent, "Pilih file untuk di-upload"),
                        REQ_FILE_CHOOSER
                    )
                } catch (e: Exception) {
                    filePathCallback = null
                    Toast.makeText(
                        this@FlowActivity,
                        "Pemilih file gagal dibuka.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                request.grant(request.resources)
            }
        }
    }

    private fun loadSite(url: String) {
        webView.loadUrl(url)
    }

    private fun toggleDesktop() {
        desktopMode = !desktopMode
        webView.settings.userAgentString =
            if (desktopMode) DESKTOP_UA else mobileUa
        btnDesktop.text =
            if (desktopMode) "Situs Desktop: ON" else "Situs Desktop: OFF"
        webView.reload()
    }

    /** Fallback jujur: buka URL yang sama di aplikasi Chrome (bukan WebView). */
    private fun openInChrome() {
        val url = webView.url ?: startUrl
        val chrome = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.android.chrome")
        }
        try {
            startActivity(chrome)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e2: Exception) {
                Toast.makeText(
                    this,
                    "Tidak ada browser yang bisa dibuka.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE_CHOOSER) {
            val cb = filePathCallback
            filePathCallback = null
            if (cb == null) return
            if (resultCode != RESULT_OK || data == null) {
                cb.onReceiveValue(null)
                return
            }
            val uris = ArrayList<Uri>()
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { uris.add(it) }
                }
            }
            if (uris.isEmpty()) {
                data.data?.let { uris.add(it) }
            }
            cb.onReceiveValue(uris.toTypedArray())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }
}
