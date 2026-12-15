extends Node
class_name AdaptiveAudioBus
## Pocket Arcade — Adaptive 8-Stem Cross-Fading Music + Pitch-Randomized/Combo Foley Bus (<15 MB)

const CROSSFADE_SEC := 1.5
const STEM_IDS := [
	"lofi_piano", "velvet_jazz", "wooden_zen", "upbeat_synth",
	"party_beat", "kids_marimba", "rain_vinyl", "victory_fanfare"
]

var _stem_players: Dictionary = {}
var _active_stem: String = ""
var _sfx_cache: Dictionary = {}

func switch_music_stem(stem_id: String) -> void:
	if stem_id == _active_stem or not _stem_players.has(stem_id):
		return
	var tw := create_tween().set_parallel(true)
	if _active_stem != "" and _stem_players.has(_active_stem):
		var old_player: AudioStreamPlayer = _stem_players[_active_stem]
		tw.tween_property(old_player, "volume_db", -42.0, CROSSFADE_SEC)
	var next_player: AudioStreamPlayer = _stem_players[stem_id]
	if not next_player.playing:
		next_player.play()
	next_player.volume_db = -42.0
	tw.tween_property(next_player, "volume_db", -6.0, CROSSFADE_SEC)
	_active_stem = stem_id

## Procedural pitch-randomized (±6%) & combo-escalating (+1 semitone/streak) foley
func play_foley(foley_id: String, combo_streak: int = 0) -> void:
	if not _sfx_cache.has(foley_id):
		return
	var p := AudioStreamPlayer.new()
	add_child(p)
	p.stream = _sfx_cache[foley_id]
	var jitter := randf_range(0.94, 1.06)
	var semitone_boost := pow(2.0, clampi(combo_streak, 0, 14) / 12.0)
	p.pitch_scale = jitter * semitone_boost
	p.volume_db = randf_range(-1.0, 0.8)
	p.finished.connect(p.queue_free)
	p.play()
