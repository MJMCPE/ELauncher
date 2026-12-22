package com.markjester.eaglercraftlauncher

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    companion object {
        init { System.loadLibrary("eaglercraft_android_native") }
    }

    private external fun nativeEngineStatus(): String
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
            text = "Minecraft 1.8.8 · GLES 3.0 renderer test"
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
            setRenderer(TriangleRenderer())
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
}

private class TriangleRenderer : GLSurfaceView.Renderer {
    private var program = 0
    private lateinit var vertexBuffer: FloatBuffer

    private val vertices = floatArrayOf(
        0.0f, 0.65f, 0.0f,
       -0.65f, -0.5f, 0.0f,
        0.65f, -0.5f, 0.0f
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.035f, 0.055f, 0.08f, 1.0f)

        val vertexShader = """
            #version 300 es
            layout(location = 0) in vec3 position;
            void main() {
                gl_Position = vec4(position, 1.0);
            }
        """.trimIndent()

        val fragmentShader = """
            #version 300 es
            precision mediump float;
            out vec4 color;
            void main() {
                color = vec4(0.20, 0.75, 0.48, 1.0);
            }
        """.trimIndent()

        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexShader)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentShader)
        program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val message = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            program = 0
            throw IllegalStateException("GLES program link failed: $message")
        }

        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)

        vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        vertexBuffer.position(0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (program == 0) return

        GLES30.glUseProgram(program)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, vertexBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glDisableVertexAttribArray(0)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compileStatus = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            val message = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw IllegalStateException("GLES shader compile failed: $message")
        }
        return shader
    }
}
