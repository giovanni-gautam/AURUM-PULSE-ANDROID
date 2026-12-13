
package com.aurumpulse.app

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import android.graphics.Color
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingWebPermission: PermissionRequest? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null
    private var popupDialog: AlertDialog? = null

    companion object {
        private const val REQUEST_PERMISSIONS = 7301
        private const val APP_URL = "https://script.google.com/macros/s/AKfycbzmszpBOR1ZPAKoCFxQ3Vu5yW7CJz-sfh4uIq7Bs-zIor0OhFCPznf9fnmq3VG5WgPo6A/exec"
        private val RUNTIME_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 27, 49)
        window.navigationBarColor = Color.rgb(11, 27, 49)

        webView = WebView(this)
        setContentView(webView)
        configureWebView(webView, isPopup = false)
        webView.loadUrl(APP_URL)
    }

    private fun configureWebView(view: WebView, isPopup: Boolean) {
        view.setBackgroundColor(Color.WHITE)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            geolocationEnabled = true
        }

        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                v: WebView,
                request: WebResourceRequest
            ): Boolean {
                return false
            }
        }

        view.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val wantsCamera = request.resources.contains(
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    )
                    if (wantsCamera && !hasPermission(Manifest.permission.CAMERA)) {
                        pendingWebPermission = request
                        requestRuntimePermissions()
                    } else {
                        val allowed = request.resources.filter {
                            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                        }.toTypedArray()
                        if (allowed.isNotEmpty()) request.grant(allowed)
                        else request.deny()
                    }
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                runOnUiThread {
                    if (hasLocationPermission()) {
                        callback.invoke(origin, true, false)
                    } else {
                        pendingGeoOrigin = origin
                        pendingGeoCallback = callback
                        requestRuntimePermissions()
                    }
                }
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                runOnUiThread {
                    val popup = WebView(this@MainActivity)
                    configureWebView(popup, isPopup = true)
                    popup.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    val container = FrameLayout(this@MainActivity)
                    container.addView(popup)
                    popupDialog = AlertDialog.Builder(this@MainActivity)
                        .setView(container)
                        .setOnDismissListener {
                            popup.stopLoading()
                            popup.destroy()
                            popupDialog = null
                        }
                        .create()
                    popupDialog?.show()

                    val transport = resultMsg.obj as WebView.WebViewTransport
                    transport.webView = popup
                    resultMsg.sendToTarget()
                }
                return true
            }

            override fun onCloseWindow(window: WebView) {
                runOnUiThread { popupDialog?.dismiss() }
            }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean =
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
        hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun requestRuntimePermissions() {
        val missing = RUNTIME_PERMISSIONS.filter { !hasPermission(it) }
        if (missing.isEmpty()) {
            finishPendingPermissions()
        } else {
            ActivityCompat.requestPermissions(
                this, missing.toTypedArray(), REQUEST_PERMISSIONS
            )
        }
    }

    private fun finishPendingPermissions() {
        pendingWebPermission?.let { request ->
            if (hasPermission(Manifest.permission.CAMERA)) {
                val resources = request.resources.filter {
                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                }.toTypedArray()
                if (resources.isNotEmpty()) request.grant(resources)
                else request.deny()
            } else {
                request.deny()
            }
            pendingWebPermission = null
        }

        pendingGeoCallback?.let { callback ->
            val origin = pendingGeoOrigin ?: APP_URL
            callback.invoke(origin, hasLocationPermission(), false)
            pendingGeoCallback = null
            pendingGeoOrigin = null
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            finishPendingPermissions()
            if (!hasPermission(Manifest.permission.CAMERA) &&
                pendingWebPermission == null
            ) {
                Toast.makeText(
                    this,
                    "Camera permission is needed for LIVE GPS SELFIE.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (popupDialog?.isShowing == true) {
            popupDialog?.dismiss()
        } else if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
