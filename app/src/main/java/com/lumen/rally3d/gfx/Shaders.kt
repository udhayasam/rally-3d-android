package com.lumen.rally3d.gfx

import android.opengl.GLES20

class LitFogShader {
    val programId: Int

    val uMvpMatrix: Int
    val uModelMatrix: Int
    val uCameraPos: Int
    val uSunDir: Int
    val uAmbientColor: Int
    val uFogColor: Int
    val uFogNear: Int
    val uFogFar: Int
    val uHeadlightPos: Int
    val uHeadlightDir: Int
    val uHeadlightStrength: Int
    val uTintColor: Int
    val uTexture: Int

    val aPosition: Int
    val aNormal: Int
    val aTexCoord: Int
    val aColor: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(programId)
            GLES20.glDeleteProgram(programId)
            throw RuntimeException("Shader link error: $log")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        uMvpMatrix = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uSunDir = GLES20.glGetUniformLocation(programId, "uSunDir")
        uAmbientColor = GLES20.glGetUniformLocation(programId, "uAmbientColor")
        uFogColor = GLES20.glGetUniformLocation(programId, "uFogColor")
        uFogNear = GLES20.glGetUniformLocation(programId, "uFogNear")
        uFogFar = GLES20.glGetUniformLocation(programId, "uFogFar")
        uHeadlightPos = GLES20.glGetUniformLocation(programId, "uHeadlightPos")
        uHeadlightDir = GLES20.glGetUniformLocation(programId, "uHeadlightDir")
        uHeadlightStrength = GLES20.glGetUniformLocation(programId, "uHeadlightStrength")
        uTintColor = GLES20.glGetUniformLocation(programId, "uTintColor")
        uTexture = GLES20.glGetUniformLocation(programId, "uTexture")

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
        aColor = GLES20.glGetAttribLocation(programId, "aColor")
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            attribute vec4 aColor;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;
            varying vec4 vColor;

            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
                vTexCoord = aTexCoord;
                vColor = aColor;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform vec3 uCameraPos;
            uniform vec3 uSunDir;
            uniform vec3 uAmbientColor;
            uniform vec3 uFogColor;
            uniform float uFogNear;
            uniform float uFogFar;
            uniform vec3 uHeadlightPos;
            uniform vec3 uHeadlightDir;
            uniform float uHeadlightStrength;
            uniform vec4 uTintColor;
            uniform sampler2D uTexture;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;
            varying vec4 vColor;

            void main() {
                vec4 tex = texture2D(uTexture, vTexCoord);
                if (tex.a < 0.45) {
                    discard;
                }

                vec3 n = normalize(vWorldNormal);
                float sunDiff = max(dot(n, normalize(uSunDir)), 0.0);
                vec3 lighting = uAmbientColor + vec3(0.65, 0.63, 0.58) * sunDiff;

                if (uHeadlightStrength > 0.01) {
                    vec3 toFrag = vWorldPos - uHeadlightPos;
                    float hDist = length(toFrag);
                    vec3 dir = toFrag / max(hDist, 0.001);
                    float spot = smoothstep(0.62, 0.94, dot(dir, normalize(uHeadlightDir)));
                    float atten = clamp(1.0 - hDist / 58.0, 0.0, 1.0);
                    lighting += vec3(1.15, 1.08, 0.85) * spot * atten * atten * uHeadlightStrength;
                }

                vec3 baseColor = tex.rgb * vColor.rgb * uTintColor.rgb;
                vec3 litColor = baseColor * lighting;

                float camDist = length(vWorldPos - uCameraPos);
                float fogFactor = clamp((camDist - uFogNear) / max(0.001, uFogFar - uFogNear), 0.0, 1.0);
                vec3 finalColor = mix(litColor, uFogColor, fogFactor);

                gl_FragColor = vec4(finalColor, tex.a * vColor.a * uTintColor.a);
            }
        """

        fun compileShader(type: Int, code: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                val log = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw RuntimeException("Shader compile error: $log")
            }
            return shader
        }
    }
}

class SkyShader {
    val programId: Int
    val aPosition: Int
    val aColor: Int

    init {
        val vs = LitFogShader.compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = LitFogShader.compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glLinkProgram(programId)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aColor = GLES20.glGetAttribLocation(programId, "aColor")
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec4 aColor;
            varying vec4 vColor;
            void main() {
                vColor = aColor;
                gl_Position = vec4(aPosition, 0.999, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """
    }
}
