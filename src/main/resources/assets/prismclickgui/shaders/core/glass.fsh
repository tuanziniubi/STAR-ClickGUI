#version 150
uniform sampler2D Sampler0;
uniform vec2 Step;
uniform vec2 Size;
uniform vec4 Shape;
uniform vec4 Params;
in vec2 uv;
out vec4 fragColor;
float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}
void main() {
    if (Params.x < 0.5) {
        vec3 color = texture(Sampler0, uv).rgb * 0.227027;
        color += (texture(Sampler0, uv + Step * 1.384615).rgb + texture(Sampler0, uv - Step * 1.384615).rgb) * 0.316216;
        color += (texture(Sampler0, uv + Step * 3.230769).rgb + texture(Sampler0, uv - Step * 3.230769).rgb) * 0.070270;
        fragColor = vec4(color, 1.0);
        return;
    }
    float d = roundedBox(uv * Size - Shape.xy, Shape.zw, Params.y);
    if (Params.x < 1.5) {
        fragColor = vec4(texture(Sampler0, uv).rgb, (1.0 - smoothstep(-0.65, 0.65, d)) * Params.z);
    } else {
        float edge = max(d, 0.0) / max(1.0, Params.w);
        fragColor = vec4(0.0, 0.0, 0.0, exp(-0.5 * edge * edge) * (1.0 - smoothstep(2.2, 3.0, edge)) * smoothstep(-max(1.0, Params.w), 1.0, d) * Params.z);
    }
}
