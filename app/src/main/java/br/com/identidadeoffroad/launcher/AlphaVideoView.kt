package br.com.identidadeoffroad.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Toca um vídeo do avatar com transparência.
 * Cada vídeo tem a imagem colorida na metade de cima e a transparência (em tons de cinza)
 * na metade de baixo; o shader junta as duas e a tela mostra só o boneco.
 */
@SuppressLint("ViewConstructor")
class AlphaVideoView(
    ctx: Context,
    private val resId: Int,
    private val listener: Listener
) : GLSurfaceView(ctx), GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {

    interface Listener {
        fun onStarted()
        fun onEnded()
        /** true = o toque foi no boneco */
        fun onTap(rawX: Float, rawY: Float): Boolean
    }

    private var player: MediaPlayer? = null
    @Volatile private var st: SurfaceTexture? = null
    private var surface: Surface? = null
    private var tex = 0
    private var prog = 0
    private val mtx = FloatArray(16)
    @Volatile private var newFrame = false
    private var hasFrame = false
    private var done = false

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply {
            // x, y, u, v
            put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
            position(0)
        }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        setRenderer(this)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    // ------------------------------------------------------------ GL (thread própria)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            prog = program(VS, FS)
            val t = IntArray(1); GLES20.glGenTextures(1, t, 0); tex = t[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val s = SurfaceTexture(tex)
            s.setOnFrameAvailableListener(this)
            st = s
            hasFrame = false
            val sf = Surface(s)
            surface = sf
            post { attach(sf) }
        } catch (e: Throwable) {
            post { finish() }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val s = st ?: return
        if (newFrame) {
            newFrame = false
            try { s.updateTexImage(); s.getTransformMatrix(mtx); hasFrame = true } catch (_: Throwable) { return }
        }
        if (!hasFrame) return
        GLES20.glUseProgram(prog)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uS"), 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uTex"), 1, false, mtx, 0)
        val aPos = GLES20.glGetAttribLocation(prog, "aPos")
        val aUv = GLES20.glGetAttribLocation(prog, "aUv")
        quad.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aPos)
        quad.position(2)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture?) {
        newFrame = true
        requestRender()
    }

    // ------------------------------------------------------------ vídeo (thread principal)

    private fun attach(sf: Surface) {
        if (done) return
        val existing = player
        if (existing != null) { try { existing.setSurface(sf) } catch (_: Throwable) { }; return }
        try {
            val mp = MediaPlayer()
            val afd = resources.openRawResourceFd(resId)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setSurface(sf)
            mp.setVolume(0f, 0f) // o som do Gemini nunca toca: a música continua sozinha
            mp.setOnPreparedListener { if (!done) { it.start(); listener.onStarted() } }
            mp.setOnCompletionListener { finish() }
            mp.setOnErrorListener { _, _, _ -> finish(); true }
            player = mp
            mp.prepareAsync()
        } catch (e: Throwable) {
            finish()
        }
    }

    /** Para o vídeo e avisa quem chamou (que tira a view da tela). */
    fun finish() {
        if (done) return
        done = true
        try { player?.release() } catch (_: Throwable) { }
        player = null
        val s = st; val sf = surface
        st = null; surface = null
        queueEvent {
            try { sf?.release() } catch (_: Throwable) { }
            try { s?.release() } catch (_: Throwable) { }
        }
        listener.onEnded()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
        return listener.onTap(event.rawX, event.rawY)
    }

    // ------------------------------------------------------------ shaders

    private fun program(vs: String, fs: String): Int {
        fun sh(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(s))
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, sh(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, sh(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        private const val VS = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            uniform mat4 uTex;
            varying vec2 vC;
            varying vec2 vA;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vC = (uTex * vec4(aUv.x, 0.5 + 0.5 * aUv.y, 0.0, 1.0)).xy;
                vA = (uTex * vec4(aUv.x, 0.5 * aUv.y, 0.0, 1.0)).xy;
            }
        """
        private const val FS = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uS;
            varying vec2 vC;
            varying vec2 vA;
            void main() {
                vec3 c = texture2D(uS, vC).rgb;
                float a = clamp((texture2D(uS, vA).g - 0.04) / 0.92, 0.0, 1.0);
                gl_FragColor = vec4(min(c, vec3(a)), a);
            }
        """
    }
}
