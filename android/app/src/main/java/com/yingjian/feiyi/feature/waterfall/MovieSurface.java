package com.yingjian.feiyi.feature.waterfall;

import android.graphics.Bitmap;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.EGLExt;
import android.opengl.GLUtils;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/** Upload a reusable Canvas bitmap to the AVC input surface with a deterministic timestamp.
 *  Everything, including this EGL context, belongs to the export thread. */
final class MovieSurface implements AutoCloseable {
    private static final int EGL_RECORDABLE_ANDROID=0x3142;
    private final Surface input;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface window=EGL_NO_SURFACE;
    private final FloatBuffer vertices=ByteBuffer.allocateDirect(8*4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();

    MovieSurface(Surface input) { this.input=input; }

    void prepare(int width,int height) throws IOException {
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        check(display!=EGL_NO_DISPLAY && eglInitialize(display,new int[2],0,new int[2],0));
        int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,
                EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
                EGL_RECORDABLE_ANDROID,1,EGL_NONE};
        EGLConfig[] configs=new EGLConfig[1];
        int[] count=new int[1];
        check(eglChooseConfig(display,attrs,0,configs,0,1,count,0) && count[0]>0);
        context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,
                new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        check(context!=EGL_NO_CONTEXT);
        window=eglCreateWindowSurface(display,configs[0],input,new int[]{EGL_NONE},0);
        check(window!=EGL_NO_SURFACE && eglMakeCurrent(display,window,window,context));
        int program=glCreateProgram();
        attach(program,GL_VERTEX_SHADER,
                "attribute vec2 p; varying vec2 uv; void main(){ gl_Position=vec4(p,0.,1.);"
                +" uv=p*vec2(0.5,-0.5)+0.5; }");
        attach(program,GL_FRAGMENT_SHADER,
                "precision mediump float; varying vec2 uv; uniform sampler2D img;"
                +" void main(){ gl_FragColor=texture2D(img,uv); }");
        glBindAttribLocation(program,0,"p");
        glLinkProgram(program);
        int[] status=new int[1];
        glGetProgramiv(program,GL_LINK_STATUS,status,0);
        if (status[0]==0) throw new IOException(glGetProgramInfoLog(program));
        glUseProgram(program);
        vertices.put(new float[]{-1,-1,1,-1,-1,1,1,1}).position(0);
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,vertices);
        glEnableVertexAttribArray(0);
        glViewport(0,0,width,height);
        glGenTextures(1,status,0);
        glBindTexture(GL_TEXTURE_2D,status[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
        check(glGetError()==GL_NO_ERROR);
    }

    private static void attach(int program,int type,String src) throws IOException {
        int shader=glCreateShader(type);
        glShaderSource(shader,src);
        glCompileShader(shader);
        int[] ok=new int[1];
        glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0);
        if (ok[0]==0) throw new IOException(glGetShaderInfoLog(shader));
        glAttachShader(program,shader);
        glDeleteShader(shader);
    }

    void upload(Bitmap image) {
        GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,image);
    }

    void submit(long timeUs) throws IOException {
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        check(glGetError()==GL_NO_ERROR && EGLExt.eglPresentationTimeANDROID(display,window,timeUs*1000)
                && eglSwapBuffers(display,window));
    }

    private static void check(boolean ok) throws IOException {
        if (!ok) throw new IOException("Encoder surface failed, EGL "+Integer.toHexString(eglGetError()));
    }

    @Override public void close() {
        if (display!=EGL_NO_DISPLAY) {
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if (window!=EGL_NO_SURFACE) eglDestroySurface(display,window);
            if (context!=EGL_NO_CONTEXT) eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
        input.release();
    }
}
