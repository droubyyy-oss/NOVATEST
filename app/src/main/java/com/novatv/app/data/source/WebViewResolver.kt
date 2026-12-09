package com.novatv.app.data.source

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.novatv.app.NovaApp
import com.novatv.app.data.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

object WebViewResolver {

    private class MediaProbe(private val onFound: (String) -> Unit) {
        @JavascriptInterface
        fun post(url: String) {
            if (url.isNotBlank()) onFound(url)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolveMediaUrl(url: String, referer: String = "", timeoutMs: Long = 18000L): String {
        val result = withTimeoutOrNull(timeoutMs) {
            var wvRef: WebView? = null
            val found = suspendCancellableCoroutine<String?> { cont ->
                Handler(Looper.getMainLooper()).post {
                    runCatching {
                        val ctx = NovaApp.instance
                        val wv = WebView(ctx)
                        wvRef = wv
                        CookieManager.getInstance().setAcceptCookie(true)
                        wv.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            userAgentString = AppConfig.userAgent()
                        }

                        val probe = MediaProbe { mediaUrl ->
                            if (cont.isActive) cont.resume(mediaUrl)
                        }
                        wv.addJavascriptInterface(probe, "NovaProbe")

                        wv.webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, pageUrl, favicon)
                                view?.evaluateJavascript(HOOK_JS, null)
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                super.onPageFinished(view, pageUrl)
                                view?.evaluateJavascript(HOOK_JS, null)
                            }

                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)
                                val low = reqUrl.lowercase()
                                if ((low.contains(".m3u8") || low.contains(".mp4")) &&
                                    !low.contains(".gif") && !low.contains(".png") && !low.contains(".jpg")
                                ) {
                                    probe.post(reqUrl)
                                } else if (low.contains("mu=")) {
                                    val mu = request.url.getQueryParameter("mu")
                                    if (!mu.isNullOrBlank() && (mu.contains(".m3u8", true) || mu.contains(".mp4", true))) {
                                        probe.post(mu)
                                    }
                                }
                                if (low.contains("doubleclick.net") || low.contains("googlesyndication") || low.contains("google-analytics")) {
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }

                        val headers = if (referer.isNotBlank()) mapOf("Referer" to referer) else emptyMap()
                        wv.loadUrl(url, headers)
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            Handler(Looper.getMainLooper()).post {
                runCatching { wvRef?.stopLoading(); wvRef?.destroy() }
            }
            found
        }
        return result.orEmpty()
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetchHtmlWithWebView(url: String, referer: String = "", timeoutMs: Long = 15000L): String {
        val result = withTimeoutOrNull(timeoutMs) {
            var wvRef: WebView? = null
            val html = suspendCancellableCoroutine<String?> { cont ->
                Handler(Looper.getMainLooper()).post {
                    runCatching {
                        val wv = WebView(NovaApp.instance)
                        wvRef = wv
                        CookieManager.getInstance().setAcceptCookie(true)
                        wv.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            userAgentString = AppConfig.userAgent()
                        }
                        wv.webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                super.onPageFinished(view, pageUrl)
                                val title = view?.title?.lowercase().orEmpty()
                                if (!title.contains("just a moment")) {
                                    view?.evaluateJavascript("(function(){return document.documentElement.outerHTML;})();") { raw ->
                                        if (!raw.isNullOrBlank() && raw != "null" && cont.isActive) {
                                            val unescaped = raw.removeSurrounding("\"")
                                                .replace("\\u003C", "<")
                                                .replace("\\u003E", ">")
                                                .replace("\\\"", "\"")
                                                .replace("\\n", "\n")
                                                .replace("\\\\", "\\")
                                            if (!unescaped.lowercase().contains("just a moment")) {
                                                GlobalScope.launch(Dispatchers.IO) {
                                                    if (cont.isActive) cont.resume(unescaped)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val headers = if (referer.isNotBlank()) mapOf("Referer" to referer) else emptyMap()
                        wv.loadUrl(url, headers)
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            Handler(Looper.getMainLooper()).post {
                runCatching { wvRef?.stopLoading(); wvRef?.destroy() }
            }
            html
        }
        return result.orEmpty()
    }

    private const val HOOK_JS = """
        (function() {
            if (window.__novaHooked) return;
            window.__novaHooked = true;
            function check(u) {
                if (!u || typeof u !== 'string') return;
                if (u.indexOf('.m3u8') !== -1 || u.indexOf('.mp4') !== -1) {
                    if (u.indexOf('.gif') === -1 && u.indexOf('.png') === -1 && u.indexOf('.jpg') === -1) {
                        window.NovaProbe.post(u);
                    }
                }
            }
            var _jw = window.jwplayer;
            try {
                Object.defineProperty(window, 'jwplayer', {
                    configurable: true,
                    get: function() { return _jw; },
                    set: function(jw) {
                        if (typeof jw !== 'function') { _jw = jw; return; }
                        _jw = function() {
                            var inst = jw.apply(this, arguments);
                            if (inst && inst.setup) {
                                var orig = inst.setup.bind(inst);
                                inst.setup = function(cfg) {
                                    try {
                                        var s = (cfg && (cfg.file || (cfg.playlist && cfg.playlist[0] && cfg.playlist[0].file) || (cfg.sources && cfg.sources[0] && cfg.sources[0].file))) || '';
                                        check(s);
                                    } catch(e) {}
                                    return orig(cfg);
                                };
                            }
                            return inst;
                        };
                    }
                });
            } catch(e) {}
            var xo = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(m, u) { check(u); return xo.apply(this, arguments); };
            if (window.fetch) {
                var of = window.fetch;
                window.fetch = function(r) { check(typeof r === 'string' ? r : (r && r.url)); return of.apply(this, arguments); };
            }
        })();
    """
}
