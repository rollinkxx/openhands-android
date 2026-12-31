package dev.rollinkxx.openhands.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView

/** One crouch, spin-jump and landing cycle of Kitsune Maple, in milliseconds. */
const val MASCOT_LOOP_MS = 5200

/**
 * Kitsune Maple: an original 3D fox that floats, blinks, wags its tail, waves,
 * then spins and jumps while the agent works. The scene is the same Three.js
 * animation as the approved mockup, bundled once into
 * assets/kitsune/kitsune.bundle.js and rendered by a transparent WebView.
 *
 * The WebView is created only while [active] is true and destroyed when it is
 * false, so no WebGL context or animation loop stays alive when the agent is
 * idle. The stage is 100 x 76 dp with the feet on the bottom edge, so the
 * caller can rest it directly on the composer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WorkingMascot(active: Boolean, modifier: Modifier = Modifier) {
    if (!active) return
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isLongClickable = false
            isHapticFeedbackEnabled = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnLongClickListener { true }
            // The mascot is decoration; touches pass through it to the screen below.
            setOnTouchListener { _, _ -> true }
            visibility = View.INVISIBLE // hide until the page is loaded, so there is no white flash
            settings.javaScriptEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.domStorageEnabled = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.setSupportZoom(false)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.visibility = View.VISIBLE
                }
            }
            loadUrl("file:///android_asset/kitsune/index.html")
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
            .testTag("mascot")
            .semantics {
                contentDescription = "Maskot rubah 3D Kitsune Maple sedang bergerak di atas kolom pesan"
            },
    )
}

/** Total animation loop length in milliseconds. */
fun mascotLoopMs(): Int = MASCOT_LOOP_MS
