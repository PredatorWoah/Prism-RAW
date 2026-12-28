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

// V2515 probe, 2026-12-28. IDs 0 and 6 can alias the main camera but
// do not expose its full-size modes. ID 5 reports a converter focal length.
inline unsigned x300PhotoWidth(const X300Route& r) {
    if (!r.physical.empty() || r.raw.format != geometry::RawPixelFormat::Raw16) return 0;
    if (r.label == "1x" && r.camera == "2" && r.raw.width == 4080 && r.raw.height == 3072) return 8160;
    if (r.label == "3x" && r.camera == "3" && r.raw.width == 4096 && r.raw.height == 3072) return 8192;
    if (r.label == "UW" && r.camera == "4" && r.raw.width == 4080 && r.raw.height == 3060) return 8160;
    return 0;
}

// Prefer the probed direct IDs if present. Otherwise retain metadata discovery.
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
            if (lens.id == "5" && mm > 120) continue;
            if ((mm < 19 ? 15.0 : mm < 44 ? 23.0 : 70.0) != focal) continue;
            const auto stream = geometry::negotiateRawStream(lens.streams, {});
            if (!stream) continue;
            const bool probed = lens.parent.empty() && ((focal == 23 && lens.id == "2") ||
                (focal == 15 && lens.id == "4") || (focal == 70 && lens.id == "3"));
            const double score = (probed ? -1 : lens.enumerated ? (lens.parent.empty() ? 0 : 1) : 2)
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
