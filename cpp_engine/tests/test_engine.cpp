#include "topgames_c_api.h"

#include <cassert>
#include <cmath>
#include <iostream>
#include <vector>

int main() {
    // 1. Verify 120Hz Rigid-Body Elastic Collision & Pocket Capture
    TgPhysicsWorld* world = tg_physics_create(0.08f, 0.92f, 0.06f, 0.94f, 0.60f);
    assert(world != nullptr);
    tg_physics_set_params(world, 0.996f, 0.85f, 0.96f);
    tg_physics_add_pocket(world, 0.50f, 0.08f, 0.068f);

    // Cue ball (0) strikes object ball (1) straight toward top pocket
    tg_physics_add_body(world, 0, 0.50f, 0.65f, 0.04f, 1.0f);
    tg_physics_add_body(world, 1, 0.50f, 0.35f, 0.04f, 1.0f);
    tg_physics_apply_impulse(world, 0, 0.0f, -0.042f, 0.0f);

    int total_collisions = 0;
    int total_pockets = 0;
    for (int frame = 0; frame < 90; ++frame) {
        TgStepEvents ev = tg_physics_step_120hz(world, 4);
        total_collisions += ev.ball_collisions;
        total_pockets += ev.pockets_sunk;
    }
    assert(total_collisions >= 1);
    assert(total_pockets >= 1);

    TgRigidBody b1{};
    assert(tg_physics_get_body(world, 1, &b1) == 1);
    assert(b1.pocketed == 1);
    tg_physics_destroy(world);

    // 2. Verify Real-Time Audio Mixer -6dB Ducking & Pitch Resampling
    TgAudioMixer* mixer = tg_mixer_create(22050);
    assert(mixer != nullptr);

    std::vector<int16_t> music(22050, 10000);
    std::vector<int16_t> clack(2205, 22000);
    tg_mixer_set_music(mixer, music.data(), static_cast<int32_t>(music.size()), 0.30f);

    std::vector<int16_t> out(1024, 0);
    tg_mixer_render(mixer, out.data(), static_cast<int32_t>(out.size()));
    assert(tg_mixer_current_music_duck_gain(mixer) > 0.95f);

    // Fire phenolic clack with +5% pitch shift -> music must duck toward ~0.50 (-6dB)
    tg_mixer_play_foley(mixer, clack.data(), static_cast<int32_t>(clack.size()), 0.90f, 1.05f);
    tg_mixer_render(mixer, out.data(), static_cast<int32_t>(out.size()));
    const float ducked = tg_mixer_current_music_duck_gain(mixer);
    assert(ducked < 0.62f && ducked > 0.45f);

    // After foley ends, music gain recovers smoothly back toward 1.0
    for (int i = 0; i < 16; ++i) {
        tg_mixer_render(mixer, out.data(), static_cast<int32_t>(out.size()));
    }
    assert(tg_mixer_current_music_duck_gain(mixer) > 0.90f);
    tg_mixer_destroy(mixer);

    std::cout << "C++17 topgames_native engine tests PASSED! (collisions=" << total_collisions
              << ", pockets=" << total_pockets << ", duckedGain=" << ducked << ")" << std::endl;
    return 0;
}
