shader_type canvas_item;
// Liquid Surface Wave & Meniscus Shader (Water Sort / Alchemy Flasks)
uniform float u_time = 0.0;
uniform float u_amplitude : hint_range(0.0, 0.1) = 0.032;
uniform vec4 u_tint : source_color = vec4(0.22, 0.74, 0.97, 1.0);

void fragment() {
	vec2 uv = UV;
	float wave = sin(uv.x * 12.0 + u_time * 4.2) * u_amplitude
	           + cos(uv.y * 9.0 - u_time * 3.1) * (u_amplitude * 0.55);
	vec4 base = texture(TEXTURE, clamp(uv + vec2(wave * 0.25, wave * 0.18), vec2(0.0), vec2(1.0)));
	float meniscus = smoothstep(0.0, 0.14, 1.0 - abs(uv.y - 0.15 - wave * 1.4));
	COLOR = vec4(base.rgb + u_tint.rgb * (meniscus * 0.24 * base.a), base.a);
}
