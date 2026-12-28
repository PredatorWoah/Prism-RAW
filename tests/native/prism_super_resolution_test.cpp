// Standalone Android NDK regression for the CPU Bayer reconstruction.
// Build with the app C++ headers, alignment and output include paths, and
// native/multiframe/align_cpu/src/{RextureCpuAligner,full}.cpp.
#include "capture/multiframe/mfsr/SuperResolution.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <random>
#include <vector>

using namespace rawrcam::capture::multiframe::sr;

int main() {
    constexpr int w = 640, h = 512;
    PackedRaw16 base{w, h, w*2, std::vector<uint8_t>(2*w*h)};
    CfaProjectionParameters p{};
    p.whiteLevel = 65535;
    p.blackByPhase = {2000, 2200, 2400, 2600};
    const float shifts[][2] = {{0,0},{.65f,.3f},{-.8f,.35f},{.4f,-.75f},{-.65f,-.65f},{1.f,1.f}};

    // Multi-scale scene: low/mid-frequency anchoring waves (periods ~24-80 px)
    // so the 4-level pyramid locks accurately, plus fine high-frequency detail
    // so 2x multi-frame reconstruction beats interpolation from the prior.
    struct Wave { float fx, fy, phase, amp; };
    std::vector<Wave> anchorWaves;
    std::mt19937 rng(7);
    std::uniform_real_distribution<float> period(24.f, 80.f), angle(0.f, 6.2831853f),
        phaseDist(0.f, 6.2831853f), ampDist(0.5f, 1.f);
    for (int i = 0; i < 16; ++i) {
        const float per = period(rng), a = angle(rng);
        anchorWaves.push_back({std::cos(a) * 6.2831853f / per,
                               std::sin(a) * 6.2831853f / per,
                               phaseDist(rng),
                               ampDist(rng)});
    }
    const auto scene = [&](float x, float y, int phase) {
        float low = 0.f;
        for (const auto& wv : anchorWaves)
            low += wv.amp * std::sin(wv.fx * x + wv.fy * y + wv.phase);
        const float detail =
            3800.f * std::sin(x * .93f + .4f * std::sin(y * .17f)) +
            2800.f * std::cos(.78f * y + .27f * x) +
            2400.f * std::cos(.38f * x + .32f * y);
        return std::clamp(22000.f + p.blackByPhase[phase] + phase * 1400.f +
                          2200.f * low + detail, 0.f, 65535.f);
    };

    std::vector<SampleFrame> burst;
    for (auto& d : shifts) {
        SampleFrame f;
        f.gw = f.gh = 1;
        f.flow = {d[0], d[1]};
        f.pixels.resize(2*w*h);
        auto* raw = reinterpret_cast<uint16_t*>(f.pixels.data());
        for (int y=0; y<h; ++y) for (int x=0; x<w; ++x)
            raw[y*w+x] = uint16_t(scene(x-d[0], y-d[1], 2*(y&1)+(x&1)));
        burst.push_back(std::move(f));
    }
    base.pixels = burst.front().pixels;
    auto mse = [&](const PackedRaw16& out) {
        if (out.width != 2*w || out.height != 2*h || out.rowStrideBytes != 4*w) std::abort();
        auto* r = reinterpret_cast<const uint16_t*>(out.pixels.data());
        double sum = 0;
        for (int y=32; y<2*h-32; ++y) for (int x=32; x<2*w-32; ++x) {
            const double delta = r[y*2*w+x] - scene(x*.5f-.25f,y*.5f-.25f,2*(y&1)+(x&1));
            sum += delta*delta;
        }
        return sum / ((2*h-64)*(2*w-64));
    };
    const double prior = mse(fuse(base, {}, p, .001f, .00001f));
    const double known = mse(fuse(base, burst, p, .001f, .00001f));
    size_t used = 0;
    auto reader = [&](size_t i, auto& pixels) { pixels = burst.at(i).pixels; };
    auto exposure = [](size_t) { return 100.; };
    const double aligned = mse(reconstruct(base,p,burst.size(),0,reader,exposure,.001f,.00001f,used));
    std::printf("MSE interpolated %.1f known flow %.1f estimated flow %.1f frames %zu\n",prior,known,aligned,used);
    if (!(used==6 && known < prior && aligned < prior)) return 1;
    try {
        reconstruct(base,p,2,0,reader,exposure,.001f,.00001f,used);
        return 2;
    } catch (const std::runtime_error&) {}
    try {
        PackedRaw16 small{256, 256, 512, std::vector<uint8_t>(2*256*256)};
        reconstruct(small,p,burst.size(),0,reader,exposure,.001f,.00001f,used);
        return 3;
    } catch (const std::runtime_error&) {}
    return 0;
}
