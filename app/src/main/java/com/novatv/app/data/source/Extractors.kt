package com.novatv.app.data.source

import com.novatv.app.data.StreamSource
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI

/**
 * Ported from ramailo1/arprov/Extractors:
 * StreamWish (+ HgCloud/WishFast/Hanerix/Vibuxer/HgPlayCdn/HgLink/StrWish/Awish/Dwish/Mwish/SwishSrv),
 * StreamRuby (+ StmRuby/RubyStream),
 * MegaMax (+ MegaMaxTo/Cc/Me/MegaTukTuk),
 * VoeSx, VidHD, JWPlayer (Vidbom/Vadbam/Vidshar), Govad, Moshahda, Aflamy, GoStream, and generic iframe/unpacker.
 */
object Extractors {

    private val streamWishHosts = listOf(
        "streamwish", "streamhg", "wishfast", "hanerix", "vibuxer",
        "hgplaycdn", "hgcloud", "hglink", "strwish", "awish", "dwish", "mwish", "swishsrv"
    )
    private val streamRubyHosts = listOf("streamruby", "stmruby", "rubystream")
    private val megaMaxHosts = listOf("megamax", "megatuktuk")
    private val jwHosts = listOf("vidbom", "vadbam", "vidshar", "jwplayer")

    fun extract(url: String, referer: String? = null, depth: Int = 0): List<StreamSource> {
        if (depth > 3 || url.isBlank()) return emptyList()
        val fixed = if (url.startsWith("//")) "https:$url" else url.trim()
        if (!fixed.startsWith("http")) return emptyList()

        val direct = Http.extractDirectMedia(fixed)
        if (direct.isNotBlank()) {
            return listOf(StreamSource(direct, labelFromUrl(direct, "Direct"), referer ?: fixed))
        }

        val low = fixed.lowercase()
        val ref = referer ?: Http.baseOf(fixed) + "/"

        val specific: List<StreamSource> = when {
            megaMaxHosts.any { low.contains(it) } -> extractMegaMax(fixed, ref, depth)
            streamWishHosts.any { low.contains(it) } -> extractStreamWish(fixed, ref)
            streamRubyHosts.any { low.contains(it) } -> extractStreamRuby(fixed, ref)
            low.contains("voe.sx") -> extractVoeSx(fixed, ref)
            low.contains("vidhd") -> extractVidHd(fixed, ref)
            jwHosts.any { low.contains(it) } -> extractJwPlayer(fixed, ref)
            low.contains("govad") -> extractGovad(fixed, ref)
            low.contains("moshahda") -> extractMoshahda(fixed)
            low.contains("aflamy.pro") -> extractAflamy(fixed, ref)
            else -> emptyList()
        }
        if (specific.isNotEmpty()) return specific.distinctBy { it.url }

        return extractGeneric(fixed, ref, depth).distinctBy { it.url }
    }

    fun unpackPacker(html: String): String? {
        val header = "eval(function(p,a,c,k,e,d){"
        val start = html.indexOf(header)
        if (start < 0) return null
        val end = html.indexOf("'.split('|'))", start)
        if (end < 0) return null
        val sepStart = html.lastIndexOf("',", end)
        if (sepStart < start) return null
        val sep = html.substring(sepStart + 2, end)
        val sepMatch = Regex("""^(\d+),(\d+),'([\s\S]*)$""").find(sep) ?: return null
        val a = sepMatch.groupValues[1].toIntOrNull() ?: return null
        val c = sepMatch.groupValues[2].toIntOrNull() ?: return null
        val k = sepMatch.groupValues[3].split("|")
        if (c > k.size) return null
        var p = html.substring(start + header.length, sepStart)
        for (i in c - 1 downTo 0) {
            val ki = k.getOrNull(i) ?: continue
            if (ki.isEmpty()) continue
            p = p.replace(Regex("\\b" + i.toString(a) + "\\b"), ki)
        }
        return p
    }

