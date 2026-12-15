#include "topgames_c_api.h"

#include <algorithm>
#include <cmath>
#include <vector>

namespace {

struct Pocket {
    float x;
    float y;
    float capture_radius;
};

} // namespace

struct TgPhysicsWorld {
    float min_x = 0.08f;
    float max_x = 0.92f;
    float min_y = 0.06f;
    float max_y = 0.94f;
    float aspect_xy = 0.60f;
    float friction_per_step = 0.995f;
    float wall_restitution = 0.84f;
    float ball_restitution = 0.96f;
    std::vector<TgRigidBody> bodies;
    std::vector<Pocket> pockets;
};

extern "C" {

TgPhysicsWorld* tg_physics_create(float min_x, float max_x, float min_y, float max_y, float aspect_xy) {
    auto* world = new TgPhysicsWorld();
    world->min_x = min_x;
    world->max_x = max_x;
    world->min_y = min_y;
    world->max_y = max_y;
    world->aspect_xy = (aspect_xy > 0.05f) ? aspect_xy : 1.0f;
    world->bodies.reserve(24);
    world->pockets.reserve(8);
    return world;
}

void tg_physics_destroy(TgPhysicsWorld* world) {
    delete world;
}

void tg_physics_clear(TgPhysicsWorld* world) {
    if (!world) return;
    world->bodies.clear();
    world->pockets.clear();
}

void tg_physics_set_params(TgPhysicsWorld* world, float friction_per_step, float wall_restitution, float ball_restitution) {
    if (!world) return;
    world->friction_per_step = std::clamp(friction_per_step, 0.85f, 0.9999f);
    world->wall_restitution = std::clamp(wall_restitution, 0.20f, 1.0f);
    world->ball_restitution = std::clamp(ball_restitution, 0.20f, 1.0f);
}

void tg_physics_add_pocket(TgPhysicsWorld* world, float px, float py, float capture_radius) {
    if (!world) return;
    world->pockets.push_back(Pocket{px, py, capture_radius});
}

int32_t tg_physics_add_body(TgPhysicsWorld* world, int32_t id, float x, float y, float radius, float mass) {
    if (!world) return -1;
    TgRigidBody b{};
    b.id = id;
    b.x = x;
    b.y = y;
    b.vx = 0.0f;
    b.vy = 0.0f;
    b.spin = 0.0f;
    b.radius = radius;
    b.mass = (mass > 0.01f) ? mass : 1.0f;
    b.pocketed = 0;
    world->bodies.push_back(b);
    return static_cast<int32_t>(world->bodies.size() - 1);
}

void tg_physics_apply_impulse(TgPhysicsWorld* world, int32_t id, float ivx, float ivy, float spin) {
    if (!world) return;
    for (auto& b : world->bodies) {
        if (b.id == id && !b.pocketed) {
            b.vx += ivx;
            b.vy += ivy;
            b.spin += spin;
            return;
        }
    }
}

TgStepEvents tg_physics_step_120hz(TgPhysicsWorld* world, int32_t substeps) {
    TgStepEvents events{};
    if (!world || substeps <= 0) return events;

    const float dt_scale = 1.0f / static_cast<float>(substeps);
    const float aspect = world->aspect_xy;

    for (int32_t s = 0; s < substeps; ++s) {
        // 1. Integrate motion, felt friction, English spin curve & pocket capture
        for (auto& b : world->bodies) {
            if (b.pocketed) continue;

            // Subtle side-spin deflection (English)
            const float spin_turn = b.spin * 0.00045f * dt_scale;
            b.vx += -b.vy * spin_turn;
            b.vy += b.vx * spin_turn;
            b.spin *= 0.992f;

            b.x += b.vx * dt_scale;
            b.y += b.vy * dt_scale * aspect;

            const float drag = std::pow(world->friction_per_step, dt_scale);
            b.vx *= drag;
            b.vy *= drag;

            const float spd = std::hypot(b.vx, b.vy);
            if (spd < 0.00035f) {
                b.vx = 0.0f;
                b.vy = 0.0f;
                b.spin = 0.0f;
            }

            // Pocket capture
            for (const auto& pk : world->pockets) {
                const float d = std::hypot(b.x - pk.x, (b.y - pk.y) / aspect);
                if (d < pk.capture_radius) {
                    b.pocketed = 1;
                    b.vx = 0.0f;
                    b.vy = 0.0f;
                    b.spin = 0.0f;
                    events.pockets_sunk++;
                    break;
                }
            }
            if (b.pocketed) continue;

            // Cushion rebounds with restitution
            if (b.x < world->min_x + b.radius) {
                b.x = world->min_x + b.radius;
                b.vx = std::fabs(b.vx) * world->wall_restitution;
                events.cushion_bounces++;
            } else if (b.x > world->max_x - b.radius) {
                b.x = world->max_x - b.radius;
                b.vx = -std::fabs(b.vx) * world->wall_restitution;
                events.cushion_bounces++;
            }

            const float ry = b.radius * aspect;
            if (b.y < world->min_y + ry) {
                b.y = world->min_y + ry;
                b.vy = std::fabs(b.vy) * world->wall_restitution;
                events.cushion_bounces++;
            } else if (b.y > world->max_y - ry) {
                b.y = world->max_y - ry;
                b.vy = -std::fabs(b.vy) * world->wall_restitution;
                events.cushion_bounces++;
            }
        }

        // 2. Pairwise elastic rigid-body circle collisions with mass & momentum conservation
        const size_t n = world->bodies.size();
        for (size_t i = 0; i < n; ++i) {
            auto& a = world->bodies[i];
            if (a.pocketed) continue;
            for (size_t j = i + 1; j < n; ++j) {
                auto& b = world->bodies[j];
                if (b.pocketed) continue;

                const float dx = b.x - a.x;
                const float dy = (b.y - a.y) / aspect;
                const float dist = std::hypot(dx, dy);
                const float min_dist = a.radius + b.radius;

                if (dist < min_dist && dist > 1e-5f) {
                    const float nx = dx / dist;
                    const float ny = dy / dist;
                    const float inv_ma = 1.0f / a.mass;
                    const float inv_mb = 1.0f / b.mass;
                    const float inv_sum = inv_ma + inv_mb;

                    // Positional separation
                    const float overlap = (min_dist - dist) * 1.02f;
                    a.x -= nx * overlap * (inv_ma / inv_sum);
                    a.y -= ny * overlap * (inv_ma / inv_sum) * aspect;
                    b.x += nx * overlap * (inv_mb / inv_sum);
                    b.y += ny * overlap * (inv_mb / inv_sum) * aspect;

                    // Normal relative velocity impulse
                    const float rvx = b.vx - a.vx;
                    const float rvy = b.vy - a.vy;
                    const float vel_along = rvx * nx + rvy * ny;
                    if (vel_along < 0.0f) {
                        const float j_imp = -(1.0f + world->ball_restitution) * vel_along / inv_sum;
                        a.vx -= j_imp * inv_ma * nx;
                        a.vy -= j_imp * inv_ma * ny;
                        b.vx += j_imp * inv_mb * nx;
                        b.vy += j_imp * inv_mb * ny;
                        events.ball_collisions++;
                        events.max_impact_speed = std::max(events.max_impact_speed, std::fabs(vel_along));
                    }
                }
            }
        }
    }

    return events;
}

int32_t tg_physics_get_body(const TgPhysicsWorld* world, int32_t index, TgRigidBody* out_body) {
    if (!world || !out_body || index < 0 || static_cast<size_t>(index) >= world->bodies.size()) {
        return 0;
    }
    *out_body = world->bodies[static_cast<size_t>(index)];
    return 1;
}

int32_t tg_physics_body_count(const TgPhysicsWorld* world) {
    return world ? static_cast<int32_t>(world->bodies.size()) : 0;
}

} // extern "C"
