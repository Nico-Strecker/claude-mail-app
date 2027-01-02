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
    private val config = android.view.ViewConfiguration.get(context)
    private val fling = android.widget.OverScroller(context)
    private var velocity: android.view.VelocityTracker? = null
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAt = 0L
    private var direction = 0f
    private var dragged = false
    /** Wir bewegen Kopf und Mail selbst; die Ansicht hat davon nichts mehr. */
    private var ours = false
    /** Nur eine Geste, die als Wischen begann, darf übernommen werden, nicht das Ziehen einer Textauswahl. */
    private var swiping = false
    private var flung = 0
    private var restX = 0f
    private var restY = 0f

    private val step = object : Runnable {
        override fun run() {
            if (!fling.computeScrollOffset()) return settle()
            val moved = move((fling.currY - flung).toFloat())
            flung = fling.currY
            if (moved) postOnAnimation(this) else {
                fling.abortAnimation()
                settle()
            }
        }
    }

    init {
        // Während der Kopf wandert, sieht die Seite keine Bewegung und hielte das Wischen für
        // langes Drücken (Textauswahl). Wer gezogen hat, meint kein langes Drücken.
        setOnLongClickListener { dragged }
    }

    private fun maxY() = (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)

    /**
     * Ein Stück weiter (positiv = nach unten lesen): erst verschwindet der Kopf, dann rollt die
     * Mail; zurück erst die Mail, dann kommt der Kopf. Sagt, ob sich noch etwas bewegt hat.
     */
    private fun move(dy: Float): Boolean {
        val header = scroller ?: return false
        if (dy == 0f) return true
        return if (dy > 0) {
            val used = header.consume(dy)
            val content = roll(dy - used)
            used != 0f || content
        } else {
            val back = maxOf(dy, -scrollY.toFloat())
            val content = roll(back)
            val used = header.consume(dy - back)
            used != 0f || content
        }
    }

    private fun roll(dy: Float): Boolean {
        restY += dy
        val whole = restY.toInt()
        restY -= whole
        val to = (scrollY + whole).coerceIn(0, maxOf(maxY(), scrollY))
        val moved = to != scrollY || (whole == 0 && dy != 0f && (dy < 0 || scrollY < maxY()))
        scrollTo(scrollX, to)
        return moved
    }

    /** Halb offen bleibt der Kopf nicht stehen. */
    private fun settle() {
        scroller?.let { if (it.offset() == -1) it.settle(direction < 0) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val header = scroller ?: return super.onTouchEvent(event)
        // Bildschirmkoordinaten, weil die Ansicht selbst mit dem Kopf wandert
        val x = event.rawX
        val y = event.rawY
        val raw = MotionEvent.obtain(event).apply { setLocation(x, y) }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fling.abortAnimation()
                removeCallbacks(step)
                velocity?.recycle()
                velocity = android.view.VelocityTracker.obtain()
                startX = x
                startY = y
                lastX = x
                lastY = y
                downAt = event.eventTime
                direction = 0f
                dragged = false
                ours = false
                swiping = false
                restX = 0f
                restY = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = config.scaledTouchSlop
                if (!dragged && (kotlin.math.abs(x - startX) > slop || kotlin.math.abs(y - startY) > slop)) {
                    dragged = true
                    swiping = event.eventTime - downAt < android.view.ViewConfiguration.getLongPressTimeout() &&
                        kotlin.math.abs(y - startY) > kotlin.math.abs(x - startX)
                }
                // Der Kopf ist beteiligt, solange er noch zu sehen ist oder gleich wieder erscheint
                if (!ours && swiping && event.pointerCount == 1 && (header.offset() != 1 || (scrollY <= 0 && y > lastY))) {
                    ours = true
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                }
                if (ours && event.pointerCount == 1) {
                    val dy = lastY - y
                    if (dy != 0f) direction = dy
                    move(dy)
                    // Vergrößert lässt sich die Mail auch zur Seite schieben
                    restX += lastX - x
                    val whole = restX.toInt()
                    restX -= whole
                    val wide = (computeHorizontalScrollRange() - computeHorizontalScrollExtent()).coerceAtLeast(0)
                    scrollTo((scrollX + whole).coerceIn(0, maxOf(wide, scrollX)), scrollY)
                }
                lastX = x
                lastY = y
            }
        }
        velocity?.addMovement(raw)
        raw.recycle()
        if (!ours) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val tracker = velocity
            tracker?.computeCurrentVelocity(1000, config.scaledMaximumFlingVelocity.toFloat())
            val speed = tracker?.yVelocity ?: 0f
            if (kotlin.math.abs(speed) > config.scaledMinimumFlingVelocity) {
                direction = -speed
                flung = 0
                fling.fling(0, 0, 0, -speed.toInt(), 0, 0, Int.MIN_VALUE, Int.MAX_VALUE)
                postOnAnimation(step)
            } else settle()
        } else if (event.actionMasked == MotionEvent.ACTION_CANCEL) settle()
        return true
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        // Mit Schwung ganz oben angekommen: Kopf wieder zeigen
        if (!ours && t <= 0 && oldt > 0) scroller?.let { if (it.offset() == 1) it.settle(true) }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(step)
        velocity?.recycle()
        velocity = null
        super.onDetachedFromWindow()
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
