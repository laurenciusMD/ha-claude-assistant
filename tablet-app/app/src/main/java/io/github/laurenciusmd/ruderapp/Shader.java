package io.github.laurenciusmd.ruderapp;

import android.opengl.GLES30;

/** Grafikprogramme. Licht und Dunst stehen in SONNE und dunst(), damit alles zusammenpasst. */
final class Shader {
    private static final String KOPF = """
        #version 300 es
        precision highp float;
        const vec3 SONNE = vec3(0.4785, 0.1566, 0.8640);
        const float NEBEL = 0.0000024;
        vec3 dunst(vec3 r) {
          float s = max(dot(normalize(vec3(r.x, 0.0, r.z)), normalize(vec3(SONNE.x, 0.0, SONNE.z))), 0.0);
          return mix(vec3(0.36, 0.38, 0.52), vec3(0.98, 0.64, 0.42), s * s * s);
        }
        """;

    static final String FEST_V = """
        layout(location=0) in vec3 ort; layout(location=1) in vec3 normale; layout(location=2) in vec3 farbe;
        uniform mat4 uSicht, uLage; uniform vec3 uAuge, uFarbe; uniform float uSpiegel, uDunst;
        out vec3 vFarbe; out float vHoehe;
        void main() {
          vec4 p = uLage * vec4(ort, 1.0);
          vec3 n = normalize(mat3(uLage) * normale);
          vec3 r = p.xyz - uAuge; float weit = length(r); r /= weit;
          vec3 f = farbe * uFarbe;
          vec3 licht = mix(vec3(0.20, 0.22, 0.26), vec3(0.50, 0.55, 0.72), n.y * 0.5 + 0.5);
          licht += vec3(1.25, 0.82, 0.50) * max(dot(n, SONNE), 0.0);
          float rand = pow(1.0 - abs(dot(n, r)), 3.0) * max(dot(r, SONNE), 0.0);
          f = f * licht + vec3(1.0, 0.62, 0.34) * rand * 0.35;
          float nebel = 1.0 - exp(-weit * weit * NEBEL * uDunst);
          vFarbe = mix(f, dunst(r), nebel);
          vHoehe = p.y;
          p.y *= uSpiegel;
          gl_Position = uSicht * p;
        }
        """;
    static final String FEST_F = """
        in vec3 vFarbe; in float vHoehe; out vec4 aus;
        void main() {
        #ifdef SPIEGEL
          if (vHoehe < 0.0) discard;
        #endif
          aus = vec4(vFarbe, 1.0);
        }
        """;

    static final String HIMMEL_V = """
        layout(location=0) in vec2 ort;
        uniform mat4 uZurueck; uniform float uSpiegel;
        out vec3 vRichtung;
        void main() {
          vec4 a = uZurueck * vec4(ort, 0.0, 1.0), b = uZurueck * vec4(ort, 1.0, 1.0);
          vRichtung = b.xyz / b.w - a.xyz / a.w;
          vRichtung.y *= uSpiegel;
          gl_Position = vec4(ort, 1.0, 1.0);
        }
        """;
    static final String HIMMEL_F = """
        in vec3 vRichtung; out vec4 aus;
        uniform sampler2D uBerge, uWellen; uniform float uZeit;
        void main() {
          vec3 r = normalize(vRichtung);
          float h = max(r.y, 0.0), s = max(dot(r, SONNE), 0.0);
          vec3 f = mix(dunst(r), vec3(0.42, 0.42, 0.60), smoothstep(0.0, 0.20, h));
          f = mix(f, vec3(0.10, 0.16, 0.34), smoothstep(0.12, 0.60, h));
          vec2 w = r.xz / (h + 0.12);
          float wolke = texture(uWellen, w * vec2(0.055, 0.16) + uZeit * 0.0006).b * 0.65
                      + texture(uWellen, w * vec2(0.13, 0.37) - uZeit * 0.0009).b * 0.35;
          wolke = smoothstep(0.50, 0.74, wolke) * smoothstep(0.03, 0.16, h);
          f = mix(f, mix(vec3(0.55, 0.45, 0.58), vec3(1.0, 0.70, 0.50), s * s), wolke * 0.6);
          float s2 = s * s, s8 = s2 * s2 * s2 * s2;
          f += vec3(1.0, 0.55, 0.25) * s8 * 0.28 + vec3(1.0, 0.75, 0.45) * pow(s, 90.0) * 0.45;
          f = mix(f, max(f, vec3(1.0, 0.93, 0.76)), smoothstep(0.99930, 0.99955, s));
          vec3 b = texture(uBerge, vec2(atan(r.x, r.z) * 0.1591549, 0.5)).rgb;
          float k = fwidth(r.y) * 1.2;
          f = mix(f, mix(dunst(r), vec3(0.36, 0.36, 0.54), 0.55), smoothstep(k, -k, r.y - b.r * 0.022));
          f = mix(f, mix(dunst(r), vec3(0.22, 0.27, 0.40), 0.68), smoothstep(k, -k, r.y - b.g * 0.016));
          f = mix(f, mix(dunst(r), vec3(0.13, 0.21, 0.27), 0.72), smoothstep(k, -k, r.y - b.b * 0.011));
          f += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5) - 0.5) / 200.0;
          aus = vec4(f, 1.0);
        }
        """;

