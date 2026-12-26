package de.nico.mail.email.infrastructure

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** Muss leben, bis der Druckauftrag angelegt ist. */
private var printing: WebView? = null

/** Öffnet den Android-Druckdialog; dort "Als PDF speichern". Ohne JavaScript und ohne Netz. */
fun printPdf(activity: Context, name: String, html: String) {
    val view = WebView(activity)
    view.settings.javaScriptEnabled = false
    view.settings.blockNetworkLoads = true
    view.settings.allowFileAccess = false
    view.settings.allowContentAccess = false
    view.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest) = true

        override fun onPageFinished(v: WebView, url: String) {
            val manager = activity.getSystemService(PrintManager::class.java)
            manager.print(name, v.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
            printing = null
        }
    }
    printing = view
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}
