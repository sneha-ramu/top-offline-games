shader_type canvas_item;
// Holographic Foil Shimmer Shader (Rare Solitaire / 4P Color Match / Trophy Cards)
uniform float u_time = 0.0;
uniform float u_intensity : hint_range(0.0, 1.0) = 0.34;

void fragment() {
	vec4 base = texture(TEXTURE, UV);
	float diag = (UV.x * 1.45 + UV.y * 0.85) - u_time * 0.55;
	float band = pow(max(0.0, sin(diag * 6.28318)), 6.0);
	vec3 rainbow = 0.55 + 0.45 * cos(6.28318 * (diag + vec3(0.0, 0.33, 0.67)));
	COLOR = vec4(base.rgb + rainbow * (band * u_intensity * base.a), base.a);
}
