package com.ignatrozhko.governedworkflow.ui.workspace.preview

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ignatrozhko.governedworkflow.MainActivity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The converter is the web panel's JavaScript and needs a real DOMParser, so the contract's examples run in the
 * preview's own WebView.
 */
@RunWith(AndroidJUnit4::class)
class TicketPreviewTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scenario = ActivityScenario.launch(MainActivity::class.java)
    private lateinit var webView: TicketPreviewWebView

    @After
    fun close() = scenario.close()

    @Test
    fun convert_shouldMatchTheContractExamples() {
        open("x")
        val examples = Json.parseToJsonElement(
            instrumentation.context.assets.open("ticket-examples.json").bufferedReader().readText(),
        ).jsonArray.map { it.jsonObject }
        assertEquals(6, examples.size)
        examples.forEach { example ->
            val input = example.getValue("input").jsonPrimitive
            val result = evaluate("TicketMarkdown.convert($input)").jsonObject
            listOf("format", "notice", "markdown").forEach { key -> assertEquals(example[key], result[key] ?: JsonNull) }
        }
    }

    @Test
    fun preview_shouldDropActiveContentAndUnsafeLinks() {
        open(
            "<script>window.pwned=1</script> [bad](javascript:alert(1)) [data](data:text/html,x) [ok](https://example.com) " +
                "![pic](https://example.com/p.png) <img src=x onerror=\"window.pwned=2\">",
        )

        assertEquals(JsonPrimitive(0), evaluate("document.querySelectorAll('#content script, #content img, [onerror]').length"))
        assertEquals(
            listOf("https://example.com", "https://example.com/p.png"),
            evaluate("[...document.querySelectorAll('a[href]')].map(a => a.getAttribute('href'))").jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals(JsonPrimitive("undefined"), evaluate("typeof window.pwned"))
    }

    @Test
    fun preview_shouldBreakLinesAndReportMalformedXml() {
        assertEquals(null, open("one\ntwo"))
        assertEquals(JsonPrimitive(1), evaluate("document.querySelectorAll('#content br').length"))

        assertEquals(PreviewNotice.Malformed, open("<issue><summary>Cart</sumary></issue>"))
    }

    private fun open(source: String): PreviewNotice? {
        val rendered = CountDownLatch(1)
        var notice: PreviewNotice? = null
        scenario.onActivity { activity ->
            webView = TicketPreviewWebView(activity, source, PreviewPalette(emptyMap())) {
                notice = it
                rendered.countDown()
            }
            activity.setContentView(webView)
        }
        check(rendered.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "The preview page did not render" }
        return notice
    }

    private fun evaluate(script: String): JsonElement {
        val done = CountDownLatch(1)
        var result = ""
        instrumentation.runOnMainSync {
            webView.evaluateJavascript(script) {
                result = it
                done.countDown()
            }
        }
        check(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "No result for $script" }
        return Json.parseToJsonElement(result)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 20L
    }
}
