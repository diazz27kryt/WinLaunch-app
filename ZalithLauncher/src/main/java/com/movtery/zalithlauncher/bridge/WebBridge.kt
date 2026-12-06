package com.movtery.zalithlauncher.bridge

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.movtery.zalithlauncher.context.GlobalContext
import java.lang.ref.WeakReference
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Win Visuals in-game browser backend. The Minecraft JVM runs inside this app's process, so the game side
 * (native lib libwvbrowser.so) calls these static methods through DALVIK_JAVAVM, the same way FliteTts is reached.
 * Every page is an Android WebView that is drawn into a Bitmap about 25 times a second; the pixels are copied
 * (RGBA) into native memory that the game maps as a direct ByteBuffer and uploads to a texture.
 * The web page is shown only to the player on this phone, it uses the phone's own internet connection.
 */
object WebBridge {
    private const val TAG = "WinBrowser"
    private const val FRAME_MS = 40L

    private class Page(val id: Int) {
        var web: WebView? = null
        var bitmap: Bitmap? = null
        var canvas: Canvas? = null
        var buffer: ByteBuffer? = null
        var width = 0
        var height = 0
        @Volatile var frame = 0
        @Volatile var title = ""
        @Volatile var url = ""
        @Volatile var progress = 0
        @Volatile var note = ""
        @Volatile var nonBlank = 0
        @Volatile var attached = false
        @Volatile var alive = true
        var started = 0L
        val tick = object : Runnable {
            override fun run() {
                if (!alive) return
                renderOnce(this@Page)
                ui.postDelayed(this, FRAME_MS)
            }
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private val pages = ConcurrentHashMap<Int, Page>()
    @Volatile private var host: WeakReference<Activity>? = null

    /** The game activity: WebViews are attached to it (off screen) because a detached WebView often draws nothing. */
    @JvmStatic
    fun setHost(activity: Activity?) {
        host = activity?.let { WeakReference(it) }
    }

    @JvmStatic
    fun shutdown() {
        pages.keys.toList().forEach { destroy(it) }
        host = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    @JvmStatic
    fun create(id: Int, w: Int, h: Int, buffer: ByteBuffer, url: ByteArray): Boolean {
        val page = Page(id)
        page.width = w
        page.height = h
        page.buffer = buffer
        page.started = SystemClock.uptimeMillis()
        pages[id] = page
        val target = String(url, Charsets.UTF_8)
        ui.post {
            try {
                val ctx = host?.get() ?: GlobalContext.applicationContext
                val web = WebView(ctx)
                page.web = web
                web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                web.setBackgroundColor(0xFFFFFFFF.toInt())
                web.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                        "Chrome/124.0.0.0 Safari/537.36"
                }
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, u: String) {
                        page.url = u
                    }

                    override fun onReceivedError(
                        view: WebView, request: android.webkit.WebResourceRequest,
                        error: android.webkit.WebResourceError
                    ) {
                        if (request.isForMainFrame) page.note = "error ${error.errorCode} ${error.description}"
                    }
                }
                web.webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, p: Int) {
                        page.progress = p
                    }

                    override fun onReceivedTitle(view: WebView, t: String) {
                        page.title = t
                    }
                }
                val activity = host?.get()
                val root = activity?.window?.decorView as? ViewGroup
                if (root != null) {
                    web.isFocusable = false
                    root.addView(web, FrameLayout.LayoutParams(w, h))
                    web.translationX = -(w + 16).toFloat()
                    page.attached = true
                }
                layoutPage(page)
                web.loadUrl(target)
                ui.post(page.tick)
            } catch (t: Throwable) {
                page.note = "create failed: $t"
                Log.e(TAG, "create failed", t)
            }
        }
        return true
    }

    private fun layoutPage(page: Page) {
        val web = page.web ?: return
        val w = page.width
        val h = page.height
        page.bitmap?.recycle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        page.bitmap = bmp
        page.canvas = Canvas(bmp)
        val lp = web.layoutParams
        if (lp != null) {
            lp.width = w
            lp.height = h
            web.layoutParams = lp
        }
        web.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        web.layout(0, 0, w, h)
    }

    private fun renderOnce(page: Page) {
        val web = page.web ?: return
        val bmp = page.bitmap ?: return
        val canvas = page.canvas ?: return
        val buf = page.buffer ?: return
        try {
            if (web.width != page.width || web.height != page.height) {
                web.measure(
                    View.MeasureSpec.makeMeasureSpec(page.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(page.height, View.MeasureSpec.EXACTLY)
                )
                web.layout(0, 0, page.width, page.height)
            }
            canvas.drawColor(0xFFFFFFFF.toInt())
            web.draw(canvas)
            if (buf.capacity() >= page.width * page.height * 4) {
                buf.rewind()
                bmp.copyPixelsToBuffer(buf)
            }
            // A few sample pixels tell the log whether the page really drew something besides white.
            var nb = 0
            for (i in 0 until 64) {
                val px = bmp.getPixel((i * 37) % page.width, (i * 53) % page.height)
                if (px != 0xFFFFFFFF.toInt()) nb++
            }
            page.nonBlank = nb
            page.frame++
        } catch (t: Throwable) {
            page.note = "render failed: $t"
        }
    }

    @JvmStatic
    fun load(id: Int, url: ByteArray) {
        val page = pages[id] ?: return
        val target = String(url, Charsets.UTF_8)
        ui.post { page.web?.loadUrl(target) }
    }

    @JvmStatic
    fun resize(id: Int, w: Int, h: Int, buffer: ByteBuffer) {
        val page = pages[id] ?: return
        ui.post {
            page.width = w
            page.height = h
            page.buffer = buffer
            layoutPage(page)
        }
    }

    @JvmStatic
    fun frame(id: Int): Int = pages[id]?.frame ?: -1

    /** action: 0 down, 1 up, 2 move. Coordinates are in page pixels. */
    @JvmStatic
    fun touch(id: Int, action: Int, x: Float, y: Float) {
        val page = pages[id] ?: return
        ui.post {
            val web = page.web ?: return@post
            val now = SystemClock.uptimeMillis()
            val a = when (action) {
                0 -> MotionEvent.ACTION_DOWN
                1 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val ev = MotionEvent.obtain(now, now, a, x, y, 0)
            web.dispatchTouchEvent(ev)
            ev.recycle()
        }
    }

    @JvmStatic
    fun scroll(id: Int, dy: Int) {
        val page = pages[id] ?: return
        ui.post { page.web?.scrollBy(0, dy) }
    }

    /** Printable characters are typed into the focused page element; other keys are sent as Android key events. */
    @JvmStatic
    fun key(id: Int, androidKey: Int, unicode: Int, down: Boolean) {
        val page = pages[id] ?: return
        ui.post {
            val web = page.web ?: return@post
            if (unicode > 0 && down) {
                val s = String(Character.toChars(unicode)).replace("\\", "\\\\").replace("'", "\\'")
                web.evaluateJavascript("document.execCommand('insertText', false, '$s')", null)
            } else if (androidKey != 0) {
                val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
                web.dispatchKeyEvent(KeyEvent(action, androidKey))
            }
        }
    }

    @JvmStatic
    fun goBack(id: Int) {
        val page = pages[id] ?: return
        ui.post { if (page.web?.canGoBack() == true) page.web?.goBack() }
    }

    @JvmStatic
    fun goForward(id: Int) {
        val page = pages[id] ?: return
        ui.post { if (page.web?.canGoForward() == true) page.web?.goForward() }
    }

    @JvmStatic
    fun reload(id: Int) {
        val page = pages[id] ?: return
        ui.post { page.web?.reload() }
    }

    /** One line for the game log: what the page is doing and whether it really draws. */
    @JvmStatic
    fun status(id: Int): ByteArray {
        val p = pages[id] ?: return "no page".toByteArray()
        val line = "frames=${p.frame} progress=${p.progress} nonBlank=${p.nonBlank}/64 attached=${p.attached} " +
            "size=${p.width}x${p.height} title='${p.title}' url=${p.url} note=${p.note}"
        return line.toByteArray(Charsets.UTF_8)
    }

    @JvmStatic
    fun destroy(id: Int) {
        val page = pages.remove(id) ?: return
        page.alive = false
        ui.post {
            ui.removeCallbacks(page.tick)
            val web = page.web
            if (web != null) {
                (web.parent as? ViewGroup)?.removeView(web)
                web.destroy()
            }
            page.bitmap?.recycle()
            page.web = null
        }
    }
}
