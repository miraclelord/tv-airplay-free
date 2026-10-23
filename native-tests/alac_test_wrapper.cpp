// SPDX-License-Identifier: GPL-3.0-only
// Host-only C ABI over exactly the Apple decoder source used in the Android APK.
#include <cstdint>
#include "ALACDecoder.h"
#include "ALACBitUtilities.h"

#ifdef _WIN32
#define EXPORT extern "C" __declspec(dllexport)
#else
#define EXPORT extern "C"
#endif

EXPORT void *test_alac_init(const uint8_t *cookie, uint32_t length) {
    if (!cookie || length != 24) return nullptr;
    auto *decoder = new ALACDecoder();
    if (decoder->Init(const_cast<uint8_t *>(cookie), length) || decoder->mConfig.bitDepth != 16 ||
        decoder->mConfig.numChannels < 1 || decoder->mConfig.numChannels > 2 ||
        decoder->mConfig.frameLength < 1 || decoder->mConfig.frameLength > 4096) {
        delete decoder;
        return nullptr;
    }
    return decoder;
}
EXPORT int test_alac_decode(void *handle, uint8_t *input, uint32_t size, uint8_t *output, uint32_t capacity) {
    if (!handle || !input || !size || !output) return -1;
    auto *decoder = static_cast<ALACDecoder *>(handle);
    const auto frames = decoder->mConfig.frameLength;
    const auto channels = decoder->mConfig.numChannels;
    if (capacity < frames * channels * 2) return -1;
    BitBuffer bits;
    BitBufferInit(&bits, input, size);
    uint32_t samples = 0;
    if (decoder->Decode(&bits, output, frames, channels, &samples) || samples > frames) return -1;
    return static_cast<int>(samples * channels * 2);
}
EXPORT void test_alac_release(void *handle) { delete static_cast<ALACDecoder *>(handle); }
