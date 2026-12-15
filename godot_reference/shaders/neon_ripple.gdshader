shader_type canvas_item;
// Neon Impact Ripple Shader (Air Hockey / Pool / Tank Ricochet / Cube Jump)
uniform vec2 u_origin = vec2(0.5, 0.5);
uniform float u_progress : hint_range(0.0, 1.0) = 0.0;
uniform vec4 u_color : source_color = vec4(0.22, 0.74, 0.97, 1.0);

void fragment() {
	vec4 base = texture(TEXTURE, UV);
	if (u_progress <= 0.001 || u_progress >= 0.999) {
		COLOR = base;
	} else {
		float dist = distance(UV, u_origin);
		float radius = u_progress * 0.85;
		float ring = exp(-pow((dist - radius) * 26.0, 2.0)) * (1.0 - u_progress);
		COLOR = vec4(base.rgb + u_color.rgb * (ring * 0.65), base.a);
	}
}
