package com.ignatrozhko.governedworkflow.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.ignatrozhko.governedworkflow.R

private val EXTERNAL_SCHEMES = setOf("http", "https", "mailto")

/** Hands a web or mail link to the app that owns it; any other scheme is ignored. */
fun Context.openExternalLink(link: Uri) {
    val normalized = link.normalizeScheme()
    if (normalized.scheme !in EXTERNAL_SCHEMES) return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, normalized).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(this, R.string.link_no_app, Toast.LENGTH_SHORT).show()
    }
}
