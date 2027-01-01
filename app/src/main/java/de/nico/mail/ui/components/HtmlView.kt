package de.nico.mail.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import de.nico.mail.email.domain.Mail
import de.nico.mail.shared.Layout

/**
 * Verbindet das Scrollen der Mail mit dem Kopf darüber. [consume] nimmt Fingerbewegung für den Kopf
 * (positiv = nach oben) und meldet, wie viel er davon gebraucht hat. [offset]: 0 offen, 1 zu, -1 dazwischen.
 */
class HeaderScroller(val consume: (Float) -> Float, val settle: (open: Boolean) -> Unit, val offset: () -> Int)

/** HTML ohne JavaScript; Netzwerkzugriff (Bilder, Zählpixel) erst auf Wunsch. */
@Composable
internal fun HtmlView(
    html: String, images: Boolean, dark: Boolean, onLink: (Uri) -> Unit, modifier: Modifier,
    scroller: HeaderScroller? = null,
) {
    // Stirbt der Anzeige-Prozess (z. B. an einer riesigen Seite), entsteht eine neue Ansicht statt eines Absturzes
    var generation by remember { mutableStateOf(0) }
    key(generation) {
    AndroidView(
        factory = { context ->
            MailWebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                showScrollbar()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.hasGesture()) onLink(request.url)
                        return true
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        generation++
                        return true
                    }

                    // Bilder treffen nach und nach ein, deshalb zweimal nachmessen
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.postDelayed({ fit() }, 250)
                        view.postDelayed({ fit() }, 1500)
                    }
                }
            }
        },
        update = { view ->
            view.scroller = scroller
            // Wie in Outlook: helle Mails werden farblich umgerechnet, Bilder bleiben erhalten
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, dark)
            }
            view.setBackgroundColor(if (dark) android.graphics.Color.TRANSPARENT else android.graphics.Color.WHITE)
            val img = if (images) "data: https:" else "data:"
            val layout = Layout.prepare(if (dark) Layout.darkable(html) else html, view.resources.configuration.screenWidthDp - 24)
            val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src $img; style-src 'unsafe-inline'\">" +
                "<meta name=\"viewport\" content=\"width=${layout.viewport}, minimum-scale=0.1\"><style>body{margin:12px;overflow-wrap:break-word}pre{white-space:pre-wrap}img{max-width:100%;height:auto}</style>"
            // Weiterleitungen per meta refresh entfernen
            val page = (if (dark) "<!--dunkel-->" else "") + head + layout.html.replace(Regex("(?i)<meta[^>]+http-equiv[^>]*>"), "")
            if (view.tag != page) {
                view.tag = page
                view.settings.blockNetworkLoads = !images
                view.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null)
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier,
    )
    }
}

/** Rollbalken am rechten Rand: erscheint beim Scrollen und verblasst danach. */
internal fun WebView.showScrollbar() {
    isVerticalScrollBarEnabled = true
    isScrollbarFadingEnabled = true
    scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
    scrollBarDefaultDelayBeforeFade = 600
    scrollBarSize = (4 * resources.displayMetrics.density).toInt()
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        verticalScrollbarThumbDrawable = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xCC94B872.toInt())
            cornerRadius = 2 * resources.displayMetrics.density
            setSize(scrollBarSize, scrollBarSize)
        }
    }
}

private class MailWebView(context: android.content.Context) : WebView(context) {
    var scroller: HeaderScroller? = null
    private var lastRaw = 0f
    private var fed = 0f
    private var direction = 0f
    private var touching = false
    private var startRaw = 0f
    private var dragged = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop

    init {
        // Während der Kopf wandert, sieht die Seite keine Bewegung und hielte das Wischen für
        // langes Drücken (Textauswahl). Wer gezogen hat, meint kein langes Drücken.
        setOnLongClickListener { dragged }
    }

    /**
     * Die Ansicht sieht nur die Bewegung, die der Kopf nicht braucht. Gerechnet wird mit
     * Bildschirmkoordinaten, weil sie selbst mit dem Kopf wandert.
     */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val header = scroller ?: return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                lastRaw = event.rawY
                startRaw = event.rawY
                dragged = false
                fed = event.y
                direction = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = lastRaw - event.rawY
                lastRaw = event.rawY
                if (kotlin.math.abs(event.rawY - startRaw) > slop) dragged = true
                if (event.pointerCount == 1) {
                    var rest = dy
                    if (dy > 0 || scrollY <= 0) rest -= header.consume(dy)
                    if (dy != 0f) direction = dy
                    fed -= rest
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                // Halb offen bleibt nichts stehen
                if (header.offset() == -1) header.settle(direction < 0)
            }
        }
        if (event.pointerCount > 1) return super.onTouchEvent(event)
        val copy = MotionEvent.obtain(event)
        copy.setLocation(event.x, fed)
        return super.onTouchEvent(copy).also { copy.recycle() }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        // Mit Schwung ganz oben angekommen: Kopf wieder zeigen
        if (!touching && t <= 0 && oldt > 0) scroller?.let { if (it.offset() == 1) it.settle(true) }
    }

    /** Was trotzdem noch übersteht, herauszoomen. */
    fun fit() {
        val range = computeHorizontalScrollRange()
        if (width > 0 && range > width * 1.02f) {
            zoomBy((width.toFloat() / range).coerceAtLeast(0.2f))
            // zoomBy hält die Mitte fest, die Mail soll aber links anfangen
            post { scrollTo(0, scrollY) }
        }
    }
}
