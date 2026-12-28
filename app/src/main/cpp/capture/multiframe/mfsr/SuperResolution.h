#pragma once

#include <rawr/raw_align_cpu/RextureCpuAligner.h>
#include <rawr/raw_multiframe_output/MultiframeOutputAdapter.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <future>
#include <stdexcept>
#include <vector>

namespace rawrcam::capture::multiframe::sr {

using rawr::raw_multiframe_output::PackedRaw16;
using rawr::raw_multiframe_output::CfaProjectionParameters;

// A local Bayer regression inspired by the 2x Wronski path in RawLens. The
// existing noise-aware merge is the prior, never the source of subpixel shifts.
struct SampleFrame {
    std::vector<std::uint8_t> pixels;
    std::vector<float> flow;
    int gw = 0, gh = 0;
    float gain = 1.f;

    const uint16_t* data() const { return reinterpret_cast<const uint16_t*>(pixels.data()); }

    std::array<float, 2> shift(float x, float y) const {
        if (flow.empty()) return {};
        const float u = std::clamp((x + .5f) / 16 - .5f, 0.f, float(gw - 1));
        const float v = std::clamp((y + .5f) / 16 - .5f, 0.f, float(gh - 1));
        int i = int(u), j = int(v);
        std::array<float, 2> s{};
        for (int k = 0; k < 2; ++k) {
            const auto row = [&](int r) {
                const float a = flow[2 * (r * gw + i) + k];
                const float b = flow[2 * (r * gw + std::min(i + 1, gw - 1)) + k];
                return a + (u - i) * (b - a);
            };
            const float a = row(j);
            s[k] = a + (v - j) * (row(std::min(j + 1, gh - 1)) - a);
        }
        return s;
    }
};

// Each output pixel retains the sensor's CFA phase. A 2x pixel center maps
// to (x/2 - 1/4, y/2 - 1/4) in the reference sensor's pixel coordinates.
struct Axis {
    int lo, hi;
    float t, a, b;
};

inline Axis axis(float pos, int phase, int limit) {
    float z = std::clamp((pos - phase) * .5f, 0.f, float(limit / 2 - 1));
    const int i = int(z), lo = 2 * i + phase;
    const float t = z - i;
    // Compact separable biweight kernel with a two-sensor-pixel radius.
    const float a = 1.f - t * t, b = 1.f - (1.f - t) * (1.f - t);
    return {lo, std::min(lo + 2, limit - 2 + phase), t, a*a*a*a, b*b*b*b};
}

inline PackedRaw16 fuse(const PackedRaw16& prior, const std::vector<SampleFrame>& frames,
                        const CfaProjectionParameters& p, float shot, float read) {
    const int w = int(prior.width), h = int(prior.height);
    const auto* base = reinterpret_cast<const uint16_t*>(prior.pixels.data());
    const int stride = int(prior.rowStrideBytes / 2);
    PackedRaw16 output{};
    output.width = 2 * w;
    output.height = 2 * h;
    output.rowStrideBytes = 4 * w;
    output.pixels.resize(size_t(output.rowStrideBytes) * output.height);
    auto* out = reinterpret_cast<uint16_t*>(output.pixels.data());
    std::atomic<int> next{0};
    auto worker = [&] {
        constexpr int tile = 16;
        std::vector<std::array<float, 2>> offsets(frames.size());
        for (int top; (top = next.fetch_add(tile)) < 2*h;) {
            for (int left = 0; left < 2*w; left += tile) {
                for (size_t i = 0; i < frames.size(); ++i)
                    offsets[i] = frames[i].shift(left*.5f + 3.5f, top*.5f + 3.5f);
                for (int y = top; y < std::min(top + tile, 2*h); ++y) {
                    const float sy = y*.5f - .25f;
                    const auto by = axis(sy, y&1, h);
                    for (int x = left; x < std::min(left + tile, 2*w); ++x) {
                        const float sx = x*.5f - .25f;
                        const auto bx = axis(sx, x&1, w);
                        const auto line = [&](int row) {
                            const auto* r = base + row*stride;
                            return r[bx.lo] + bx.t * (r[bx.hi] - r[bx.lo]);
                        };
                        const float a = line(by.lo), b = line(by.hi);
                        const float estimate = a + by.t * (b - a);
                        const float black = p.blackByPhase[2*(y&1)+(x&1)];
                        const float pedestal = black * p.codeScale;
                        const float range = (p.whiteLevel - black) * p.codeScale * p.valueScale;
                        const float signal = std::max(0.f, estimate - pedestal);
                        const float variance = shot*signal*range + read*range*range;
                        // The prior limits ghosts where the local match fails. Use
                        // a wider residual gate on edges to retain real fine detail.
                        const float dx = base[by.lo*stride+bx.hi] - base[by.lo*stride+bx.lo];
                        const float dy = b-a;
                        const float tolerance = 16.f*variance + .35f*(dx*dx + dy*dy) + 4096.f;
                        float sum = 0.f, mass = 0.f;
                        for (size_t i = 0; i < frames.size(); ++i) {
                            const float u = sx + offsets[i][0], v = sy + offsets[i][1];
                            if (!(u >= 0 && v >= 0 && u < w && v < h)) continue;
                            const auto ax = axis(u, x&1, w), ay = axis(v, y&1, h);
                            const auto& f = frames[i];
                            const auto* r = f.data();
                            const float weight = (ax.a + ax.b)*(ay.a + ay.b);
                            const float code = (ay.a*(ax.a*r[ay.lo*w+ax.lo] + ax.b*r[ay.lo*w+ax.hi]) +
                                                ay.b*(ax.a*r[ay.hi*w+ax.lo] + ax.b*r[ay.hi*w+ax.hi])) / weight;
                            const float delta = (code-black)*f.gain*p.codeScale*p.valueScale + pedestal - estimate;
                            const float gate = std::max(0.f, 1.f - delta*delta/tolerance);
                            sum += weight*gate*gate*delta;
                            mass += weight*gate*gate;
                        }
                        out[y*2*w+x] = uint16_t(std::clamp(estimate + sum/(mass + .70f) + .5f, 0.f, 65535.f));
                    }
                }
            }
        }
    };
    std::array<std::future<void>, 3> workers;
    for (auto& thread : workers) thread = std::async(std::launch::async, worker);
    worker();
    for (auto& thread : workers) thread.get();
    return output;
}

template<class Read, class Exposure>
PackedRaw16 reconstruct(const PackedRaw16& prior, const CfaProjectionParameters& p,
                        size_t count, size_t ref, Read readFrame, Exposure exposure,
                        float shot, float read, size_t& used) {
    const auto w = prior.width, h = prior.height;
    if (w < 512 || h < 512 || (w|h)&1 || uint64_t(w)*h > 14000000 || ref >= count ||
        prior.rowStrideBytes < 2*w || prior.pixels.size() < size_t(prior.rowStrideBytes)*h)
        throw std::runtime_error("unsupported RAW dimensions");
    std::vector<SampleFrame> frames;
    frames.reserve(8);
    const double reference = exposure(ref);
    if (!(reference > 0)) throw std::runtime_error("missing reference exposure");
    rawr::raw_align_cpu::RextureCpuAligner aligner(w, h, p.blackByPhase.data(), p.whiteLevel, 4);
    for (size_t n = 0; n < count && frames.size() < 8; ++n) {
        const size_t i = n == 0 ? ref : n <= ref ? n-1 : n;
        const double level = exposure(i);
        if (!(level >= reference*.75 && level <= reference*1.33)) continue;
        SampleFrame f;
        readFrame(i, f.pixels);
        if (f.pixels.size() != size_t(w)*h*2) throw std::runtime_error("invalid SR frame size");
        f.gain = float(reference/level);
        if (i == ref) {
            aligner.setReference(f.data());
            aligner.setNoise(shot, read);
        } else {
            aligner.prepare(f.data());
            aligner.align(f.flow, f.gw, f.gh);
            if (f.gw <= 0 || f.gh <= 0 || f.flow.size() != 2u*size_t(f.gw)*f.gh) continue;
        }
        frames.push_back(std::move(f));
    }
    used = frames.size();
    if (used < 3) throw std::runtime_error("fewer than three compatible exposures");
    return fuse(prior, frames, p, shot, read);
}

}  // namespace rawrcam::capture::multiframe::sr
