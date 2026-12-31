#include "encoding/dng/DngGainMapOpcode.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <utility>
#include <vector>

#include "geometry/CfaPattern.h"

namespace rawrcam::encoding::dng {
namespace {

// --- GainMap opcode params (big-endian), ported from the retired native
// DNG writer (opcode serializer + Camera2 gain-map adapter). ---
void be32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xffu));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xffu));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xffu));
    out.push_back(static_cast<uint8_t>(v & 0xffu));
}
void be64(std::vector<uint8_t>& out, uint64_t v) {
    for (int s = 56; s >= 0; s -= 8) out.push_back(static_cast<uint8_t>((v >> s) & 0xffu));
}
void beFloat(std::vector<uint8_t>& out, float v) {
    uint32_t u;
    std::memcpy(&u, &v, 4);
    be32(out, u);
}
void beDouble(std::vector<uint8_t>& out, double v) {
    uint64_t u;
    std::memcpy(&u, &v, 8);
    be64(out, u);
}

// GainMap params for one channel; returns false on invalid input.
bool appendGainMapChannel(std::vector<uint8_t>& params, const DngGainMapArea& area, int channel, uint32_t mapRows,
                          uint32_t mapCols, const std::vector<float>& interleaved) {
    const auto src = rawrcam::geometry::cfaColorIndices(area.storedPattern);
    // Phase of `channel` (0=R,1=Ge,2=Go,3=B) within ActiveArea origin.
    int want = -1;
    uint32_t pr = 0, pc = 0;
    for (uint32_t r = 0; r < 2; ++r)
        for (uint32_t c = 0; c < 2; ++c) {
            const uint8_t color = src[((r + (area.top & 1u)) & 1u) * 2u + ((c + (area.left & 1u)) & 1u)];
            if (channel == 0 && color == 0) {
                want = 0;
                pr = r;
                pc = c;
            }
            if (channel == 3 && color == 2) {
                want = 3;
                pr = r;
                pc = c;
            }
            if (channel == 1 && color == 1 && r == 0) {
                want = 1;
                pr = r;
                pc = c;
            }
            if (channel == 2 && color == 1 && r == 1) {
                want = 2;
                pr = r;
                pc = c;
            }
        }
    if (want != channel) return false;
    const double spacingH = 1.0 / double(mapCols - 1u);
    const double spacingV = 1.0 / double(mapRows - 1u);
    be32(params, pr);
    be32(params, pc);
    be32(params, area.height);
    be32(params, area.width);
    be32(params, 0);  // plane
    be32(params, 1);  // planes
    be32(params, 2);  // rowPitch
    be32(params, 2);  // colPitch
    be32(params, mapRows);
    be32(params, mapCols);
    beDouble(params, spacingV);
    beDouble(params, spacingH);
    beDouble(params, 0.0);
    beDouble(params, 0.0);
    be32(params, 1);  // mapPlanes
    for (uint32_t y = 0; y < mapRows; ++y)
        for (uint32_t x = 0; x < mapCols; ++x)
            beFloat(params, interleaved[(size_t(y) * mapCols + x) * 4u + size_t(channel)]);
    return true;
}

}  // namespace

bool appendLensShadingGainMaps(TinyDngWriteParams& p, const rawrcam::metadata::FrameMetadataSnapshot& metadata,
                               const DngGainMapArea& area, std::string* error) {
    const auto& ls = metadata.lensShadingMap;
    const uint32_t cols = metadata.lensShadingMapWidth;
    const uint32_t rows = metadata.lensShadingMapHeight;
    const uint64_t points = uint64_t(cols) * uint64_t(rows);
    bool valid = cols >= 2 && rows >= 2 && points <= 65536u && ls.size() == size_t(points) * 4u;
    if (valid)
        for (float v : ls)
            if (!std::isfinite(v) || v < 1.0f) {
                valid = false;
                break;
            }
    if (!valid) {
        if (error) *error = "lens shading: invalid gain map";
        return false;
    }
    for (int ch = 0; ch < 4; ++ch) {
        std::vector<uint8_t> params;
        if (!appendGainMapChannel(params, area, ch, rows, cols, ls)) {
            if (error) *error = "lens shading: CFA phase resolution failed";
            return false;
        }
        p.opcodeParams.push_back(std::move(params));
    }
    p.opcodes.reserve(4);
    for (int ch = 0; ch < 4; ++ch) {
        tinydng_opcode op{};
        op.list = 2;
        op.id = 9;
        op.version = 0x01030000u;
        op.flags = 1;  // optional, matches legacy writer policy
        op.params = p.opcodeParams[size_t(ch)].data();
        op.params_size = p.opcodeParams[size_t(ch)].size();
        p.opcodes.push_back(op);
    }
    p.raw.opcodes = p.opcodes.data();
    p.raw.opcode_count = p.opcodes.size();
    return true;
}

