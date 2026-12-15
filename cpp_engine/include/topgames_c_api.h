#ifndef TOPGAMES_C_API_H
#define TOPGAMES_C_API_H

#include <stdint.h>

#if defined(_WIN32)
#  define TG_EXPORT __declspec(dllexport)
#else
#  define TG_EXPORT __attribute__((visibility("default")))
#endif

#ifdef __cplusplus
extern "C" {
#endif

typedef struct TgPhysicsWorld TgPhysicsWorld;
typedef struct TgAudioMixer TgAudioMixer;

typedef struct TgRigidBody {
    int32_t id;
    float x;
    float y;
    float vx;
    float vy;
    float spin;
    float radius;
    float mass;
    int32_t pocketed;
} TgRigidBody;

typedef struct TgStepEvents {
    int32_t ball_collisions;
    int32_t cushion_bounces;
    int32_t pockets_sunk;
    float max_impact_speed;
} TgStepEvents;

// ==================== 120Hz RIGID-BODY PHYSICS C API ====================

TG_EXPORT TgPhysicsWorld* tg_physics_create(float min_x, float max_x, float min_y, float max_y, float aspect_xy);
TG_EXPORT void tg_physics_destroy(TgPhysicsWorld* world);
TG_EXPORT void tg_physics_clear(TgPhysicsWorld* world);
TG_EXPORT void tg_physics_set_params(TgPhysicsWorld* world, float friction_per_step, float wall_restitution, float ball_restitution);
TG_EXPORT void tg_physics_add_pocket(TgPhysicsWorld* world, float px, float py, float capture_radius);
TG_EXPORT int32_t tg_physics_add_body(TgPhysicsWorld* world, int32_t id, float x, float y, float radius, float mass);
TG_EXPORT void tg_physics_apply_impulse(TgPhysicsWorld* world, int32_t id, float ivx, float ivy, float spin);
TG_EXPORT TgStepEvents tg_physics_step_120hz(TgPhysicsWorld* world, int32_t substeps);
TG_EXPORT int32_t tg_physics_get_body(const TgPhysicsWorld* world, int32_t index, TgRigidBody* out_body);
TG_EXPORT int32_t tg_physics_body_count(const TgPhysicsWorld* world);

// ==================== REAL-TIME AUDIO MIXER (-6dB DUCKING + PITCH VARIANCE) ====================

TG_EXPORT TgAudioMixer* tg_mixer_create(int32_t sample_rate);
TG_EXPORT void tg_mixer_destroy(TgAudioMixer* mixer);
TG_EXPORT void tg_mixer_set_music(TgAudioMixer* mixer, const int16_t* pcm, int32_t sample_count, float volume);
TG_EXPORT void tg_mixer_play_foley(TgAudioMixer* mixer, const int16_t* pcm, int32_t sample_count, float volume, float pitch_ratio);
TG_EXPORT void tg_mixer_render(TgAudioMixer* mixer, int16_t* out_pcm, int32_t frame_count);
TG_EXPORT float tg_mixer_current_music_duck_gain(const TgAudioMixer* mixer);

#ifdef __cplusplus
}
#endif

#endif // TOPGAMES_C_API_H
