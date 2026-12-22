package com.markjester.eaglercraftlauncher

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    companion object {
        init { System.loadLibrary("eaglercraft_android_native") }
    }

    private external fun nativeEngineStatus(): String
    private external fun nativeInitRenderer(): Boolean
    private external fun nativeResizeRenderer(width: Int, height: Int)
    private external fun nativeRenderFrame()

    private lateinit var glView: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
            setBackgroundColor(Color.rgb(18, 22, 28))
        }

        val title = TextView(this).apply {
            text = "Eaglercraft Launcher"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val detail = TextView(this).apply {
            text = "Minecraft 1.8.8 · Rust GLES 3.0 renderer"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        }

        val status = TextView(this).apply {
            text = nativeEngineStatus()
            textSize = 12f
            setTextColor(Color.rgb(150, 220, 160))
            gravity = Gravity.CENTER
            setPadding(4, 4, 4, 10)
        }

        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(NativeRenderer())
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        root.addView(title)
        root.addView(detail)
        root.addView(status)
        root.addView(
            glView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::glView.isInitialized) glView.onResume()
    }

    override fun onPause() {
        if (::glView.isInitialized) glView.onPause()
        super.onPause()
    }

    private inner class NativeRenderer : GLSurfaceView.Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            if (!nativeInitRenderer()) {
                Log.e("Eaglercraft", "Rust GLES renderer initialization failed")
            } else {
                Log.i("Eaglercraft", "Rust GLES renderer initialized")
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
