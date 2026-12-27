#include "camera/X300Routes.h"
#include <cassert>
using namespace rawrcam;
int main() {
    const geometry::RawStreamOption raw{geometry::RawPixelFormat::Raw16, 4096, 3072};
    const geometry::RawStreamOption packed{geometry::RawPixelFormat::Raw10, 4080, 3060};
    const geometry::RawStreamOption bad{geometry::RawPixelFormat::Raw10, 4098, 3072};
    assert(camera::x300Routes({}).empty());
    const auto routes = camera::x300Routes({
        {"7", "", 69, false, {packed}},
        {"2", "0", 23, true, {raw}},
        {"5", "0", 15, true, {bad, packed}},
        {"0", "", 24, true, {packed, raw}},
        {"6", "", 0, true, {raw}},
        {"9", "", 70, true, {bad}},
        {"1", "", 14, true, {}}
    });
    assert(routes.size() == 3);
    assert(routes[0].label == "1x" && routes[0].camera == "0" && routes[0].raw == raw);
    assert(routes[1].label == "UW" && routes[1].camera == "0" && routes[1].physical == "5");
    assert(routes[1].raw == packed && routes[2].label == "3x" && routes[2].camera == "7");
    assert(camera::x300Routes({{"4", "", 23, true, {bad}}}).empty());
}
