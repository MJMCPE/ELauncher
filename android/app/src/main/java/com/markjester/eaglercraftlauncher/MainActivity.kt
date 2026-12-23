package com.markjester.eaglercraftlauncher

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.util.Log
import android.content.Intent
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    companion object {
        private const val BG = 0xFF10151D.toInt()
        private const val PANEL = 0xFF1B2430.toInt()
        private const val PANEL_ALT = 0xFF222E3C.toInt()
        private const val TEXT = 0xFFF3F6FA.toInt()
        private const val MUTED = 0xFFAAB6C5.toInt()
        private const val ACCENT = 0xFF9BD36A.toInt()
        private const val REQUEST_IMPORT_ATLAS = 4201
    }

    private external fun nativeEngineStatus(): String
    private external fun nativeInitRenderer(): Boolean
    private external fun nativeResizeRenderer(width: Int, height: Int)
    private external fun nativeRenderFrame()
    private external fun nativeSetTextureAtlas(pixels: ByteArray): Boolean
    private external fun nativeCameraGesture(deltaX: Float, deltaY: Float, zoomFactor: Float)
    private external fun nativeResetCamera()
    private external fun nativePingServer(address: String): String

    private val networkExecutor = Executors.newSingleThreadExecutor()
    private var engineLoaded = false
    private var installedEngineVersion = ""
    private var latestEngineVersion = ""
    private var updateAvailable = false
    private var downloadInProgress = false
    private var downloadButton: Button? = null
    private var downloadProgress: ProgressBar? = null
    private var downloadStatus: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var glView: GLSurfaceView
    private var previewFullscreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        val installedLibrary = java.io.File(filesDir, "engine/current/libeaglercraft_android_native.so")
        if (installedLibrary.isFile) {
            try {
                System.load(installedLibrary.absolutePath)
                engineLoaded = true
                installedEngineVersion = try {
                    val metadata = java.io.File(filesDir, "engine/current/version.json")
                    if (metadata.isFile) org.json.JSONObject(metadata.readText()).optString("version", "unknown")
                    else "unknown"
                } catch (_: Exception) { "unknown" }
            } catch (error: UnsatisfiedLinkError) {
                Log.e("ELauncher", "Installed Rust engine could not be loaded", error)
                Toast.makeText(this, "Installed engine is damaged. Download it again.", Toast.LENGTH_LONG).show()
            }
        }
        showHome()
        checkForEngineUpdates()
    }

    private fun checkForEngineUpdates() {
        downloadStatus?.text = if (engineLoaded) {
            "Installed engine $installedEngineVersion · checking for updates..."
        } else {
            "Checking for the latest Rust engine..."
        }
        networkExecutor.execute {
            try {
                val latest = EngineInstaller.latestVersion()
                mainHandler.post {
                    latestEngineVersion = latest
                    updateAvailable = !engineLoaded ||
                        installedEngineVersion == "unknown" || latest != installedEngineVersion
                    if (updateAvailable) {
                        downloadButton?.text = if (engineLoaded) "⬇  UPDATE ENGINE  ·  $latest" else "⬇  DOWNLOAD ENGINE  ·  $latest"
                        downloadButton?.isEnabled = true
                        downloadStatus?.text = if (engineLoaded) {
                            "Update available: $installedEngineVersion → $latest"
                        } else {
                            "Latest engine available: $latest"
                        }
                    } else {
                        downloadButton?.text = "▶  PLAY"
                        downloadButton?.isEnabled = true
                        downloadStatus?.text = "Engine up to date · $installedEngineVersion"
                    }
                }
            } catch (error: Exception) {
                mainHandler.post {
                    downloadStatus?.text = if (engineLoaded) {
                        "Engine $installedEngineVersion · update check unavailable"
                    } else {
                        "No engine installed · tap DOWNLOAD ENGINE to retry"
                    }
                }
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun panelBackground(color: Int = PANEL, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun text(
        value: String,
        size: Float,
        color: Int = TEXT,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun sectionCard(
        heading: String,
        description: String,
        tag: String,
        action: (() -> Unit)? = null
    ): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = panelBackground()
            isClickable = action != null
            isFocusable = action != null
            setOnClickListener { action?.invoke() }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(
            text(heading, 17f, TEXT, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val badge = text(tag, 10f, ACCENT, true).apply {
            setPadding(dp(9), dp(5), dp(9), dp(5))
            background = panelBackground(PANEL_ALT, 20)
        }
        top.addView(badge)
        card.addView(top)
        card.addView(text(description, 13f, MUTED).apply {
            setPadding(0, dp(8), 0, 0)
        })
        return card
    }

    private fun showHome() {
        // Landscape-first launcher: game selection on the left, tools on the right.
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(BG)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }

        val leftScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(14), dp(12))
        }
        val rightScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(4), dp(4))
        }

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        brand.addView(text("MINECRAFT 1.8.8", 21f, TEXT, true))
        brand.addView(text("RUST EDITION  /  NATIVE ARM64", 10f, 0xFFFFA45B.toInt(), true))
        left.addView(brand)

        // Keep the primary download/play action outside the hero card so it
        // remains visible on short landscape screens.
        val actionButton = Button(this).apply {
            text = if (engineLoaded) "▶  PLAY" else "⬇  DOWNLOAD ENGINE"
            textSize = 15f
            setTextColor(0xFF21170F.toInt())
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            background = panelBackground(0xFFFFA45B.toInt(), 14)
            isEnabled = !downloadInProgress
            setOnClickListener {
                if (engineLoaded && !updateAvailable) showMinecraftMenu() else startEngineDownload()
            }
        }
        downloadButton = actionButton
        left.addView(actionButton, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(12)
        })
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            visibility = if (downloadInProgress) View.VISIBLE else View.GONE
        }
        downloadProgress = progress
        left.addView(progress, LinearLayout.LayoutParams(-1, dp(8)).apply {
            topMargin = dp(7)
        })
        val downloadInfo = text(
            if (engineLoaded) "Engine installed · $installedEngineVersion"
            else if (downloadInProgress) "Preparing engine download..."
            else "Download the latest ARM64 Rust engine to enable the launcher preview.",
            10f, MUTED
        )
        downloadStatus = downloadInfo
        left.addView(downloadInfo, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(5)
        })

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF3A2A24.toInt(), 0xFF202B35.toInt(), 0xFF19242D.toInt())
            ).apply { cornerRadius = dp(22).toFloat() }
        }
        hero.addView(text("BUILT IN RUST.", 22f, TEXT, true))
        hero.addView(text("READY TO EXPLORE.", 22f, 0xFFFFA45B.toInt(), true))
        hero.addView(text(
            "A native ARM64 game client project powered by Rust and OpenGL ES.",
            12f, 0xFFD0D9E2.toInt()
        ).apply { setPadding(0, dp(10), 0, dp(16)) })

        val versionPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = panelBackground(0x553C5260, 14)
        }
        versionPanel.addView(text("SELECTED CLIENT", 10f, MUTED, true))
        versionPanel.addView(text("Minecraft 1.8.8", 18f, TEXT, true).apply {
            setPadding(0, dp(3), 0, 0)
        })
        versionPanel.addView(text("Java Edition  ·  Protocol 47 target", 10f, MUTED))
        hero.addView(versionPanel)
        hero.addView(text(
            "Current build opens the native renderer preview. Full gameplay is still in development.",
            10f, MUTED
        ).apply { setPadding(0, dp(10), 0, 0) })

        left.addView(hero, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(18)
            bottomMargin = dp(12)
        })
        left.addView(text("NATIVE CORE  •  ARM64  •  GLES 3.0", 10f, MUTED, true))
        left.addView(text("Status: " + if (engineLoaded) nativeEngineStatus() else "Engine not installed", 10f, 0xFFFFA45B.toInt()).apply {
            setPadding(0, dp(6), 0, 0)
        })

        left.addView(Button(this).apply {
            text = "IMPORT 1.8.8 JAR / RESOURCE ZIP"
            isAllCaps = false
            textSize = 12f
            setTextColor(TEXT)
            background = panelBackground(PANEL_ALT, 12)
            setOnClickListener { importTextureAtlas() }
        }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })

        right.addView(text("LAUNCHER MODULES", 12f, MUTED, true).apply {
            setPadding(dp(2), 0, 0, dp(10))
        })
        val gap = dp(9)
        right.addView(sectionCard(
            "Graphics & shaders",
            "OpenGL ES renderer, graphics settings and future shader-pack support.",
            "IN DEV",
            { showInfoPage(
                "Graphics & shaders",
                "The preview currently uses built-in OpenGL ES 3.0 shaders. External shader packs are not supported yet.\n\nPlanned Rust renderer work:\n• Shader-pack import and validation\n• Pack selection and enable/disable\n• Shader options and safe reload\n• Performance and compatibility checks",
                "RUST RENDERER · IN DEVELOPMENT"
            ) }
        ), LinearLayout.LayoutParams(-1, 0, 1f).apply { bottomMargin = gap })
        right.addView(sectionCard(
            "Resource packs",
            "Texture assets and pack management for the 1.8.8 pipeline.",
            "PLANNED",
            { showInfoPage(
                "Resource packs",
                "Resource-pack support is planned. The engine still needs asset loading, texture-atlas building and pack-priority rules.\n\nThe launcher will eventually let you import, enable, disable and remove packs.",
                "ASSET PIPELINE · PLANNED"
            ) }
        ), LinearLayout.LayoutParams(-1, 0, 1f).apply { bottomMargin = gap })
        right.addView(sectionCard(
            "Versions & multiplayer",
            "Check Java Edition 1.8.8 server availability using a protocol-47 TCP status ping.",
            "STATUS PING",
            { showMultiplayerPage() }
        ), LinearLayout.LayoutParams(-1, 0, 1f))
        right.addView(text(
            "EARLY DEVELOPMENT BUILD  ·  PREVIEW ONLY — NOT PLAYABLE MINECRAFT",
            9f, MUTED
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(10), dp(4), 0)
        })

        leftScroll.addView(left)
        rightScroll.addView(right, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        page.addView(leftScroll, LinearLayout.LayoutParams(0, -1, 0.92f))
        page.addView(rightScroll, LinearLayout.LayoutParams(0, -1, 1.08f))
        setContentView(page)
    }


    private fun startEngineDownload() {
        if (downloadInProgress) return
        downloadInProgress = true
        downloadButton?.isEnabled = false
        downloadButton?.text = "DOWNLOADING..."
        downloadProgress?.visibility = View.VISIBLE
        downloadProgress?.progress = 0
        downloadStatus?.text = "Checking GitHub release..."
        networkExecutor.execute {
            EngineInstaller.install(
                this,
                onProgress = { progress ->
                    mainHandler.post {
                        val percent = if (progress.total > 0L) {
                            ((progress.downloaded * 1000L) / progress.total).toInt().coerceIn(0, 1000)
                        } else 0
                        downloadProgress?.progress = percent
                        val totalText = if (progress.total > 0L) formatBytes(progress.total) else "unknown size"
                        val etaText = if (progress.total > 0L) formatEta(progress.secondsRemaining) else "calculating..."
                        downloadStatus?.text =
                            "engine-android-arm64.zip · ${formatBytes(progress.downloaded)} / $totalText\n" +
                            "${formatBytes(progress.bytesPerSecond)}/s · ETA $etaText"
                    }
                },
                onStage = { stage ->
                    mainHandler.post { downloadStatus?.text = stage }
                },
                onSuccess = { library, version ->
                    mainHandler.post {
                        try {
                            val wasUpdating = engineLoaded
                            installedEngineVersion = version
                            latestEngineVersion = version
                            updateAvailable = false
                            downloadInProgress = false
                            if (wasUpdating) {
                                // The old native library is already mapped in this process.
                                // Restart before loading the replaced library.
                                downloadButton?.isEnabled = true
                                downloadButton?.text = "RESTART LAUNCHER"
                                downloadButton?.setOnClickListener {
                                    Toast.makeText(this, "Close and reopen ELauncher to activate engine $version", Toast.LENGTH_LONG).show()
                                }
                                downloadStatus?.text = "Engine $version installed. Close and reopen the launcher to activate it."
                                Toast.makeText(this, "Engine updated. Restart ELauncher to activate $version", Toast.LENGTH_LONG).show()
                            } else {
                                System.load(library.absolutePath)
                                engineLoaded = true
                                Toast.makeText(this, "Rust engine $version installed", Toast.LENGTH_LONG).show()
                                showHome()
                            }
                        } catch (error: UnsatisfiedLinkError) {
                            downloadInProgress = false
                            downloadButton?.isEnabled = true
                            downloadButton?.text = "RETRY DOWNLOAD"
                            downloadStatus?.text = "Engine installed but could not load: ${error.message}"
                            Toast.makeText(this, "Engine load failed", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onError = { message ->
                    mainHandler.post {
                        downloadInProgress = false
                        downloadButton?.isEnabled = true
                        downloadButton?.text = "↻  RETRY DOWNLOAD"
                        downloadProgress?.visibility = View.GONE
                        downloadStatus?.text = "Download failed: $message"
                        Toast.makeText(this, "Engine download failed", Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
        return String.format(java.util.Locale.US, "%.2f MB", kb / 1024.0)
    }

    private fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return "under 1s"
        val minutes = seconds / 60L
        val remainder = seconds % 60L
        return if (minutes > 0L) "${minutes}m ${remainder}s" else "${remainder}s"
    }

    private fun showMinecraftMenu() {
        // Classic Java 1.8 menu composition. The panorama/logo are still placeholders
        // until the user imports a legitimate 1.8.8 client resource pack.
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF263746.toInt()) }
        val assetRoot = java.io.File(filesDir, "assets/1.8.8")
        val panoramaFile = java.io.File(assetRoot, "gui/title/background/panorama_0.png")
        if (panoramaFile.isFile) {
            try {
                val panorama = android.graphics.BitmapFactory.decodeFile(panoramaFile.absolutePath)
                if (panorama != null) {
                    root.addView(ImageView(this).apply {
                        setImageBitmap(panorama)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }, FrameLayout.LayoutParams(-1, -1))
                }
            } catch (error: Exception) {
                Log.w("ELauncher", "Could not decode imported panorama", error)
            }
        }
        val darkOverlay = View(this).apply { setBackgroundColor(0x66000000) }
        root.addView(darkOverlay, FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(12), dp(18), dp(38))
        }
        val topSpace = View(this)
        content.addView(topSpace, LinearLayout.LayoutParams(1, 0, 0.8f))

        val logoFile = java.io.File(assetRoot, "gui/title/minecraft.png")
        if (logoFile.isFile) {
            try {
                val logoBitmap = android.graphics.BitmapFactory.decodeFile(logoFile.absolutePath)
                if (logoBitmap != null) {
                    content.addView(ImageView(this).apply {
                        setImageBitmap(logoBitmap)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        adjustViewBounds = true
                        setPadding(dp(12), 0, dp(12), 0)
                    }, LinearLayout.LayoutParams(-1, dp(92)))
                }
            } catch (error: Exception) {
                Log.w("ELauncher", "Could not decode imported Minecraft logo", error)
            }
        } else {
            val logo = text("MINECRAFT", 43f, 0xFFF5F5F5.toInt(), true).apply {
                gravity = Gravity.CENTER
                letterSpacing = -0.035f
                setShadowLayer(dp(5).toFloat(), dp(3).toFloat(), dp(4).toFloat(), Color.BLACK)
            }
            content.addView(logo, LinearLayout.LayoutParams(-1, -2))
        }
        content.addView(text("JAVA EDITION", 11f, 0xFFE6E6E6.toInt(), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.20f
            setShadowLayer(dp(2).toFloat(), 1f, 1f, Color.BLACK)
            setPadding(0, dp(2), 0, dp(13))
        })

        val menuWidth = dp(420)
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val widgetsFile = java.io.File(assetRoot, "gui/widgets.png")
        val widgetTexture = if (widgetsFile.isFile) {
            try { android.graphics.BitmapFactory.decodeFile(widgetsFile.absolutePath) }
            catch (error: Exception) {
                Log.w("ELauncher", "Could not decode widgets texture", error)
                null
            }
        } else null

        fun buttonTextureBackground(disabled: Boolean): android.graphics.drawable.Drawable? {
            val source = widgetTexture ?: return null
            if (source.width < 200 || source.height < 106) return null
            fun stateDrawable(row: Int): android.graphics.drawable.Drawable {
                val crop = android.graphics.Bitmap.createBitmap(source, 0, row, 200, 20)
                return android.graphics.drawable.BitmapDrawable(resources, crop).apply {
                    gravity = android.view.Gravity.FILL
                    isFilterBitmap = false
                }
            }
            val states = android.graphics.drawable.StateListDrawable()
            if (disabled) {
                states.addState(intArrayOf(), stateDrawable(86))
            } else {
                states.addState(intArrayOf(android.R.attr.state_pressed), stateDrawable(66))
                states.addState(intArrayOf(android.R.attr.state_focused), stateDrawable(66))
                states.addState(intArrayOf(), stateDrawable(46))
            }
            return states
        }

        fun classicButton(label: String, enabled: Boolean = true, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 14f
                minHeight = 0
                minimumHeight = 0
                setPadding(dp(8), 0, dp(8), 0)
                setTextColor(if (enabled) 0xFFFFFFFF.toInt() else 0xFFAAAAAA.toInt())
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                background = buttonTextureBackground(!enabled) ?: GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0xFF858585.toInt(), 0xFF555555.toInt())
                ).apply {
                    cornerRadius = dp(1).toFloat()
                    setStroke(dp(2), 0xFF242424.toInt())
                }
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.55f
                setOnClickListener { action() }
            }
        }
        fun addWide(label: String, enabled: Boolean = true, action: () -> Unit) {
            buttons.addView(classicButton(label, enabled, action),
                LinearLayout.LayoutParams(menuWidth, dp(42)).apply { bottomMargin = dp(6) })
        }
        addWide("Singleplayer") {
            showInfoPage(
                "Singleplayer",
                "Singleplayer is not playable yet. World generation, collision, block interaction and world saving are still being implemented.",
                "SINGLEPLAYER · IN DEVELOPMENT"
            )
        }
        addWide("Multiplayer") { showMultiplayerPage() }
        addWide("Minecraft Realms", false) {}

        val bottomButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottomButtons.addView(classicButton("Options...", true) {
            showInfoPage(
                "Options",
                "Controls, video settings, sound, language and resource-pack settings will be added as the game systems are implemented.",
                "OPTIONS"
            )
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(3) })
        bottomButtons.addView(classicButton("Quit Game", true) {
            finish()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(3) })
        buttons.addView(bottomButtons, LinearLayout.LayoutParams(menuWidth, dp(42)))
        content.addView(buttons)

        content.addView(text("Rust Edition · Development build", 11f, 0xFFFFFF55.toInt(), true).apply {
            gravity = Gravity.CENTER
            rotation = -7f
            setShadowLayer(dp(2).toFloat(), 1f, 1f, Color.BLACK)
            setPadding(0, dp(10), 0, dp(2))
        })
        val bottomSpace = View(this)
        content.addView(bottomSpace, LinearLayout.LayoutParams(1, 0, 0.8f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        footer.addView(text("Minecraft 1.8.8", 10f, 0xFFFFFFFF.toInt(), true),
            LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(text("Copyright Mojang AB. Do not distribute.", 9f, 0xFFEAEAEA.toInt()).apply {
            gravity = Gravity.END
        })
        root.addView(footer, FrameLayout.LayoutParams(-1, dp(28), Gravity.BOTTOM))
        setContentView(root)
    }

    private fun showMultiplayerPage() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(BG)
        }
        val back = Button(this).apply {
            text = "←  Back to Minecraft 1.8.8 Rust Edition"
            isAllCaps = false
            setTextColor(TEXT)
            background = panelBackground(PANEL)
            setOnClickListener { showHome() }
        }
        page.addView(back, LinearLayout.LayoutParams(-1, dp(48)))
        page.addView(text("JAVA EDITION MULTIPLAYER", 22f, TEXT, true).apply {
            setPadding(0, dp(24), 0, dp(6))
        })
        page.addView(text("Protocol 47 · TCP · Default port 25565", 12f, ACCENT, true)
            .apply { setPadding(0, 0, 0, dp(16)) })

        val addressInput = EditText(this).apply {
            hint = "Server address (example.org:25565)"
            setHintTextColor(MUTED)
            setTextColor(TEXT)
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = panelBackground(PANEL_ALT, 12)
        }
        page.addView(addressInput, LinearLayout.LayoutParams(-1, dp(52)))
        val pingButton = Button(this).apply {
            text = if (engineLoaded) "PING SERVER" else "DOWNLOAD ENGINE FIRST"
            isAllCaps = false
            isEnabled = engineLoaded
            alpha = if (engineLoaded) 1.0f else 0.55f
            setTextColor(0xFF21170F.toInt())
            background = panelBackground(0xFFFFA45B.toInt(), 12)
        }
        page.addView(pingButton, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(12)
        })
        val result = text(
            "Enter a Java server address to check whether it responds to a 1.8.8 status ping.",
            13f, MUTED
        ).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = panelBackground()
            setLineSpacing(dp(4).toFloat(), 1.0f)
        }
        page.addView(result, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
        })
        page.addView(text(
            "Status ping does not log you in. Account authentication, joining worlds and gameplay are not implemented yet.",
            11f, MUTED
        ).apply { setPadding(dp(4), dp(14), dp(4), 0) })

        pingButton.setOnClickListener {
            val address = addressInput.text.toString().trim()
            if (address.isEmpty()) {
                addressInput.error = "Enter a server address"
                return@setOnClickListener
            }
            pingButton.isEnabled = false
            pingButton.text = "CONNECTING..."
            result.text = "Connecting to $address"
            networkExecutor.execute {
                val response = try {
                    nativePingServer(address)
                } catch (error: Exception) {
                    "ERROR\n${error.message ?: "Native status ping failed"}"
                }
                mainHandler.post {
                    pingButton.isEnabled = true
                    pingButton.text = "PING SERVER"
                    if (response.startsWith("OK\n")) {
                        result.setTextColor(ACCENT)
                        result.text = "SERVER ONLINE\n" + response.substring(3)
                    } else {
                        result.setTextColor(0xFFFF9B83.toInt())
                        result.text = response.removePrefix("ERROR\n")
                    }
                }
            }
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
        }
        scroll.addView(page, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        setContentView(scroll)
    }

    private fun showInfoPage(title: String, details: String, status: String) {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(BG)
        }
        val back = Button(this).apply {
            text = "←  Back to Minecraft 1.8.8 Rust Edition"
            isAllCaps = false
            setTextColor(TEXT)
            background = panelBackground(PANEL)
            setOnClickListener { showHome() }
        }
        page.addView(back, LinearLayout.LayoutParams(-1, dp(48)))
        page.addView(text(title, 25f, TEXT, true).apply {
            setPadding(0, dp(28), 0, dp(8))
        })
        page.addView(text(status, 11f, ACCENT, true).apply {
            setPadding(0, 0, 0, dp(18))
        })
        page.addView(text(details, 14f, MUTED).apply {
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = panelBackground()
            setLineSpacing(dp(5).toFloat(), 1.0f)
        })
        page.addView(text(
            "This page is part of the launcher interface. Features marked planned are not implemented yet.",
            11f, MUTED
        ).apply {
            setPadding(dp(4), dp(18), dp(4), 0)
        })
        setContentView(page)
    }

    private fun importTextureAtlas() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT_ATLAS)
        } catch (error: Exception) {
            Toast.makeText(this, "Could not open file picker", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses the compatible Android activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT_ATLAS || resultCode != RESULT_OK || data?.data == null) return
        try {
            val input = contentResolver.openInputStream(data.data!!)
                ?: throw IllegalStateException("Selected file could not be read")
            val bytes = input.use { it.readBytes() }
            if (bytes.size == 64 * 16 * 4) {
                val target = java.io.File(filesDir, "assets/1.8.8/terrain-atlas.rgba")
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
                Toast.makeText(this, "Terrain atlas imported.", Toast.LENGTH_LONG).show()
                return
            }
            val root = java.io.File(filesDir, "assets/1.8.8")
            root.mkdirs()
            var imported = 0
            val wanted = setOf(
                "assets/minecraft/textures/gui/title/minecraft.png",
                "assets/minecraft/textures/gui/title/background/panorama_0.png",
                "assets/minecraft/textures/gui/title/background/panorama_1.png",
                "assets/minecraft/textures/gui/title/background/panorama_2.png",
                "assets/minecraft/textures/gui/title/background/panorama_3.png",
                "assets/minecraft/textures/gui/title/background/panorama_4.png",
                "assets/minecraft/textures/gui/title/background/panorama_5.png",
                "assets/minecraft/textures/gui/widgets.png"
            )
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\\\', '/')
                    if (!entry.isDirectory && wanted.contains(name)) {
                        val relative = name.removePrefix("assets/minecraft/textures/")
                        val output = java.io.File(root, relative)
                        output.parentFile?.mkdirs()
                        output.outputStream().use { out -> zip.copyTo(out) }
                        imported++
                    }
                    zip.closeEntry()
                }
            }
            if (imported == 0) {
                throw IllegalArgumentException("No Java 1.8.x menu textures found. Select the original 1.8.8 JAR or a resource ZIP.")
            }
            Toast.makeText(this, "Imported $imported Minecraft menu texture files.", Toast.LENGTH_LONG).show()
        } catch (error: Exception) {
            Toast.makeText(this, "Texture import failed: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showPreview() {
        val root = FrameLayout(this).apply { setBackgroundColor(BG) }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            setBackgroundColor(BG)
        }
        val back = Button(this).apply {
            text = "←  Back to Minecraft 1.8.8 Rust Edition"
            isAllCaps = false
            setTextColor(TEXT)
            background = panelBackground(PANEL)
            setOnClickListener {
                leavePreviewFullscreen()
                showHome()
            }
        }
        page.addView(back, LinearLayout.LayoutParams(-1, dp(48)))
        val subtitle = text(
            "Rust · OpenGL ES 3.0 · Renderer preview",
            12f, MUTED
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(5))
        }
        page.addView(subtitle)
        val cameraControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(7))
        }
        fun cameraButton(label: String, action: () -> Unit): Button =
            Button(this).apply {
                text = label
                textSize = 12f
                isAllCaps = false
                setTextColor(TEXT)
                background = panelBackground(PANEL, 12)
                setOnClickListener { action() }
            }
        cameraControls.addView(cameraButton("−  ZOOM OUT") {
            glView.queueEvent { nativeCameraGesture(0f, 0f, 0.82f) }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(5) })
        cameraControls.addView(cameraButton("RESET VIEW") {
            glView.queueEvent { nativeResetCamera() }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            leftMargin = dp(5)
            rightMargin = dp(5)
        })
        cameraControls.addView(cameraButton("+  ZOOM IN") {
            glView.queueEvent { nativeCameraGesture(0f, 0f, 1.22f) }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(5) })
        page.addView(cameraControls, LinearLayout.LayoutParams(-1, dp(48)))
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(NativeRenderer())
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        var previousX = 0f
        var previousY = 0f
        var dragging = false
        val scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor.coerceIn(0.85f, 1.18f)
                glView.queueEvent { nativeCameraGesture(0f, 0f, factor) }
                return true
            }
        })
        glView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    previousX = event.x
                    previousY = event.y
                    dragging = true
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging && event.pointerCount == 1 && !scaleDetector.isInProgress) {
                        val dx = event.x - previousX
                        val dy = event.y - previousY
                        glView.queueEvent { nativeCameraGesture(dx * 0.008f, dy * 0.008f, 1f) }
                    }
                    previousX = event.x
                    previousY = event.y
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    true
                }
                else -> true
            }
        }
        page.addView(glView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(page, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val fullscreenButton = Button(this).apply {
            text = "⛶  FULLSCREEN"
            textSize = 12f
            isAllCaps = false
            setTextColor(TEXT)
            background = panelBackground(PANEL, 12)
        }
        fullscreenButton.setOnClickListener {
            setPreviewFullscreen(!previewFullscreen, page, back, subtitle, cameraControls, fullscreenButton)
        }
        root.addView(fullscreenButton, FrameLayout.LayoutParams(
            dp(150), dp(42), Gravity.TOP or Gravity.END
        ).apply {
            topMargin = dp(12)
            rightMargin = dp(18)
        })
        setContentView(root)
    }

    private fun setPreviewFullscreen(
        enabled: Boolean,
        page: LinearLayout,
        back: View,
        subtitle: View,
        controls: View,
        button: Button
    ) {
        previewFullscreen = enabled
        page.setPadding(if (enabled) 0 else dp(12), if (enabled) 0 else dp(10),
            if (enabled) 0 else dp(12), if (enabled) 0 else dp(12))
        back.visibility = if (enabled) View.GONE else View.VISIBLE
        subtitle.visibility = if (enabled) View.GONE else View.VISIBLE
        controls.visibility = if (enabled) View.GONE else View.VISIBLE
        button.text = if (enabled) "✕  EXIT FULLSCREEN" else "⛶  FULLSCREEN"
        window.decorView.systemUiVisibility = if (enabled) {
            (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        } else {
            View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    private fun leavePreviewFullscreen() {
        previewFullscreen = false
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
    }

    override fun onResume() {
        super.onResume()
        if (::glView.isInitialized && glView.parent != null) glView.onResume()
    }

    override fun onPause() {
        if (::glView.isInitialized && glView.parent != null) glView.onPause()
        super.onPause()
    }

    private inner class NativeRenderer : GLSurfaceView.Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            if (!nativeInitRenderer()) {
                Log.e("ELauncher", "Rust GLES renderer initialization failed")
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Renderer initialization failed", Toast.LENGTH_LONG).show()
                }
            } else {
                Log.i("ELauncher", "Rust GLES renderer initialized")
                val atlasFile = java.io.File(filesDir, "assets/1.8.8/terrain-atlas.rgba")
                if (atlasFile.isFile) {
                    try {
                        if (nativeSetTextureAtlas(atlasFile.readBytes())) {
                            Log.i("ELauncher", "Loaded external 1.8.8 terrain texture atlas")
                        } else {
                            Log.w("ELauncher", "Texture atlas rejected: expected 64x16 RGBA (4096 bytes)")
                        }
                    } catch (error: Exception) {
                        Log.e("ELauncher", "Could not load external terrain atlas", error)
                    }
                } else {
                    Log.i("ELauncher", "No external 1.8.8 atlas installed; using development placeholder")
                }
            }
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            nativeResizeRenderer(width, height)
        }

        override fun onDrawFrame(gl: GL10?) {
            nativeRenderFrame()
        }
    }
}