bool appendLensDistortionWarp(TinyDngWriteParams& p, const rawrcam::geometry::LensDistortionModel& model,
                              uint32_t width, uint32_t height, std::string* error) {
    const auto fit = rawrcam::geometry::fitWarpRectilinear(model, width, height);
    if (!fit) {
        if (error) *error = "lens distortion: calibration does not fit " + std::to_string(width) + "x" +
                            std::to_string(height);
        return false;
    }
    std::vector<uint8_t> params;
    be32(params, 1);  // planes: one set for all
    for (double k : fit->kr) beDouble(params, k);
    for (double k : fit->kt) beDouble(params, k);
    beDouble(params, fit->center[0]);
    beDouble(params, fit->center[1]);
    p.opcodeParams.push_back(std::move(params));
    tinydng_opcode op{};
    op.list = 3;
    op.id = 1;
    op.version = 0x01030000u;
    op.flags = 1;  // optional: readers without it still render, uncorrected
    op.params = p.opcodeParams.back().data();
    op.params_size = p.opcodeParams.back().size();
    p.opcodes.push_back(op);
    // Pushing may move earlier params/opcodes: rebind them all, index-aligned.
    for (size_t i = 0; i < p.opcodes.size(); ++i) {
        p.opcodes[i].params = p.opcodeParams[i].data();
        p.opcodes[i].params_size = p.opcodeParams[i].size();
    }
    p.raw.opcodes = p.opcodes.data();
    p.raw.opcode_count = p.opcodes.size();
    return true;
}

bool appendHotPixelFixOpcode(TinyDngWriteParams& p, const std::vector<int32_t>& hotPixelMap,
                             const DngGainMapArea& area, uint32_t activePattern) {
    if (hotPixelMap.size() < 2u || area.width == 0u || area.height == 0u) return false;
    // Adobe DNG 1.3 FixBadPixelsList BayerPhase: 0=GRBG, 1=RGGB, 2=BGGR, 3=GBRG.
    // App CfaPattern codes: 0=RGGB, 1=GRBG, 2=GBRG, 3=BGGR.
    uint32_t bayerPhase = 1u;
    switch (activePattern) {
        case 0u: bayerPhase = 1u; break;  // RGGB
        case 1u: bayerPhase = 0u; break;  // GRBG
        case 2u: bayerPhase = 3u; break;  // GBRG
        case 3u: bayerPhase = 2u; break;  // BGGR
        default: return false;
    }
    const int64_t left = int64_t(area.left);
    const int64_t top = int64_t(area.top);
    const int64_t right = left + int64_t(area.width);
    const int64_t bottom = top + int64_t(area.height);
    std::vector<std::pair<uint32_t, uint32_t>> points;
    points.reserve(std::min<size_t>(hotPixelMap.size() / 2u, 65536u));
    for (size_t i = 0u; i + 1u < hotPixelMap.size(); i += 2u) {
        const int64_t x = hotPixelMap[i];
        const int64_t y = hotPixelMap[i + 1u];
        if (x >= left && x < right && y >= top && y < bottom) {
            points.emplace_back(uint32_t(y - top), uint32_t(x - left));  // (row, col)
        }
    }
    if (points.empty()) return false;
    std::sort(points.begin(), points.end());
    points.erase(std::unique(points.begin(), points.end()), points.end());
    if (points.size() > 65536u) points.resize(65536u);

    std::vector<uint8_t> params;
    params.reserve(12u + points.size() * 8u);
    be32(params, bayerPhase);
    be32(params, uint32_t(points.size()));  // BadPointCount
    be32(params, 0u);                       // BadRectCount
    for (const auto& [row, col] : points) {
        be32(params, row);
        be32(params, col);
    }
    p.opcodeParams.push_back(std::move(params));
    tinydng_opcode op{};
    op.list = 1;
    op.id = 5;  // FixBadPixelsList
    op.version = 0x01030000u;
    op.flags = 1;  // optional
    op.params = p.opcodeParams.back().data();
    op.params_size = p.opcodeParams.back().size();
    p.opcodes.push_back(op);
    for (size_t i = 0; i < p.opcodes.size(); ++i) {
        p.opcodes[i].params = p.opcodeParams[i].data();
        p.opcodes[i].params_size = p.opcodeParams[i].size();
    }
    p.raw.opcodes = p.opcodes.data();
    p.raw.opcode_count = p.opcodes.size();
    return true;
}

}  // namespace rawrcam::encoding::dng
