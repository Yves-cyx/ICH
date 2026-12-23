package com.yingjian.feiyi.feature.viewer;

import android.opengl.GLES30;

/** One screen-space pass behind the scan. Render only when a camera frame is requested. */
final class HallLight {
    private static final String VERTEX = """
            #version 300 es
            out mediump vec2 uv;
            void main() {
                uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                gl_Position = vec4(2.0 * uv - 1.0, 0., 1.);
            }
            """;
    private static final String FRAGMENT = """
            #version 300 es
            precision mediump float;
            in vec2 uv;
            uniform vec3 base;
            uniform vec3 hue;
            uniform vec2 shift;
            out vec4 color;
            void main() {
                vec2 p = uv - vec2(.5 + shift.x,.53);
                p.x *= shift.y;
                float wash = exp(-dot(p,p)*6.);
                float halo = length(p);
                float arch = (1.-smoothstep(.001,.003,abs(halo-.385))) * .12
                           + (1.-smoothstep(.001,.002,abs(halo-.398))) * .055;
                float light = (p.x + .16 + p.y*.32) / (.18 + .31*(1.-uv.y));
                float beam = exp(-2.8*light*light)*uv.y;
                float fade = smoothstep(.015,.25,uv.y) * (1.-smoothstep(.93,1.,uv.y));
                color = vec4(base + hue*(.51*wash + .47*beam + arch)*fade,1.);
            }
            """;
    private final int id = ScanRenderer.link(VERTEX,FRAGMENT);
    private final int base = GLES30.glGetUniformLocation(id,"base");
    private final int hue = GLES30.glGetUniformLocation(id,"hue");
    private final int shift = GLES30.glGetUniformLocation(id,"shift");

    void draw(Exhibit item,float yaw,float aspect) {
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(id);
        switch (item) {
            case PORCELAIN -> palette(0x0b131b,0x3d7296);
            case PUPPET -> palette(0x171216,0xb16a37);
            case LACQUER -> palette(0x17100f,0x9d4130);
            case GUQIN -> palette(0x0b1514,0x377764);
            case ENAMEL -> palette(0x0b131b,0x317582);
        }
        GLES30.glUniform2f(shift,.055f*(float)Math.sin(yaw),aspect);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES,0,3);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }

    private void palette(int a,int b) {
        rgb(base,a);
        rgb(hue,b);
    }

    private void rgb(int location,int rgb) {
        GLES30.glUniform3f(location,(rgb>>16)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f);
    }
}
