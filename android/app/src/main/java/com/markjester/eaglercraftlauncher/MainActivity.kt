package com.markjester.eaglercraftlauncher

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    companion object {
        init { System.loadLibrary("eaglercraft_android_native") }
    }

    private external fun nativeEngineStatus(): String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            setBackgroundColor(Color.rgb(18, 22, 28))
        }
        val title = TextView(this).apply {
            text = "Eaglercraft Launcher"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val detail = TextView(this).apply {
            text = "Minecraft 1.8.8 · Native Rust development build"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
        }
        val status = TextView(this).apply {
            text = nativeEngineStatus()
            textSize = 13f
            setTextColor(Color.rgb(150, 220, 160))
            gravity = Gravity.CENTER
        }
        root.addView(title)
        root.addView(detail)
        root.addView(status)
        setContentView(root)
    }
}
