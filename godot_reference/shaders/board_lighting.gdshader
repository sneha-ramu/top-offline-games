shader_type canvas_item;
// Board Specular Lighting & Ambient Vignette Shader (Wood / Marble / Emerald Felt)
uniform vec2 u_light_pos = vec2(0.35, 0.25);
uniform float u_intensity : hint_range(0.0, 0.6) = 0.20;

void fragment() {
	vec4 base = texture(TEXTURE, UV);
	float d = distance(UV, u_light_pos);
	float spec = exp(-d * d * 4.2) * u_intensity;
	float vignette = smoothstep(1.05, 0.35, distance(UV, vec2(0.5, 0.5)));
	vec3 lit = base.rgb * (0.90 + 0.10 * vignette) + vec3(spec, spec * 0.96, spec * 0.88);
	COLOR = vec4(lit, base.a);
}