    static final String WASSER_V = """
        layout(location=0) in vec2 ort;
        uniform mat4 uSicht; uniform vec4 uKachel1, uKachel2; uniform vec3 uAuge;
        out vec3 vOrt; out vec2 vA, vB;
        void main() {
          vec3 p = vec3(ort.x + uAuge.x, 0.0, ort.y + uAuge.z);
          vOrt = p;
          vA = p.xz * uKachel1.zw + uKachel1.xy;
          vB = p.xz * uKachel2.zw + uKachel2.xy;
          gl_Position = uSicht * vec4(p, 1.0);
        }
        """;
    static final String WASSER_F = """
        in vec3 vOrt; in vec2 vA, vB; out vec4 aus;
        uniform vec3 uAuge; uniform vec2 uGroesse; uniform sampler2D uSpiegelbild, uWellen;
        void main() {
          vec3 r = vOrt - uAuge; float weit = length(r); r /= weit;
          vec2 n = (texture(uWellen, vA).rg + texture(uWellen, vB).rg - 1.0);
          float ruhig = 1.0 / (1.0 + weit * 0.018);
          n *= 0.34 * ruhig;
          vec2 uv = gl_FragCoord.xy / uGroesse + vec2(n.x * 0.16, n.y * 0.30);
          vec3 bild = texture(uSpiegelbild, clamp(uv, 0.002, 0.998)).rgb;
          float flach = 1.0 - clamp(-r.y + n.y * 0.55, 0.0, 1.0);
          float f2 = flach * flach;
          float spiegelung = 0.05 + 0.90 * f2 * f2;
          vec3 tief = mix(vec3(0.025, 0.085, 0.115), vec3(0.06, 0.17, 0.19), clamp(0.5 + n.x * 2.0, 0.0, 1.0));
          vec3 f = mix(tief, bild, spiegelung);
          vec3 oben = normalize(vec3(n.x, 1.0, n.y));
          float glanz = max(dot(reflect(r, oben), SONNE), 0.0);
          f += vec3(1.0, 0.70, 0.40) * pow(glanz, 220.0) * 0.9;
          f = mix(f, dunst(r), 1.0 - exp(-weit * weit * NEBEL));
          aus = vec4(f, 1.0);
        }
        """;

    static final String SPUR_V = """
        layout(location=0) in vec2 ort;
        uniform mat4 uSicht, uLage; uniform vec4 uMass;
        out vec2 vOrt;
        void main() {
          vOrt = ort;
          vec4 p = uLage * vec4(uMass.x + ort.x * uMass.z, 0.012, uMass.y + ort.y * uMass.w, 1.0);
          gl_Position = uSicht * p;
        }
        """;
    /** Kielwasser: x quer, y von 0 am Heck bis -1 am Ende. */
    static final String KIEL_F = """
        in vec2 vOrt; out vec4 aus; uniform float uStaerke, uVersatz; uniform sampler2D uWellen;
        void main() {
          float d = (1.0 - vOrt.y) * 7.0, x = abs(vOrt.x) * 5.0;
          float n = texture(uWellen, vec2(vOrt.x * 1.3, vOrt.y * 1.8 + uVersatz)).b;
          float b = 0.10 + d * 0.035;
          float rand = exp(-pow((x - 0.18 - d * 0.23) / b, 2.0));
          float zwei = exp(-pow((x - 0.10 - d * 0.13) / b, 2.0)) * 0.5;
          float mitte = exp(-x * x * 9.0) * exp(-d * 0.45);
          float a = (rand + zwei + mitte) * exp(-d * 0.17) * smoothstep(0.25, 0.75, n) * smoothstep(0.0, 0.8, d);
          aus = vec4(0.86, 0.84, 0.86, a * uStaerke * 0.55 * smoothstep(1.0, 0.75, abs(vOrt.x)));
        }
        """;
    /** Wirbel, den ein Ruderblatt zurücklässt. uStaerke ist sein Alter von 0 bis 1. */
    static final String WIRBEL_F = """
        in vec2 vOrt; out vec4 aus; uniform float uStaerke, uVersatz; uniform sampler2D uWellen;
        void main() {
          float r = length(vOrt);
          float ring = exp(-pow((r - 0.72) * 9.0, 2.0)) + 0.6 * exp(-pow((r - 0.42) * 10.0, 2.0));
          float schaum = smoothstep(0.45, 0.75, texture(uWellen, vOrt * 0.25 + uVersatz).b) * exp(-r * r * 5.0) * (1.0 - uStaerke);
          float a = (ring * 0.45 + schaum) * (1.0 - uStaerke) * smoothstep(0.0, 0.06, uStaerke);
          aus = vec4(0.88, 0.86, 0.88, a * 0.7);
        }
        """;

    private Shader() {}

    static int programm(String zusatz, String ecken, String punkte) {
        int p = GLES30.glCreateProgram();
        GLES30.glAttachShader(p, teil(GLES30.GL_VERTEX_SHADER, KOPF + zusatz + ecken));
        GLES30.glAttachShader(p, teil(GLES30.GL_FRAGMENT_SHADER, KOPF + zusatz + punkte));
        GLES30.glLinkProgram(p);
        int[] ok = new int[1];
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException(GLES30.glGetProgramInfoLog(p));
        return p;
    }

    private static int teil(int art, String text) {
        int s = GLES30.glCreateShader(art);
        GLES30.glShaderSource(s, text);
        GLES30.glCompileShader(s);
        int[] ok = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException(GLES30.glGetShaderInfoLog(s));
        return s;
    }
}
