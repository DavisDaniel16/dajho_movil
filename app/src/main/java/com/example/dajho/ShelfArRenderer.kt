package com.example.dajho

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.google.ar.core.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Camera background plus projection of a real AugmentedImage anchor into the overlay. */
class ShelfArRenderer(
    private val session: () -> Session?,
    private val rotation: () -> Int,
    private val overlay: (ArScreenPoint?) -> Unit,
    private val failure: (String) -> Unit
) : GLSurfaceView.Renderer {
    private val quad = floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val uv = floats(FloatArray(8))
    private var texture = 0
    private var program = 0
    private var position = 0
    private var texCoord = 0
    private var width = 1
    private var height = 1
    private var anchor: Anchor? = null
    private var tracked: AugmentedImage? = null
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val world = FloatArray(4)
    private val clip = FloatArray(4)
    private var lastOverlay = 0L
    @Volatile var failed = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            texture = ids[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val vertex = shader(GLES20.GL_VERTEX_SHADER,
                "attribute vec2 p; attribute vec2 t; varying vec2 uv; void main(){gl_Position=vec4(p,0.0,1.0); uv=t;}")
            val fragment = shader(GLES20.GL_FRAGMENT_SHADER,
                "#extension GL_OES_EGL_image_external : require\nprecision mediump float; uniform samplerExternalOES camera; varying vec2 uv; void main(){gl_FragColor=texture2D(camera,uv);}")
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertex); GLES20.glAttachShader(program, fragment)
            GLES20.glLinkProgram(program)
            val result = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, result, 0)
            check(result[0] == GLES20.GL_TRUE) { "No se pudo preparar la imagen de cámara" }
            GLES20.glDeleteShader(vertex); GLES20.glDeleteShader(fragment)
            position = GLES20.glGetAttribLocation(program, "p")
            texCoord = GLES20.glGetAttribLocation(program, "t")
        } catch (_: Exception) { failed = true; failure("No se pudo preparar la cámara en este equipo.") }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        GLES20.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val active = session() ?: return
        if (failed || texture == 0 || program == 0) return
        try {
            active.setDisplayGeometry(rotation(), width, height)
            active.setCameraTextureName(texture)
            val frame = active.update()
            if (frame.timestamp == 0L) return
            quad.position(0); uv.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, uv)
            quad.position(0); uv.position(0)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "camera"), 0)
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
            GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 0, uv)
            GLES20.glEnableVertexAttribArray(position); GLES20.glEnableVertexAttribArray(texCoord)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(position); GLES20.glDisableVertexAttribArray(texCoord)

            for (image in frame.getUpdatedTrackables(AugmentedImage::class.java)) {
                if (image.trackingState == TrackingState.TRACKING && image.trackingMethod == AugmentedImage.TrackingMethod.FULL_TRACKING) {
                    if (tracked != image || anchor == null) {
                        anchor?.detach()
                        tracked = image
                        anchor = image.createAnchor(image.centerPose)
                    }
                } else if (image == tracked && image.trackingState == TrackingState.STOPPED) {
                    clearAnchor()
                }
            }
            val now = System.nanoTime()
            if (now - lastOverlay < 66_000_000L) return
            lastOverlay = now
            val target = anchor
            if (frame.camera.trackingState != TrackingState.TRACKING ||
                target?.trackingState != TrackingState.TRACKING ||
                tracked?.trackingMethod != AugmentedImage.TrackingMethod.FULL_TRACKING) {
                overlay(null)
                return
            }
            frame.camera.getProjectionMatrix(projection, 0, 0.05f, 100f)
            frame.camera.getViewMatrix(view, 0)
            Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
            val pose = target.pose
            world[0] = pose.tx(); world[1] = pose.ty(); world[2] = pose.tz(); world[3] = 1f
            Matrix.multiplyMV(clip, 0, vp, 0, world, 0)
            overlay(ArProjection.screen(clip, width, height))
        } catch (_: Exception) {
            failed = true
            failure("Se interrumpió la cámara. Cierra otras aplicaciones de cámara y vuelve a intentar.")
        }
    }

    /** Only call once the rendering thread has paused. */
    fun clearAnchor() { anchor?.detach(); anchor = null; tracked = null }

    private fun shader(type: Int, source: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source); GLES20.glCompileShader(id)
        val result = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, result, 0)
        check(result[0] == GLES20.GL_TRUE) { "No se pudo compilar el renderizador" }
        return id
    }

    private fun floats(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }
}
