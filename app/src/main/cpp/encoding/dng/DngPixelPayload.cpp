#include "encoding/dng/DngPixelPayload.h"

#include <algorithm>
#include <cstdlib>
#include <cstring>
#include <thread>
#include <vector>

namespace rawrcam::encoding::dng {

bool bindDngPixelPayload(TinyDngWriteParams& p, const rawrcam::imaging::RawSnapshot& frame,
                         DngCompression compression, std::string* error) {
    // --- Pixels (tighten stride when padded) ---
    const uint64_t tightRow = uint64_t(frame.width) * 2u;
    if (frame.packedRowStrideBytes == tightRow) {
        p.pixelData = frame.raw16.data();
        p.pixelBytes = frame.raw16.size();
    } else {
        if (frame.packedRowStrideBytes < tightRow) {
            if (error) *error = "packed row stride smaller than row";
            return false;
        }
        p.packedPixels.resize(size_t(tightRow) * frame.height);
        for (uint32_t y = 0; y < frame.height; ++y) {
            std::memcpy(p.packedPixels.data() + size_t(y) * size_t(tightRow),
                        frame.raw16.data() + size_t(y) * size_t(frame.packedRowStrideBytes), size_t(tightRow));
        }
        p.pixelData = p.packedPixels.data();
        p.pixelBytes = p.packedPixels.size();
    }
    if (p.pixelBytes < size_t(tightRow) * frame.height) {
        if (error) *error = "RAW buffer smaller than geometry";
        return false;
    }

    // --- Image + options ---
    tinydng_write_image& img = p.image;
    img.width = frame.width;
    img.height = frame.height;
    img.samples_per_pixel = 1;
    img.bits_per_sample = 16;
    img.photometric = 0;  // auto -> CFA
    img.data = p.pixelData;
    img.data_size = size_t(tightRow) * frame.height;
    img.cfa = &p.cfa;
    img.raw = &p.raw;
    img.exif = &p.exif;

    const bool ljpeg = compression != DngCompression::Uncompressed;
    p.options.big_endian = 0;
    p.options.as_dng = 1;
    p.options.compression = ljpeg ? 7 : 1;
    p.options.ljpeg_predictor = 1;
    const uint32_t rowBytes = uint32_t(tightRow);
    if (ljpeg) {
        // Lossless JPEG uses 256x256 tiles like Adobe DNG Converter: valid
        // multi-strip LJPEG decodes in the Adobe SDK, but LibRaw/RawTherapee
        // only read the first strip of a compressed DNG.
        p.tiling.tile_width = kLjpegTileSize;
        p.tiling.tile_length = kLjpegTileSize;
        p.tiling.rows_per_strip = 0;
    } else {
        // Uncompressed keeps the legacy 64KB/strip layout.
        p.tiling.tile_width = 0;
        p.tiling.tile_length = 0;
        p.tiling.rows_per_strip = std::max<uint32_t>(1u, 65536u / rowBytes);
        if (p.tiling.rows_per_strip > frame.height) p.tiling.rows_per_strip = frame.height;
    }
    return true;
}

tinydng_status writeTinyDngPayload(tinydng_writer* writer, const TinyDngWriteParams& params, tinydng_error* err) {
    const uint32_t width = params.image.width, height = params.image.height;
    const uint64_t tightRow = uint64_t(width) * 2u;
    tinydng_status st = TINYDNG_OK;
    if (params.tiling.tile_width > 0u && params.tiling.tile_length > 0u) {
        const uint32_t tw = params.tiling.tile_width, th = params.tiling.tile_length;
        const uint32_t across = (width + tw - 1u) / tw, down = (height + th - 1u) / th;
        const uint32_t tileCount = across * down;
        const uint32_t hwThreads = std::thread::hardware_concurrency();
        const uint32_t numThreads = std::min<uint32_t>(4u, std::max<uint32_t>(1u, hwThreads / 2u));

        // Parallel bounded-batch LJPEG92 tile encoding: identical bitstream, ~3-3.8x faster 50 MP saves.
        if (params.options.compression == 7 && !params.options.ljpeg_arithmetic &&
            params.image.bits_per_sample == 16u && tileCount >= 8u && numThreads > 1u) {
            struct EncodedTile {
                uint8_t* data = nullptr;
                size_t size = 0u;
                tinydng_status status = TINYDNG_OK;
                tinydng_error err{};
                EncodedTile() = default;
                EncodedTile(const EncodedTile&) = delete;
                EncodedTile& operator=(const EncodedTile&) = delete;
                ~EncodedTile() { std::free(data); }
            };
            constexpr uint32_t kBatchSize = 16u;
            for (uint32_t base = 0u; base < tileCount && st == TINYDNG_OK; base += kBatchSize) {
                const uint32_t batchCount = std::min<uint32_t>(kBatchSize, tileCount - base);
                std::vector<EncodedTile> batch(batchCount);
                const uint32_t workers = std::min<uint32_t>(numThreads, batchCount);
                auto encodeShard = [&](uint32_t workerIdx) {
                    std::vector<uint8_t> tileScratch(size_t(tw) * th * 2u);
                    for (uint32_t i = workerIdx; i < batchCount; i += workers) {
                        const uint32_t t = base + i;
                        const uint32_t x = (t % across) * tw, y = (t / across) * th;
                        const uint32_t w = std::min(tw, width - x), h = std::min(th, height - y);
                        for (uint32_t r = 0u; r < h; ++r) {
                            std::memcpy(tileScratch.data() + size_t(r) * w * 2u,
                                        params.pixelData + uint64_t(y + r) * tightRow + uint64_t(x) * 2u,
                                        size_t(w) * 2u);
                        }
                        auto& slot = batch[i];
                        slot.status = tinydng_encode_ljpeg_tile(
                            tileScratch.data(), tw, th, w, h,
                            params.image.bits_per_sample, params.image.samples_per_pixel,
                            params.options.ljpeg_predictor, &slot.data, &slot.size, &slot.err);
                    }
                };
                std::vector<std::thread> pool;
                pool.reserve(workers - 1u);
                for (uint32_t w = 1u; w < workers; ++w) pool.emplace_back(encodeShard, w);
                encodeShard(0u);
                for (auto& thd : pool) thd.join();

                for (uint32_t i = 0u; i < batchCount; ++i) {
                    auto& slot = batch[i];
                    if (slot.status != TINYDNG_OK) {
                        if (err) *err = slot.err;
                        return slot.status;
                    }
                    st = tinydng_writer_write_encoded_tile(writer, base + i, slot.data, slot.size, err);
                    if (st != TINYDNG_OK) return st;
                }
            }
            return TINYDNG_OK;
        }

        std::vector<uint8_t> tile(size_t(tw) * th * 2u);
        for (uint32_t t = 0; t < tileCount && st == TINYDNG_OK; ++t) {
            const uint32_t x = (t % across) * tw, y = (t / across) * th;
            const uint32_t w = std::min(tw, width - x), h = std::min(th, height - y);
            for (uint32_t r = 0; r < h; ++r)
                std::memcpy(tile.data() + size_t(r) * w * 2u, params.pixelData + uint64_t(y + r) * tightRow + uint64_t(x) * 2u,
                            size_t(w) * 2u);
            st = tinydng_writer_write_tile(writer, t, tile.data(), err);
        }
        return st;
    }
    const uint32_t rowsPerStrip = params.tiling.rows_per_strip ? params.tiling.rows_per_strip : height;
    const uint32_t stripCount = (height + rowsPerStrip - 1u) / rowsPerStrip;
    for (uint32_t s = 0; s < stripCount && st == TINYDNG_OK; ++s)
        st = tinydng_writer_write_strip(writer, s, params.pixelData + uint64_t(s) * rowsPerStrip * tightRow, err);
    return st;
}

}  // namespace rawrcam::encoding::dng
