package id.ringan.browser

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private class Tab(val web: WebView) {
        var title = "Tab baru"
        var url = ""
    }

    private val home = "https://duckduckgo.com"
    private val tabs = mutableListOf<Tab>()
    private var current: Tab? = null

    private lateinit var container: FrameLayout
    private lateinit var urlBar: EditText
    private lateinit var progress: ProgressBar
    private lateinit var btnBack: Button
    private lateinit var btnForward: Button
    private lateinit var btnTabs: Button

    private var pendingFile = ""
    private val saveTxt = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { writePending(it) }
    private val saveJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { writePending(it) }

    private fun writePending(uri: Uri?) {
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingFile.toByteArray()) }
                toast("File tersimpan")
            } catch (e: Exception) {
                toast("Gagal menyimpan: ${e.message}")
            }
        }
        pendingFile = ""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        container = findViewById(R.id.webContainer)
        urlBar = findViewById(R.id.urlBar)
        progress = findViewById(R.id.progress)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)
        btnTabs = findViewById(R.id.btnTabs)

        CookieManager.getInstance().setAcceptCookie(true)

        btnBack.setOnClickListener { current?.web?.goBack() }
        btnForward.setOnClickListener { current?.web?.goForward() }
        btnTabs.setOnClickListener { showTabs() }
        findViewById<Button>(R.id.btnMenu).setOnClickListener { showMenu(it) }
        urlBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                current?.web?.loadUrl(normalize(urlBar.text.toString()))
                current?.web?.requestFocus()
                true
            } else false
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val t = current
                when {
                    t != null && t.web.canGoBack() -> t.web.goBack()
                    tabs.size > 1 && t != null -> closeTab(t)
                    else -> finish()
                }
            }
        })

        newTab(intent?.data?.toString() ?: home)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.let { newTab(it.toString()) }
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        tabs.forEach { it.web.onPause() }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach { it.web.onResume() }
    }

    override fun onDestroy() {
        tabs.forEach { it.web.destroy() }
        super.onDestroy()
    }

    // ---------- Tab ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(uri: String): Tab {
        val web = WebView(this)
        web.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        val tab = Tab(web)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                val scheme = u.scheme ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") return false
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) { }
                return true
            }
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                tab.url = url ?: tab.url
                if (tab === current) showUrl()
                updateButtons()
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                tab.url = url ?: tab.url
                if (tab === current) showUrl()
                updateButtons()
            }
            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                tab.url = url ?: tab.url
                if (tab === current) showUrl()
                updateButtons()
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (tab !== current) return
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                tab.title = title?.takeIf { it.isNotBlank() } ?: tab.url
            }
        }
        web.setDownloadListener { url, _, _, _, _ ->
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { }
        }

        tabs.add(tab)
        web.loadUrl(normalize(uri))
        selectTab(tab)
        return tab
    }

    private fun selectTab(tab: Tab) {
        current = tab
        container.removeAllViews()
        container.addView(tab.web)
        progress.visibility = View.INVISIBLE
        showUrl()
        updateButtons()
    }

    private fun closeTab(tab: Tab) {
        val idx = tabs.indexOf(tab)
        if (idx < 0) return
        tabs.removeAt(idx)
        if (tab === current) container.removeAllViews()
        tab.web.destroy()
        if (tabs.isEmpty()) {
            newTab(home)
            return
        }
        if (tab === current) selectTab(tabs[minOf(idx, tabs.lastIndex)])
        updateButtons()
    }

    private fun showTabs() {
        val titles = tabs.map { it.title.ifBlank { "Tab baru" } }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("${tabs.size} tab")
            .setItems(titles) { _, i -> selectTab(tabs[i]) }
            .setNeutralButton("Tutup tab ini") { _, _ -> current?.let { closeTab(it) } }
            .setPositiveButton("Tab baru") { _, _ -> newTab(home) }
            .show()
    }

    private fun showUrl() {
        if (!urlBar.hasFocus()) urlBar.setText(current?.url?.takeUnless { it == "about:blank" } ?: "")
    }

    private fun updateButtons() {
        btnBack.isEnabled = current?.web?.canGoBack() == true
        btnForward.isEnabled = current?.web?.canGoForward() == true
        btnTabs.text = tabs.size.toString()
    }

    private fun normalize(text: String): String {
        val t = text.trim()
        return when {
            t.isEmpty() -> home
            Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(t) -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + Uri.encode(t)
        }
    }

    // ---------- Menu & cookie ----------

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "Tab baru")
            menu.add(0, 2, 1, "Muat ulang")
            menu.add(0, 3, 2, "Salin cookie (header)")
            menu.add(0, 4, 3, "Simpan cookies.txt (Netscape)")
            menu.add(0, 5, 4, "Simpan cookie JSON")
            menu.add(0, 6, 5, "Salin cookie JSON")
            menu.add(0, 7, 6, "Hapus semua cookie")
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> newTab(home)
                    2 -> current?.web?.reload()
                    3 -> copyText("cookie", cookiesForCurrent()?.header, "Cookie disalin")
                    4 -> saveNetscape()
                    5 -> saveAsJson()
                    6 -> copyText("cookie-json", buildJson(), "JSON cookie disalin")
                    7 -> clearCookies()
                }
                true
            }
            show()
        }
    }

    private class CookieSet(val url: String, val host: String, val header: String) {
        /** Pasangan nama -> nilai dari header Cookie. */
        val pairs: List<Pair<String, String>> = header.split(";").map { it.trim() }
            .filter { it.contains('=') }
            .map { it.substringBefore('=') to it.substringAfter('=') }
    }

    /** Cookie untuk URL tab aktif (termasuk HttpOnly). */
    private fun cookiesForCurrent(): CookieSet? {
        val url = current?.url.orEmpty()
        if (!url.startsWith("http")) { toast("Buka halaman http(s) dulu"); return null }
        val host = Uri.parse(url).host ?: return null
        val header = CookieManager.getInstance().getCookie(url)
        if (header.isNullOrBlank()) { toast("Tidak ada cookie untuk situs ini"); return null }
        return CookieSet(url, host, header)
    }

    private fun copyText(label: String, text: String?, okMsg: String) {
        if (text.isNullOrBlank()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast(okMsg)
    }

    private fun saveNetscape() {
        val c = cookiesForCurrent() ?: return
        val secure = if (c.url.startsWith("https")) "TRUE" else "FALSE"
        val sb = StringBuilder("# Netscape HTTP Cookie File\n")
        c.pairs.forEach { (name, value) ->
            sb.append(".${c.host}\tTRUE\t/\t$secure\t2147483647\t$name\t$value\n")
        }
        pendingFile = sb.toString()
        saveTxt.launch("cookies-${c.host}.txt")
    }

    /**
     * JSON array gaya Cookie-Editor / EditThisCookie: name, value, domain, path, secure, expirationDate, ...
     * Android hanya memberi nama=nilai, jadi atribut lain diisi nilai standar.
     */
    private fun buildJson(): String? {
        val c = cookiesForCurrent() ?: return null
        val secure = c.url.startsWith("https")
        val arr = JSONArray()
        c.pairs.forEach { (name, value) ->
            arr.put(JSONObject().apply {
                put("name", name)
                put("value", value)
                put("domain", ".${c.host}")
                put("hostOnly", false)
                put("path", "/")
                put("secure", secure)
                put("session", false)
                put("expirationDate", 2147483647)
            })
        }
        return arr.toString(2)
    }

    private fun saveAsJson() {
        val json = buildJson() ?: return
        pendingFile = json
        saveJson.launch("cookies-${Uri.parse(current?.url.orEmpty()).host ?: "situs"}.json")
    }

    private fun clearCookies() {
        AlertDialog.Builder(this)
            .setTitle("Hapus semua cookie?")
            .setMessage("Anda akan keluar dari semua situs yang sedang login.")
            .setPositiveButton("Hapus") { _, _ ->
                CookieManager.getInstance().removeAllCookies { toast("Cookie dihapus") }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toast(msg: String) = runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
}
