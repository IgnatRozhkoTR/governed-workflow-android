package com.ignatrozhko.governedworkflow.ui.workspace.common

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream

/** For pages that show agent- or tracker-written content: only bundled files load and the view never navigates. */
open class BundledAssetsOnlyClient(private val assetLoader: WebViewAssetLoader) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
        assetLoader.shouldInterceptRequest(request.url) ?: refused()

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

    private fun refused() = WebResourceResponse("text/plain", "utf-8", FORBIDDEN, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private companion object {
        const val FORBIDDEN = 403
    }
}
