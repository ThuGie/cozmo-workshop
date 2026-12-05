"""Index native reference evidence without executing or packaging the stock engine."""
import argparse
import hashlib
import json
import struct
from pathlib import Path


class Elf:
    def __init__(self, path):
        self.data = Path(path).read_bytes()
        if self.data[:6] != b'\x7fELF\x02\x01' or struct.unpack_from('<H', self.data, 18)[0] != 183:
            raise ValueError('Expected the supplied little-endian ARM64 ELF')
        section_at = struct.unpack_from('<Q', self.data, 40)[0]
        section_size, count = struct.unpack_from('<HH', self.data, 58)
        self.sections = [struct.unpack_from('<IIQQQQIIQQ', self.data, section_at+i*section_size) for i in range(count)]
        program_at = struct.unpack_from('<Q', self.data, 32)[0]
        program_size, count = struct.unpack_from('<HH', self.data, 54)
        self.segments = [struct.unpack_from('<IIQQQQQQ', self.data, program_at+i*program_size) for i in range(count)]

    def read(self, address, size):
        for kind, _, offset, virtual, _, length, _, _ in self.segments:
            if kind == 1 and virtual <= address and address+size <= virtual+length:
                return self.data[offset+address-virtual:offset+address-virtual+size]
        raise ValueError(f'Unmapped native data at {address:x}')

    def functions(self):
        for section in self.sections:
            if section[1] != 11:
                continue
            names = self.sections[section[6]]
            strings = self.data[names[4]:names[4]+names[5]]
            for at in range(section[4], section[4]+section[5], section[9]):
                name, info, _, _, address, size = struct.unpack_from('<IBBHQQ', self.data, at)
                if info & 15 == 2 and address and size:
                    yield address, size, strings[name:strings.index(0, name)].decode('utf-8')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('library', type=Path)
    parser.add_argument('--output', type=Path, default=Path('docs/reference/native-audit.json'))
    args = parser.parse_args()
    elf = Elf(args.library)
    digest = hashlib.sha256(elf.data).hexdigest()
    expected = '00e15430aaa1e6c549454aacaaf7a0a5b76a5b0c79254aebc8bfb395c8cc8bca'
    if digest != expected:
        raise ValueError('Reference hash differs: fixed data addresses must be re-established for this binary')
    needles = ('MarkerDetector6Detect', 'VisionMarker7Extract', 'GetProbeValues',
               'ComputeBrightDarkValues', 'DetectFiducialMarkers', 'NearestNeighborLibrary',
               'LookupMarkerType', 'BehaviorExplore', 'BehaviorFeedingSearchForCube',
               'BehaviorLookInPlaceMemoryMap', 'BehaviorVisitInterestingEdge',
               'DetectMarkersWithCLAHE', 'ComputeHomographyFromQuad', 'ComputeClockwiseCorners')
    functions = list(elf.functions())
    selected = {address: (size, name) for address, size, name in functions if any(n in name for n in needles)}
    result = {
        'sourceSha256': digest,
        'evidence': 'native-data/disassembly-derived; not physical acceptance or complete source recovery',
        'exportedFunctionAddresses': len({a for a, _, _ in functions}),
        'selectedFunctions': [{'address': hex(a), 'size': size, 'symbol': name,
                               'sha256': hashlib.sha256(elf.read(a, size)).hexdigest()}
                              for a, (size, name) in sorted(selected.items())],
        'probes': {
            'xAddress': '0x5faae8', 'yAddress': '0x5fb2e8', 'order': 'column-major (X fixed while Y advances)',
            'xFirst64': list(struct.unpack('<64h', elf.read(0x5faae8, 128))),
            'yFirst64': list(struct.unpack('<64h', elf.read(0x5fb2e8, 128))),
            'sampleOffsetX': list(struct.unpack('<5h', elf.read(0x5faa70, 10))),
            'sampleOffsetY': list(struct.unpack('<5h', elf.read(0x5faa7a, 10))),
            'fractionalBits': 15,
            'normalizationMaximum': struct.unpack('<d', elf.read(0x51d808, 8))[0],
        },
        'cubeOrientationExample': [
            {'label': label, 'degrees': struct.unpack('<f', elf.read(0x695328+label*4, 4))[0],
             'nativeCornerOrder': list(struct.unpack('<4i', elf.read(0x6949c8+label*16, 16)))}
            for label in range(73, 77)],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2)+'\n', encoding='utf-8', newline='\n')
    args.output.with_suffix('.tsv').write_text(
        '\n'.join(f'{a:x}\t{name}\t{size}' for a, (size, name) in sorted(selected.items()))+'\n',
        encoding='utf-8', newline='\n')
    print(f'Indexed {len(selected)} selected native functions; source {digest}')


if __name__ == '__main__':
    main()
