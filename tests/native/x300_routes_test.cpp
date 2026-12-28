#include "camera/X300Routes.h"
#include <cassert>
using namespace rawrcam;
int main() {
    const geometry::RawStreamOption raw{geometry::RawPixelFormat::Raw16, 4096, 3072};
    const geometry::RawStreamOption packed{geometry::RawPixelFormat::Raw10, 4080, 3060};
    const geometry::RawStreamOption bad{geometry::RawPixelFormat::Raw10, 4098, 3072};
    assert(camera::x300Routes({}).empty());
    const geometry::RawStreamOption main{geometry::RawPixelFormat::Raw16, 4080, 3072};
    const geometry::RawStreamOption wide{geometry::RawPixelFormat::Raw16, 4080, 3060};
    const auto global = camera::x300Routes({
        {"0", "", 23, true, {main}}, {"2", "", 23.65, false, {main}},
        {"3", "", 70.25, false, {raw}}, {"4", "", 15, false, {wide}},
        {"5", "", 165, false, {raw}}, {"6", "", 23, true, {main}}
    });
    assert(global.size() == 3);
    assert(camera::x300Routes({{"5", "", 165, false, {raw}}}).empty());
    assert(x300PhotoWidth(global[0]) == 8160 && x300PhotoWidth(global[1]) == 8160);
    assert(x300PhotoWidth(global[2]) == 8192);
    assert(camera::x300PhotoWidth({"1x", "2", "", packed}) == 0);
    assert(camera::x300PhotoWidth({"1x", "2", "0", main}) == 0);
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
