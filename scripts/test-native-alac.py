"""Build the same ALAC core for Windows and compare every decoded PCM byte with the original tone."""
import ctypes
import hashlib
import json
import os
from pathlib import Path
import struct
import subprocess

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / 'reports/receiver'
DEV = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))


def main():
    REPORTS.mkdir(parents=True, exist_ok=True)
    output = ROOT / 'native-tests/build'
    output.mkdir(parents=True, exist_ok=True)
    zig = DEV / 'host-tools/zig-0.14.1/zig.exe'
    alac = ROOT / 'receiver/src/main/cpp/alac'
    names = ['ALACDecoder.cpp', 'ALACBitUtilities.c', 'ag_dec.c', 'dp_dec.c', 'matrix_dec.c', 'EndianPortable.c']
    dll = output / 'alac-host-test.dll'
    command = [str(zig), 'c++', '-shared', '-O2', '-I', str(alac),
               str(ROOT / 'native-tests/alac_test_wrapper.cpp')] + [str(alac / x) for x in names] + ['-o', str(dll)]
    env = os.environ.copy()
    env['ZIG_GLOBAL_CACHE_DIR'] = str(DEV / 'zig-cache')
    env['ZIG_LOCAL_CACHE_DIR'] = str(output / 'zig-cache')
    with (REPORTS / 'native-alac-host-build.log').open('w', encoding='utf-8') as stream:
        stream.write('COMMAND ' + subprocess.list2cmdline(command) + '\n'); stream.flush()
        result = subprocess.run(command, stdout=stream, stderr=subprocess.STDOUT, env=env)
        stream.write('\nEXIT: ' + str(result.returncode) + '\n')
    assert result.returncode == 0, 'See native-alac-host-build.log'
    library = ctypes.CDLL(str(dll))
    library.test_alac_init.argtypes = [ctypes.c_void_p, ctypes.c_uint32]
    library.test_alac_init.restype = ctypes.c_void_p
    library.test_alac_decode.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_uint32, ctypes.c_void_p, ctypes.c_uint32]
    library.test_alac_decode.restype = ctypes.c_int
    library.test_alac_release.argtypes = [ctypes.c_void_p]
    assets = ROOT / 'receiver/src/main/assets/audio-self-test'
    manifest = json.loads((assets / 'manifest.json').read_text(encoding='utf-8'))
    cookie = struct.pack('>IBBBBBBHIII', 4096, 0, 16, 40, 10, 14, 2, 255, 0, 0, 44100)
    assert len(cookie) == 24
    cookie_buffer = ctypes.create_string_buffer(cookie)
    handle = library.test_alac_init(cookie_buffer, len(cookie))
    assert handle
    output_buffer = ctypes.create_string_buffer(4096 * 2 * 2)
    pcm = bytearray()
    packets = (assets / 'tone-alac.packets').read_bytes()
    rate, channels, frame_size, count = struct.unpack_from('>IIII', packets, 8)
    assert (rate, channels, frame_size) == (44100, 2, 4096)
    position = 24
    try:
        for _ in range(count):
            size = struct.unpack_from('>I', packets, position)[0]; position += 4
            # Apple's optimized bit reader may peek at the following word; preserve logical length.
            data = ctypes.create_string_buffer(packets[position:position + size] + b'\0' * 16)
            position += size
            n = library.test_alac_decode(handle, data, size, output_buffer, len(output_buffer))
            assert n > 0, 'Native decoding failed'
            pcm.extend(output_buffer.raw[:n])
        short_input = ctypes.create_string_buffer(b'\0' * 32)
        assert library.test_alac_decode(handle, short_input, 1, output_buffer, 1) == -1
    finally:
        library.test_alac_release(handle)
    actual = hashlib.sha256(pcm).hexdigest()
    assert len(pcm) == manifest['expectedAlacPcmBytes']
    assert actual == manifest['expectedAlacPcmSha256']
    result = dict(status='PASS', platform='Windows x64 host; not Android JNI/runtime',
                  decodedPackets=count, pcmBytes=len(pcm), pcmSha256=actual,
                  exactOriginalPcmMatch=True, undersizedOutputRejected=True)
    (REPORTS / 'native-alac-host-result.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    main()
