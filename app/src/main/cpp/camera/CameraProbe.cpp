#include "camera/CameraProbe.h"

#include <camera/NdkCameraDevice.h>
#include <camera/NdkCameraManager.h>
#include <camera/NdkCameraMetadata.h>
#include <camera/NdkCameraMetadataTags.h>
#include <media/NdkImage.h>

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <memory>
#include <optional>
#include <set>

#include "camera/CameraDiscovery.h"
#include "camera/X300Routes.h"
#include "camera/CameraRouting.h"
#include "camera/CameraProfileJson.h"
#include "camera/CameraMetadataTags.h"
#include "camera/JavaCameraDriver.h"
#include "geometry/RawGeometry.h"

namespace rawrcam::camera {
namespace {

using ManagerPtr = std::unique_ptr<ACameraManager, decltype(&ACameraManager_delete)>;
using MetadataPtr = std::unique_ptr<ACameraMetadata, decltype(&ACameraMetadata_free)>;

std::optional<ACameraMetadata_const_entry> entry(const ACameraMetadata* metadata, uint32_t tag) {
    ACameraMetadata_const_entry value{};
    if (!metadata || ACameraMetadata_getConstEntry(metadata, tag, &value) != ACAMERA_OK || !value.count)
        return std::nullopt;
    return value;
}

MetadataPtr characteristics(ACameraManager* manager, const std::string& id) {
    ACameraMetadata* raw = nullptr;
    if (ACameraManager_getCameraCharacteristics(manager, id.c_str(), &raw) != ACAMERA_OK || !raw) {
        if (raw) ACameraMetadata_free(raw);
        raw = javaCameraCharacteristics(id);
    }
    return {raw, ACameraMetadata_free};
}

void appendNumber(std::string& out, double v) {
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%.8g", v);
    out += buf;
}

template <class T>
void appendNumbers(std::string& out, const T* values, uint32_t count) {
    out += '[';
    for (uint32_t i = 0; values && i < count; ++i) {
        if (i) out += ',';
        appendNumber(out, double(values[i]));
    }
    out += ']';
}

const char* typeName(uint8_t type) {
    switch (type) {
        case ACAMERA_TYPE_BYTE:
            return "byte";
        case ACAMERA_TYPE_INT32:
            return "int32";
        case ACAMERA_TYPE_FLOAT:
            return "float";
        case ACAMERA_TYPE_INT64:
            return "int64";
        case ACAMERA_TYPE_DOUBLE:
            return "double";
        case ACAMERA_TYPE_RATIONAL:
            return "rational";
    }
    return "unknown";
}

// First entries of a metadata value; enough to show a default in the picker.
void appendEntryValues(std::string& out, const ACameraMetadata_const_entry& e) {
    const uint32_t n = std::min<uint32_t>(e.count, 16);
    switch (e.type) {
        case ACAMERA_TYPE_BYTE:
            appendNumbers(out, e.data.u8, n);
            return;
        case ACAMERA_TYPE_INT32:
            appendNumbers(out, e.data.i32, n);
            return;
        case ACAMERA_TYPE_FLOAT:
            appendNumbers(out, e.data.f, n);
            return;
        case ACAMERA_TYPE_INT64:
            appendNumbers(out, e.data.i64, n);
            return;
        case ACAMERA_TYPE_DOUBLE:
            appendNumbers(out, e.data.d, n);
            return;
        case ACAMERA_TYPE_RATIONAL: {
            out += '[';
            for (uint32_t i = 0; i < n; ++i) {
                if (i) out += ',';
                const auto& r = e.data.r[i];
                appendNumber(out, r.denominator ? double(r.numerator) / r.denominator : 0.0);
            }
            out += ']';
            return;
        }
    }
    out += "[]";
}

const char* rawFormatName(int32_t format) {
    switch (format) {
        case AIMAGE_FORMAT_RAW16:
            return "RAW_SENSOR";
        case AIMAGE_FORMAT_RAW10:
            return "RAW10";
        case AIMAGE_FORMAT_RAW12:
            return "RAW12";
        case AIMAGE_FORMAT_RAW_PRIVATE:
            return "RAW_PRIVATE";
    }
    return nullptr;
}

std::vector<std::string> physicalIds(const ACameraMetadata* chars) {
    std::vector<std::string> ids;
    const auto e = entry(chars, ACAMERA_LOGICAL_MULTI_CAMERA_PHYSICAL_IDS);
    if (!e || !e->data.u8) return ids;
    std::string current;
    for (uint32
        
