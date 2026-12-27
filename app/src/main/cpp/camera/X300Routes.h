#pragma once

#include <algorithm>
#include <array>
#include <utility>
#include <cmath>
#include <string>
#include <vector>
#include "geometry/RawGeometry.h"

namespace rawrcam::camera {
struct X300Candidate {
    std::string id, parent;
    double equivalentMm;
    bool enumerated;
    std::vector<geometry::RawStreamOption> streams;
};

struct X300Route {
    std::string label, camera, physical;
    geometry::RawStreamOption raw;
};

// Global X300 only. Never infer a Pro camera ID, proprietary mode or unadvertised size.
// Prefer direct enumerated cameras, then physical streams on a public parent,
// then vendor IDs. Use focal length instead of the order returned by the HAL.
inline std::vector<X300Route> x300Routes(const std::vector<X300Candidate>& input) {
    std::vector<X300Route> result;
    for (const auto& [label, focal] : std::array<std::pair<const char*, double>, 3>{
             {{"1x", 23.0}, {"UW", 15.0}, {"3x", 70.0}}}) {
        double best = 1e9;
        for (const auto& lens : input) {
            const double mm = lens.equivalentMm;
            if (!std::isfinite(mm) || mm <= 0 || lens.id.empty()) continue;
            if ((mm < 19 ? 15.0 : mm < 44 ? 23.0 : 70.0) != focal) continue;
            const auto stream = geometry::negotiateRawStream(lens.streams, {});
            if (!stream) continue;
            const double score = (lens.enumerated ? (lens.parent.empty() ? 0 : 1) : 2)
                                 + std::min(0.99, std::abs(mm / focal - 1.0));
            if (score >= best) continue;
            if (best < 1e9) result.pop_back();
            best = score;
            result.push_back({label, lens.parent.empty() ? lens.id : lens.parent,
                              lens.parent.empty() ? "" : lens.id, *stream});
        }
    }
    return result;
}
}  // namespace rawrcam::camera
