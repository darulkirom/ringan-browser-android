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

    private var pendingCookieFile = ""
    private val saveCookieFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingCookieFile.toByteArray()) }
                toast("cookies.txt tersimpan")
            } catch (e: Exception) {
                toast("Gagal menyimpan: ${e.message}")
            }
        }
        pendingCookieFile = ""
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
            menu.add(0, 3, 2, "Salin cookie situs ini")
            menu.add(0, 4, 3, "Simpan cookies.txt (Netscape)")
            menu.add(0, 5, 4, "Hapus semua cookie")
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> newTab(home)
                    2 -> current?.web?.reload()
                    3 -> copyCookies()
                    4 -> saveCookies()
                    5 -> clearCookies()
                }
                true
            }
            show()
        }
    }

    /** Cookie untuk URL tab aktif (termasuk HttpOnly), format header: "a=1; b=2". */
    private fun cookiesForCurrent(): Pair<String, String>? {
        val url = current?.url.orEmpty()
        if (!url.startsWith("http")) { toast("Buka halaman http(s) dulu"); return null }
        val header = CookieManager.getInstance().getCookie(url)
        if (header.isNullOrBlank()) { toast("Tidak ada cookie untuk situs ini"); return null }
        return url to header
    }

    private fun copyCookies() {
        val (_, header) = cookiesForCurrent() ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("cookie", header))
        toast("Cookie disalin (${header.split(";").size} item)")
    }

    private fun saveCookies() {
        val (url, header) = cookiesForCurrent() ?: return
        val host = Uri.parse(url).host ?: return
        val secure = if (url.startsWith("https")) "TRUE" else "FALSE"
        val sb = StringBuilder("# Netscape HTTP Cookie File\n")
        header.split(";").map { it.trim() }.filter { it.contains('=') }.forEach { p ->
            val name = p.substringBefore('=')
            val value = p.substringAfter('=')
            sb.append(".$host\tTRUE\t/\t$secure\t2147483647\t$name\t$value\n")
        }
        pendingCookieFile = sb.toString()
        saveCookieFile.launch("cookies-$host.txt")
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