    private fun extractStreamWish(url: String, referer: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val candidates = mutableListOf(url)
        val fileId = url.substringAfterLast("/").substringBefore("?")
        if (fileId.isNotBlank()) {
            listOf("hanerix.com", "vibuxer.com", "hgplaycdn.com").forEach { d ->
                candidates.add("https://$d/e/$fileId")
            }
        }
        for (c in candidates.distinct()) {
            val html = runCatching { Http.get(c, referer = referer) }.getOrNull().orEmpty()
            if (html.isBlank()) continue
            val unpacked = unpackPacker(html) ?: html

            val linksMatch = Regex("""var\s+links\s*=\s*\{([\s\S]*?)\};""").find(unpacked)
            if (linksMatch != null) {
                val block = linksMatch.groupValues[1]
                fun linkVal(key: String): String? = Regex(""""$key"\s*:\s*"([^"]*)"""").find(block)?.groupValues?.get(1)
                val raw = linkVal("hls4") ?: linkVal("hls2") ?: linkVal("hls3")
                if (!raw.isNullOrBlank()) {
                    val stream = if (raw.startsWith("http")) raw else Http.baseOf(c) + raw
                    out.add(StreamSource(stream, "StreamWish HLS", c))
                    return out
                }
            }

            val m3u8 = Regex("""file\s*:\s*["']([^"']+\.m3u8[^"']*)["']""").find(unpacked)?.groupValues?.get(1)
                ?: Regex("""["'](https?://[^"'\s]+\.m3u8[^"'\s]*)["']""").find(unpacked)?.groupValues?.get(1)
            if (!m3u8.isNullOrBlank()) {
                out.add(StreamSource(m3u8, "StreamWish", c))
                return out
            }

            val mp4 = Regex("""file\s*:\s*["']([^"']+\.mp4[^"']*)["']""").find(unpacked)?.groupValues?.get(1)
            if (!mp4.isNullOrBlank()) {
                out.add(StreamSource(mp4, "StreamWish MP4", c, isHls = false))
                return out
            }
        }
        return out
    }

    private fun extractStreamRuby(url: String, referer: String): List<StreamSource> {
        val html = runCatching { Http.get(url, referer = referer) }.getOrNull().orEmpty()
        if (html.isBlank()) return emptyList()
        val unpacked = unpackPacker(html) ?: html
        val m3u8 = Regex("""file\s*:\s*["']([^"']+\.m3u8[^"']*)["']""").find(unpacked)?.groupValues?.get(1)
            ?: Regex("""https?://[^\s"'<>]+\.m3u8[^\s"'<>]*""").find(unpacked)?.value
        return if (!m3u8.isNullOrBlank()) listOf(StreamSource(m3u8, "StreamRuby", url)) else emptyList()
    }

    private fun extractMegaMax(url: String, referer: String, depth: Int): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val pageUrl = url.replace("/download/", "/iframe/")
        val html = runCatching { Http.get(pageUrl, referer = referer) }.getOrNull().orEmpty()
        if (html.isBlank()) return emptyList()

        val version = Regex(""""version"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
        val component = (Regex(""""component"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1) ?: "files/mirror/video")
            .replace("\\/", "/")

        val jsonText = if (!version.isNullOrBlank()) {
            runCatching {
                Http.get(
                    pageUrl,
                    referer = pageUrl,
                    headers = mapOf(
                        "X-Requested-With" to "XMLHttpRequest",
                        "X-Inertia" to "true",
                        "X-Inertia-Version" to version,
                        "X-Inertia-Partial-Component" to component,
                        "X-Inertia-Partial-Data" to "streams"
                    )
                )
            }.getOrDefault(html)
        } else html

        runCatching {
            val root = JSONObject(jsonText)
            val dataArr = root.optJSONObject("props")?.optJSONObject("streams")?.optJSONArray("data")
            if (dataArr != null) {
                for (i in 0 until dataArr.length()) {
                    val qObj = dataArr.getJSONObject(i)
                    val label = qObj.optString("label", qObj.optString("resolution", "MegaMax"))
                    val mirrors = qObj.optJSONArray("mirrors") ?: continue
                    for (j in 0 until mirrors.length()) {
                        val m = mirrors.getJSONObject(j)
                        var link = m.optString("link").trim()
                        if (link.isBlank()) continue
                        if (link.startsWith("//")) link = "https:$link"
                        if (link.contains(".m3u8") || link.contains(".mp4")) {
                            out.add(StreamSource(link, "MegaMax $label".trim(), pageUrl))
                        } else if (depth < 2) {
                            out.addAll(extract(link, pageUrl, depth + 1))
                        }
                    }
                }
            }
        }

