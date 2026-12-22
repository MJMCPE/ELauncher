package com.markjester.eaglercraftlauncher

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    companion object {
        init { System.loadLibrary("eaglercraft_android_native") }
        private const val BG = 0xFF10151D.toInt()
        private const val PANEL = 0xFF1B2430.toInt()
        private const val PANEL_ALT = 0xFF222E3C.toInt()
        private const val TEXT = 0xFFF3F6FA.toInt()
        private const val MUTED = 0xFFAAB6C5.toInt()
        private const val ACCENT = 0xFF9BD36A.toInt()
    }

    private external fun nativeEngineStatus(): String
    private external fun nativeInitRenderer(): Boolean
    private external fun nativeResizeRenderer(width: Int, height: Int)
    private external fun nativeRenderFrame()

    private lateinit var glView: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        showHome()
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
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        brand.addView(text("E L A U N C H E R", 19f, TEXT, true))
        brand.addView(text("JAVA EDITION · ANDROID", 10f, MUTED, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(text("ARM64", 11f, ACCENT, true).apply {
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = panelBackground(PANEL, 20)
        })
        content.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF293C45.toInt(), 0xFF1A2835.toInt(), 0xFF202B3A.toInt())
            ).apply { cornerRadius = dp(22).toFloat() }
        }
        hero.addView(text("YOUR NEXT\nBLOCK-BUILDING ADVENTURE", 22f, TEXT, true))
        hero.addView(text(
            "A native Rust-powered Minecraft 1.8.8 client project.",
            13f, 0xFFD0D9E2.toInt()
        ).apply { setPadding(0, dp(10), 0, dp(18)) })

        val versionPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = panelBackground(0x553C5260, 14)
        }
        versionPanel.addView(text("SELECTED VERSION", 10f, MUTED, true))
        versionPanel.addView(text("Minecraft 1.8.8", 18f, TEXT, true).apply {
            setPadding(0, dp(4), 0, 0)
        })
        versionPanel.addView(text("Java Edition · Protocol 47 target", 11f, MUTED))
        hero.addView(versionPanel)

        val play = Button(this).apply {
            text = "OPEN RENDERER PREVIEW"
            textSize = 13f
            setTextColor(0xFF142014.toInt())
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            background = panelBackground(ACCENT, 14)
            setOnClickListener { showPreview() }
        }
        hero.addView(play, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(16) })
        content.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, -2
        ).apply { topMargin = dp(22) })

        content.addView(text("ENGINE FEATURES", 12f, MUTED, true).apply {
            setPadding(dp(2), dp(24), 0, dp(10))
        })
        val gap = dp(10)
        content.addView(sectionCard(
            "Graphics & shaders",
            "Graphics options and the planned shader-pack manager. External shader packs are not active yet.",
            "OPEN",
            { showInfoPage(
                "Graphics & shaders",
                "The current preview uses built-in OpenGL ES 3.0 shaders. External shader packs are not supported yet.\n\nPlanned work:\n• Shader-pack import and validation\n• Pack selection and enable/disable\n• Shader options and safe reload\n• Performance and compatibility checks",
                "SHADER LOADER · PLANNED"
            ) }
        ), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
        content.addView(sectionCard(
            "Resource packs",
            "Import and manage texture packs for the 1.8.8 asset pipeline.",
            "OPEN",
            { showInfoPage(
                "Resource packs",
                "Resource-pack support is planned. The engine still needs asset loading, texture-atlas building and pack-priority rules.\n\nThe launcher will eventually let you import, enable, disable and remove packs.",
                "ASSET PIPELINE · PLANNED"
            ) }
        ), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
        content.addView(sectionCard(
            "Versions & multiplayer",
            "Choose the client target and connection type.",
            "OPEN",
            { showInfoPage(
                "Versions & multiplayer",
                "Selected target: Minecraft Java 1.8.8 (protocol 47).\n\nConnection targets:\n• Standard Java servers over TCP\n• Eaglercraft-compatible gateways over their own transport\n\nBoth connection adapters are still under development. No server login is implemented yet.",
                "PROTOCOL LAYERS · PLANNED"
            ) }
        ), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })

        content.addView(text("ENGINE STATUS", 12f, MUTED, true).apply {
            setPadding(dp(2), dp(14), 0, dp(8))
        })
        content.addView(text(nativeEngineStatus(), 11f, ACCENT).apply {
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = panelBackground()
        })
        content.addView(text(
            "ELauncher is an early development build. The preview is not playable Minecraft yet.",
            11f, MUTED
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(18), dp(8), dp(4))
        })

        scroll.addView(content)
        page.addView(scroll)
        setContentView(page)
    }

    private fun showInfoPage(title: String, details: String, status: String) {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(BG)
        }
        val back = Button(this).apply {
            text = "←  Back to ELauncher"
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

    private fun showPreview() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            setBackgroundColor(BG)
        }
        val back = Button(this).apply {
            text = "←  Back to ELauncher"
            isAllCaps = false
            setTextColor(TEXT)
            background = panelBackground(PANEL)
            setOnClickListener { showHome() }
        }
        page.addView(back, LinearLayout.LayoutParams(-1, dp(48)))
        page.addView(text(
            "Rust · OpenGL ES 3.0 · Renderer preview",
            12f, MUTED
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        })
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(NativeRenderer())
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        page.addView(glView, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(page)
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
