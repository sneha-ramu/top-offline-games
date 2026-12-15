#include "topgames_c_api.h"

#include <algorithm>
#include <cmath>
#include <vector>

namespace {

constexpr int32_t kMaxFoleyVoices = 12;

struct FoleyVoice {
    std::vector<int16_t> samples;
    double cursor = 0.0;
    double pitch_ratio = 1.0;
    float volume = 1.0f;
    bool active = false;
};

} // namespace

struct TgAudioMixer {
    int32_t sample_rate = 22050;
    std::vector<int16_t> music_stem;
    size_t music_cursor = 0;
    float music_volume = 0.24f;
    float duck_gain = 1.0f; // Smoothly ducks to 0.501f (-6dB) whenever foley plays
    FoleyVoice voices[kMaxFoleyVoices];
};

extern "C" {

TgAudioMixer* tg_mixer_create(int32_t sample_rate) {
    auto* m = new TgAudioMixer();
    m->sample_rate = (sample_rate > 8000) ? sample_rate : 22050;
    return m;
}

void tg_mixer_destroy(TgAudioMixer* mixer) {
    delete mixer;
}

void tg_mixer_set_music(TgAudioMixer* mixer, const int16_t* pcm, int32_t sample_count, float volume) {
    if (!mixer) return;
    mixer->music_volume = std::clamp(volume, 0.0f, 1.0f);
    mixer->music_cursor = 0;
    if (!pcm || sample_count <= 0) {
        mixer->music_stem.clear();
        return;
    }
    mixer->music_stem.assign(pcm, pcm + sample_count);
}

void tg_mixer_play_foley(TgAudioMixer* mixer, const int16_t* pcm, int32_t sample_count, float volume, float pitch_ratio) {
    if (!mixer || !pcm || sample_count <= 0) return;

    int32_t slot = -1;
    for (int32_t i = 0; i < kMaxFoleyVoices; ++i) {
        if (!mixer->voices[i].active) {
            slot = i;
            break;
        }
    }
    if (slot < 0) slot = 0;

    auto& v = mixer->voices[slot];
    v.samples.assign(pcm, pcm + sample_count);
    v.cursor = 0.0;
    v.pitch_ratio = std::clamp(static_cast<double>(pitch_ratio), 0.75, 1.35);
    v.volume = std::clamp(volume, 0.0f, 1.5f);
    v.active = true;
}

void tg_mixer_render(TgAudioMixer* mixer, int16_t* out_pcm, int32_t frame_count) {
    if (!mixer || !out_pcm || frame_count <= 0) return;

    constexpr float kDuckTarget = 0.501187f; // Exact -6.0 dB music ducking under foley
    const float attack_coeff = 1.0f - std::exp(-1.0f / (mixer->sample_rate * 0.008f));
    const float release_coeff = 1.0f - std::exp(-1.0f / (mixer->sample_rate * 0.220f));

    for (int32_t f = 0; f < frame_count; ++f) {
        bool any_foley_active = false;
        float foley_mix = 0.0f;

        for (int32_t i = 0; i < kMaxFoleyVoices; ++i) {
            auto& v = mixer->voices[i];
            if (!v.active) continue;
            const size_t idx0 = static_cast<size_t>(v.cursor);
            if (idx0 + 1 >= v.samples.size()) {
                v.active = false;
                continue;
            }
            any_foley_active = true;
            const float frac = static_cast<float>(v.cursor - static_cast<double>(idx0));
            const float s0 = static_cast<float>(v.samples[idx0]) / 32768.0f;
            const float s1 = static_cast<float>(v.samples[idx0 + 1]) / 32768.0f;
            foley_mix += (s0 + (s1 - s0) * frac) * v.volume;
            v.cursor += v.pitch_ratio;
        }

        const float target_duck = any_foley_active ? kDuckTarget : 1.0f;
        const float coeff = any_foley_active ? attack_coeff : release_coeff;
        mixer->duck_gain += (target_duck - mixer->duck_gain) * coeff;

        float music_sample = 0.0f;
        if (!mixer->music_stem.empty()) {
            music_sample = (static_cast<float>(mixer->music_stem[mixer->music_cursor]) / 32768.0f) *
                mixer->music_volume * mixer->duck_gain;
            mixer->music_cursor = (mixer->music_cursor + 1) % mixer->music_stem.size();
        }

        // Soft studio tanh limiter so simultaneous foley hits never digitally clip
        const float mixed = std::tanh(music_sample + foley_mix);
        out_pcm[f] = static_cast<int16_t>(std::clamp(mixed * 32760.0f, -32767.0f, 32767.0f));
    }
}

float tg_mixer_current_music_duck_gain(const TgAudioMixer* mixer) {
    return mixer ? mixer->duck_gain : 1.0f;
}

} // extern "C"
