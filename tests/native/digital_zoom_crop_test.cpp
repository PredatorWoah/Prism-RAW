#include <cassert>
#include <cstdint>
#include "encoding/jpeg/JpegAspectCrop.h"

using rawrcam::encoding::jpeg::composeCrop;
using rawrcam::encoding::jpeg::digitalZoomCrop;

int main() {
    // 1x = no crop.
    const auto full = digitalZoomCrop(8192, 6144, 1.0f);
    assert(full.x == 0 && full.y == 0 && full.width == 8192 && full.height == 6144);

    // 2x centered even-aligned honest crop (half width & height, never upscaled).
    const auto z2 = digitalZoomCrop(8192, 6144, 2.0f);
    assert(z2.width == 4096 && z2.height == 3072);
    assert(z2.x == 2048 && z2.y == 1536);
    assert((z2.x % 2) == 0 && (z2.y % 2) == 0);
    assert((z2.width % 2) == 0 && (z2.height % 2) == 0);

    // 20x stays valid, even-aligned, centered, >= 16 px.
    const auto z20 = digitalZoomCrop(4080, 3072, 20.0f);
    assert(z20.width == 204 && z20.height == 154);
    assert(z20.x + z20.width <= 4080 && z20.y + z20.height <= 3072);
    assert((z20.x % 2) == 0 && (z20.y % 2) == 0);

    // Clamp > 20x to 20x (never upscales, never goes below 16 px).
    const auto z99 = digitalZoomCrop(4080, 3072, 99.0f);
    assert(z99.width == z20.width && z99.height == z20.height);

    // Compose 2x zoom + 16:9 aspect crop inside zoomed rect.
    const auto comp = composeCrop(4000, 3000, 2.0f, 16, 9);
    assert(comp.width == 2000 && comp.height == 1124);
    assert(comp.x == 1000 && comp.y == 938);
    assert((comp.x % 2) == 0 && (comp.y % 2) == 0);
    return 0;
}
