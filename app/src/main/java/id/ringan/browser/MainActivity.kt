package id.ringan.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File

/** Satu GeckoRuntime untuk seluruh proses. */
object Engine {
    private var runtime: GeckoRuntime? = null
    fun get(ctx: Context): GeckoRuntime =
        runtime ?: GeckoRuntime.create(ctx.applicationContext).also { runtime = it }
}

class MainActivity : AppCompatActivity() {

    private class Tab(val session: GeckoSession) {
        var title = "Tab baru"
        var url = ""
        var canBack = false
        var canForward = false
    }

    private val home = "https://duckduckgo.com"
    private val tabs = mutableListOf<Tab>()
    private var current: Tab? = null

    private lateinit var geckoView: GeckoView
    private lateinit var urlBar: EditText
    private lateinit var progress: ProgressBar
    private lateinit var btnBack: Button
    private lateinit var btnForward: Button
    private lateinit var btnTabs: Button

    private val pickXpi = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) installFromPickedFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        geckoView = findViewById(R.id.geckoView)
        urlBar = findViewById(R.id.urlBar)
        progress = findViewById(R.id.progress)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)
        btnTabs = findViewById(R.id.btnTabs)

        setupExtensionPrompt()

        btnBack.setOnClickListener { current?.session?.goBack() }
        btnForward.setOnClickListener { current?.session?.goForward() }
        btnTabs.setOnClickListener { showTabs() }
        findViewById<Button>(R.id.btnMenu).setOnClickListener { showMenu(it) }
        urlBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                current?.session?.loadUri(normalize(urlBar.text.toString()))
                geckoView.requestFocus()
                true
            } else false
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val t = current
                when {
                    t != null && t.canBack -> t.session.goBack()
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

    override fun onDestroy() {
        tabs.forEach { it.session.close() }
        super.onDestroy()
    }

    // ---------- Tab ----------

    private fun newTab(uri: String): Tab {
        val session = GeckoSession(GeckoSessionSettings.Builder().build())
        val tab = Tab(session)

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(s: GeckoSession, title: String?) {
                tab.title = title?.takeIf { it.isNotBlank() } ?: tab.url
            }
            override fun onCloseRequest(s: GeckoSession) = closeTab(tab)
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(s: GeckoSession, p: Int) {
                if (tab !== current) return
                progress.progress = p
                progress.visibility = if (p in 1..99) View.VISIBLE else View.INVISIBLE
            }
        }
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                s: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                tab.url = url ?: ""
                if (tab === current) showUrl()
            }
            override fun onCanGoBack(s: GeckoSession, can: Boolean) { tab.canBack = can; updateButtons() }
            override fun onCanGoForward(s: GeckoSession, can: Boolean) { tab.canForward = can; updateButtons() }
            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // Link target=_blank / window.open dibuka sebagai tab baru.
                runOnUiThread { newTab(uri) }
                return null
            }
        }

        session.open(Engine.get(this))
        tabs.add(tab)
        session.loadUri(normalize(uri))
        selectTab(tab)
        return tab
    }

    private fun selectTab(tab: Tab) {
        current = tab
        geckoView.setSession(tab.session)
        progress.visibility = View.INVISIBLE
        showUrl()
        updateButtons()
    }

    private fun closeTab(tab: Tab) {
        val idx = tabs.indexOf(tab)
        if (idx < 0) return
        tabs.removeAt(idx)
        if (tabs.isEmpty()) {
            tab.session.close()
            newTab(home)
            return
        }
        if (tab === current) selectTab(tabs[minOf(idx, tabs.lastIndex)])
        tab.session.close()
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
        btnBack.isEnabled = current?.canBack == true
        btnForward.isEnabled = current?.canForward == true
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

    // ---------- Menu & ekstensi ----------

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "Tab baru")
            menu.add(0, 2, 1, "Muat ulang")
            menu.add(0, 3, 2, "Pasang ekstensi (alamat .xpi / halaman AMO)")
            menu.add(0, 4, 3, "Pasang ekstensi dari file .xpi")
            menu.add(0, 5, 4, "Ekstensi terpasang")
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> newTab(home)
                    2 -> current?.session?.reload()
                    3 -> askExtensionUrl()
                    4 -> pickXpi.launch("*/*")
                    5 -> showExtensions()
                }
                true
            }
            show()
        }
    }

    private fun setupExtensionPrompt() {
        Engine.get(this).webExtensionController.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                runOnUiThread {
                    val perms = (permissions.toList() + origins.toList()).ifEmpty { listOf("(tidak ada izin khusus)") }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Pasang \"${extension.metaData?.name ?: "ekstensi"}\"?")
                        .setMessage("Ekstensi ini meminta izin:\n\n" + perms.joinToString("\n") { "• $it" })
                        .setPositiveButton("Pasang") { _, _ ->
                            result.complete(WebExtension.PermissionPromptResponse(true, false))
                        }
                        .setNegativeButton("Batal") { _, _ ->
                            result.complete(WebExtension.PermissionPromptResponse(false, false))
                        }
                        .setOnCancelListener { result.complete(WebExtension.PermissionPromptResponse(false, false)) }
                        .show()
                }
                return result
            }
        })
    }

    private fun askExtensionUrl() {
        val input = EditText(this).apply {
            hint = "https://addons.mozilla.org/…/addon/ublock-origin/"
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle("Pasang ekstensi")
            .setMessage("Tempel alamat file .xpi atau halaman ekstensi di addons.mozilla.org.")
            .setView(input)
            .setPositiveButton("Pasang") { _, _ -> installExtension(resolveExtensionUri(input.text.toString())) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun resolveExtensionUri(input: String): String {
        val m = Regex("addons\\.mozilla\\.org/[^/]+/(?:firefox/|android/)?addon/([^/?#]+)").find(input)
        return if (m != null) "https://addons.mozilla.org/firefox/downloads/latest/${m.groupValues[1]}/latest.xpi"
        else input.trim()
    }

    private fun installFromPickedFile(uri: Uri) {
        try {
            val out = File(cacheDir, "pasang.xpi")
            contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            installExtension("file://" + out.absolutePath)
        } catch (e: Exception) {
            toast("Gagal membaca file: ${e.message}")
        }
    }

    private fun installExtension(uri: String) {
        if (uri.isBlank()) return
        Engine.get(this).webExtensionController.install(uri).accept(
            { ext -> toast("Terpasang: ${ext?.metaData?.name ?: "ekstensi"}") },
            { err -> toast("Gagal memasang: ${err?.message}") }
        )
    }

    private fun showExtensions() {
        val controller = Engine.get(this).webExtensionController
        controller.list().accept({ list ->
            val exts = list ?: emptyList()
            if (exts.isEmpty()) { toast("Belum ada ekstensi terpasang"); return@accept }
            val names = exts.map { "${it.metaData?.name ?: it.id}${if (it.metaData?.enabled == false) " (nonaktif)" else ""}" }
            AlertDialog.Builder(this)
                .setTitle("Ekstensi terpasang")
                .setItems(names.toTypedArray()) { _, i ->
                    AlertDialog.Builder(this)
                        .setTitle(names[i])
                        .setPositiveButton("Hapus") { _, _ ->
                            controller.uninstall(exts[i]).accept({ toast("Dihapus") }, { toast("Gagal menghapus") })
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
                .show()
        }, { toast("Gagal memuat daftar ekstensi") })
    }

    private fun toast(msg: String) = runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
}
