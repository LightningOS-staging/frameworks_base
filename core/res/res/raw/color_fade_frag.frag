#extension GL_OES_EGL_image_external : require

#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform samplerExternalOES texUnit;
uniform float opacity;
uniform float gamma;
uniform float level;
uniform vec2 size;
uniform int style;
varying vec2 UV;

void main()
{
    if (style == 0) {
        vec4 color = texture2D(texUnit, UV);
        vec3 rgb = pow(color.rgb * opacity, vec3(gamma));
        gl_FragColor = vec4(rgb, 1.0);
        return;
    }

    vec2 pos = gl_FragCoord.xy / size;
    vec2 uv = UV;
    float keep = level;

    if (style == 3) {
        float radius = level * 1.02;
        float distance = length((pos - 0.5) * size) / length(size * 0.5);
        keep = 1.0 - smoothstep(radius - 0.02, radius, distance);
    } else if (style == 4) {
        keep = step(fract(pos.y * 12.0), level);
    } else if (style == 5) {
        keep = step(abs(pos.y - 0.5) * 2.0, level);
    } else if (style == 6) {
        if (level < 1.0) {
            vec2 cells = size / (1.0 + (1.0 - level) * (1.0 - level) * 96.0);
            uv = (floor(UV * cells) + 0.5) / cells;
        }
    } else if (style == 7) {
        vec2 point = (UV - 0.5) * size;
        float near = 1.0 - min(length(point) / length(size * 0.5), 1.0);
        float angle = (1.0 - level) * (1.0 - level) * 6.0 * near;
        point = mat2(cos(angle), sin(angle), -sin(angle), cos(angle)) * point;
        uv = point / max(level, 0.05) / size + 0.5;
        vec2 inside = step(vec2(0.0), uv) * step(uv, vec2(1.0));
        keep = level * inside.x * inside.y;
    } else if (style == 8) {
        vec2 block = floor(gl_FragCoord.xy / 12.0);
        keep = step(fract(sin(dot(block, vec2(12.9898, 78.233))) * 43758.5453), level);
    } else if (style == 9) {
        float edge = level * 1.1;
        keep = 1.0 - smoothstep(edge - 0.1, edge, (pos.x + pos.y) * 0.5);
    } else if (style == 10) {
        vec2 row = vec2(floor(pos.y * 24.0), floor((1.0 - level) * 8.0));
        float noise = fract(sin(dot(row, vec2(12.9898, 78.233))) * 43758.5453);
        uv.x += (noise - 0.5) * (1.0 - level) * 0.25;
        vec2 split = vec2((1.0 - level) * 0.03, 0.0);
        gl_FragColor = vec4(texture2D(texUnit, uv + split).r * keep,
                texture2D(texUnit, uv).g * keep, texture2D(texUnit, uv - split).b * keep, 1.0);
        return;
    }

    gl_FragColor = vec4(texture2D(texUnit, uv).rgb * keep, 1.0);
}
