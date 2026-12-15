extends Node3D
class_name StudioJuiceController
## Pocket Arcade / Top Offline Games — Godot 4 7-Layer Real-Game-Feel Controller
## Mirrors our Kotlin Multiplatform Compose + AGSL StudioJuiceEngine.kt 1:1.

@export var tabletop_tilt_degrees: float = 20.0
@export var lift_scale: float = 1.08
@export var lift_z_height: float = 0.28
@export var max_velocity_tilt_deg: float = 8.0
@export var hit_stop_sec: float = 0.04
@export var default_shake_px: float = 4.5

@onready var camera_rig: Camera3D = $TabletopCamera
var _shake_amp: float = 0.0
var _base_cam_pos: Vector3 = Vector3.ZERO

func _ready() -> void:
	# Layer 5: 120Hz High-Refresh-Rate Unlock
	Engine.max_fps = 120
	DisplayServer.window_set_vsync_mode(DisplayServer.VSYNC_ADAPTIVE)
	if camera_rig:
		_base_cam_pos = camera_rig.position
		camera_rig.rotation_degrees.x = -90.0 + tabletop_tilt_degrees

func _process(delta: float) -> void:
	if _shake_amp > 0.02 and camera_rig:
		var jitter := Vector3(
			randf_range(-1.0, 1.0),
			randf_range(-1.0, 1.0),
			0.0
		) * (_shake_amp * 0.008)
		camera_rig.position = _base_cam_pos + jitter
		_shake_amp = lerpf(_shake_amp, 0.0, clampf(delta * 18.0, 0.0, 1.0))
	elif camera_rig and _shake_amp > 0.0:
		camera_rig.position = _base_cam_pos
		_shake_amp = 0.0

## Layer 1: Touch-Down Lift (1.08x scale + Z height + 10ms haptic tick)
func on_piece_touch_down(piece: Node3D) -> void:
	Input.vibrate_handheld(10)
	var tw := create_tween().set_parallel(true)
	tw.tween_property(piece, "scale", Vector3.ONE * lift_scale, 0.09).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
	tw.tween_property(piece, "position:y", lift_z_height, 0.09).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)

## Layer 1b: Velocity-coupled drag tilt (±8 deg)
func on_piece_drag(piece: Node3D, screen_velocity: Vector2) -> void:
	var tilt_z := clampf(-screen_velocity.x * 0.012, -max_velocity_tilt_deg, max_velocity_tilt_deg)
	var tilt_x := clampf(screen_velocity.y * 0.010, -max_velocity_tilt_deg, max_velocity_tilt_deg)
	piece.rotation_degrees.z = lerpf(piece.rotation_degrees.z, tilt_z, 0.28)
	piece.rotation_degrees.x = lerpf(piece.rotation_degrees.x, tilt_x, 0.28)

## Layer 1c: Magnetic snap release with easeOutBack overshoot spring + thud haptic
func on_piece_release_snap(piece: Node3D, target_world_pos: Vector3) -> void:
	Input.vibrate_handheld(22)
	var tw := create_tween().set_parallel(true)
	tw.tween_property(piece, "position", target_world_pos, 0.22).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(piece, "scale", Vector3.ONE, 0.21).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(piece, "rotation_degrees", Vector3.ZERO, 0.20).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)

## Layer 3: 40ms Hit-Stop + Decaying Micro Screen-Shake
func trigger_impact(shake_px: float = default_shake_px, freeze_sec: float = hit_stop_sec) -> void:
	_shake_amp = shake_px
	Input.vibrate_handheld(28)
	if freeze_sec > 0.0:
		Engine.time_scale = 0.04
		await get_tree().create_timer(freeze_sec, true, false, true).timeout
		Engine.time_scale = 1.0
