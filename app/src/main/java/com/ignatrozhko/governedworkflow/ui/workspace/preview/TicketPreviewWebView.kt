package com.ignatrozhko.governedworkflow.ui.workspace.preview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.webkit.WebViewAssetLoader
import com.ignatrozhko.governedworkflow.ui.common.openExternalLink
import com.ignatrozhko.governedworkflow.ui.workspace.common.BundledAssetsOnlyClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Why the preview shows the original text; [wireValue] is what the converter reports. */
enum class PreviewNotice(val wireValue: String) {
    Malformed("malformed"),
    Entities("entities"),
    TooDeep("too_deep"),
    Failed("failed"),
}

/** The active theme's colors as CSS hex values, keyed by the variable names in preview.css. */
data class PreviewPalette(val colors: Map<String, String>)

/**
 * Runs the web panel's own converter and Markdown pipeline, so a preview reads the same on both. The content is
 * untrusted: there is no JavaScript bridge, network and file access are off and tapped links leave the app.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class TicketPreviewWebView(
    context: Context,
    private val source: String,
    private val palette: PreviewPalette,
    private val onNotice: (PreviewNotice?) -> Unit,
) : WebView(context) {
    init {
        setBackgroundColor(Color.TRANSPARENT)
        with(settings) {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
        }
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler(ASSETS_PATH, WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        webViewClient = PreviewClient(assetLoader)
        loadUrl(PAGE_URL)
    }

    private fun render() {
        val colors = JsonObject(palette.colors.mapValues { JsonPrimitive(it.value) })
        evaluateJavascript("gwPreview(${JsonPrimitive(source)}, $colors)") { result ->
            onNotice(PreviewNotice.entries.firstOrNull { JsonPrimitive(it.wireValue).toString() == result })
        }
    }

    private inner class PreviewClient(assetLoader: WebViewAssetLoader) : BundledAssetsOnlyClient(assetLoader) {
        override fun onPageFinished(view: WebView, url: String) = render()

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (request.hasGesture()) context.openExternalLink(request.url)
            return true
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            onNotice(PreviewNotice.Failed)
            return true
        }
    }

    private companion object {
        const val ASSETS_PATH = "/assets/"
        const val PAGE_URL = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/ticket/preview.html"
    }
}