        if (out.isEmpty()) {
            Regex(""""link"\s*:\s*"([^"]+)"""").findAll(jsonText).forEach { m ->
                var link = m.groupValues[1].replace("\\/", "/")
                if (link.startsWith("//")) link = "https:$link"
                if (depth < 2) out.addAll(extract(link, pageUrl, depth + 1))
            }
        }
        return out
    }

    private fun extractVoeSx(url: String, referer: String): List<StreamSource> {
        val html = runCatching { Http.get(url, referer = referer) }.getOrNull().orEmpty()
        val out = mutableListOf<StreamSource>()
        val hls = Regex("""'hls'\s*:\s*'([^']+)'""").find(html)?.groupValues?.get(1)
        if (!hls.isNullOrBlank()) out.add(StreamSource(hls, "Voe.sx HLS", url))
        val mp4 = Regex("""'mp4'\s*:\s*'([^']+)'""").find(html)?.groupValues?.get(1)
        if (!mp4.isNullOrBlank()) out.add(StreamSource(mp4, "Voe.sx MP4", url, isHls = false))
        return out
    }

    private fun extractVidHd(url: String, referer: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        runCatching {
            val doc = Http.getDoc(url, referer = referer)
            val scriptHtml = doc.select("body > script:nth-child(2)").html()
            if (scriptHtml.contains("||||")) {
                val c = scriptHtml.substringAfter("||||")
                val a = c.split("|")
                val b = c.substringAfter("|image|").split("|")
                val f = c.substringAfter("|label|").substringBefore("|file|")
                val e = "${a[6]}://${a[21]}.e-${a[20]}-${a[19]}.${a[18]}/${b[1]}/v.$f"
                val d = e.replace(b[1], b[3])
                out.add(StreamSource(e, "VidHD ${b[0]}", url, isHls = false))
                out.add(StreamSource(d, "VidHD ${b[2]}", url, isHls = false))
            }
        }
        return out
    }

    private fun extractJwPlayer(url: String, referer: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val html = runCatching { Http.get(url, referer = referer) }.getOrNull().orEmpty()
        val unpacked = unpackPacker(html) ?: html
        Regex("""file\s*:\s*["']([^"']+)["']""").findAll(unpacked).forEach { m ->
            val u = m.groupValues[1].trim()
            if (u.startsWith("http") && (u.contains(".m3u8") || u.contains(".mp4"))) {
                out.add(StreamSource(u, labelFromUrl(u, "JWPlayer"), url))
            }
        }
        return out
    }

    private fun extractGovad(url: String, referer: String): List<StreamSource> {
        val code = Regex("""embed-(\w+)""").find(url)?.groupValues?.get(1) ?: return emptyList()
        val base = Http.baseOf(url)
        val html = runCatching { Http.get("$base/$code", referer = referer) }.getOrNull().orEmpty()
        val out = mutableListOf<StreamSource>()
        Regex("""file\s*:?\s*["']([^"']+\.(?:m3u8|mp4)[^"']*)["']""").findAll(html).forEach { m ->
            val u = m.groupValues[1]
            out.add(StreamSource(u, "Govad", base))
        }
        return out
    }

    private fun extractMoshahda(url: String): List<StreamSource> {
        val code = Regex("""embed-(\w+)""").find(url)?.groupValues?.get(1) ?: return emptyList()
        val base = Http.baseOf(url)
        return listOf("download_o" to "1080p", "download_x" to "720p", "download_h" to "480p", "download_n" to "360p")
            .map { (k, q) -> StreamSource("$base/$code.html?$k", "Moshahda $q", url, isHls = false) }
    }

    private fun extractAflamy(url: String, referer: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val doc = runCatching { Http.getDoc(url, referer = referer) }.getOrNull() ?: return emptyList()
        val serverLinks = doc.select("a.aplr-link").mapNotNull { it.attr("abs:href").takeIf { h -> h.isNotBlank() } }
            .ifEmpty { listOf(url) }
        val pat = Regex("""(?:hls|playlist|file|src)\s*[:=]\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
        for (sUrl in serverLinks.distinct()) {
            val html = runCatching { Http.get(sUrl, referer = url) }.getOrNull().orEmpty()
            pat.findAll(html).forEach { m ->
                val v = m.groupValues[1]
                if (!v.contains(".vtt") && !v.contains(".js")) {
                    out.add(StreamSource(v, "Aflamy", sUrl))
                }
            }
            Regex("""<iframe[^>]*src=["']([^"']+)["']""", RegexOption.IGNORE_CASE).findAll(html).forEach { m ->
                val ifr = Http.fixUrl(m.groupValues[1], sUrl)
                val ifrHtml = runCatching { Http.get(ifr, referer = sUrl) }.getOrNull().orEmpty()
                pat.findAll(ifrHtml).forEach { pm ->
                    val v = pm.groupValues[1]
                    if (!v.contains(".vtt") && !v.contains(".js")) {
                        out.add(StreamSource(v, "Aflamy", ifr))
                    }
                }
            }
        }
        return out
    }

    private fun extractGeneric(url: String, referer: String, depth: Int): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val html = runCatching { Http.get(url, referer = referer) }.getOrNull().orEmpty()
        if (html.isBlank()) return emptyList()
        val unpacked = unpackPacker(html)?.let { "$html\n$it" } ?: html

        Regex("""https?://[^\s"'<>\\]+\.m3u8[^\s"'<>\\]*""", RegexOption.IGNORE_CASE).findAll(unpacked).forEach {
            val u = it.value.replace("\\/", "/")
            out.add(StreamSource(u, labelFromUrl(u, "HLS"), url, isHls = true))
        }
        Regex("""https?://[^\s"'<>\\]+\.mp4[^\s"'<>\\]*""", RegexOption.IGNORE_CASE).findAll(unpacked).forEach {
            val u = it.value.replace("\\/", "/")
            out.add(StreamSource(u, labelFromUrl(u, "MP4"), url, isHls = false))
        }

        if (out.isEmpty() && depth < 2) {
            val doc = Jsoup.parse(html, url)
            val iframes = doc.select("iframe[src], iframe[data-src], source[src]").mapNotNull { el ->
                Http.fixUrl(el.attr("src").ifBlank { el.attr("data-src") }, url).takeIf { it.startsWith("http") && it != url }
            }
            for (ifr in iframes.distinct().take(4)) {
                out.addAll(extract(ifr, url, depth + 1))
                if (out.isNotEmpty()) break
            }
        }
        return out
    }

    private fun labelFromUrl(url: String, prefix: String): String {
        val q = when {
            url.contains("1080") -> "1080p"
            url.contains("720") -> "720p"
            url.contains("480") -> "480p"
            url.contains("360") -> "360p"
            else -> ""
        }
        return if (q.isNotBlank()) "$prefix ($q)" else prefix
    }
}
