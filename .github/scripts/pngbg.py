import sys, zlib, struct

def read_png_pixel(path, x, y):
    data = open(path,'rb').read()
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    pos = 8; idat = b''; w=h=bd=ct=None
    while pos < len(data):
        ln = struct.unpack('>I', data[pos:pos+4])[0]; typ = data[pos+4:pos+8]
        chunk = data[pos+8:pos+8+ln]; pos += 12+ln
        if typ == b'IHDR':
            w,h,bd,ct,comp,filt,inter = struct.unpack('>IIBBBBB', chunk)
        elif typ == b'IDAT':
            idat += chunk
        elif typ == b'IEND':
            break
    raw = zlib.decompress(idat)
    ch = {0:1,2:3,3:1,4:2,6:4}[ct]
    stride = w*ch
    prev = bytearray(stride)
    out_rows = []
    p = 0
    for row in range(h):
        ft = raw[p]; p += 1
        line = bytearray(raw[p:p+stride]); p += stride
        if ft == 1:
            for i in range(ch, stride): line[i] = (line[i] + line[i-ch]) & 0xFF
        elif ft == 2:
            for i in range(stride): line[i] = (line[i] + prev[i]) & 0xFF
        elif ft == 3:
            for i in range(stride):
                a = line[i-ch] if i >= ch else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif ft == 4:
            for i in range(stride):
                a = line[i-ch] if i >= ch else 0
                b = prev[i]; c = prev[i-ch] if i >= ch else 0
                pp = a+b-c
                pa, pb, pc = abs(pp-a), abs(pp-b), abs(pp-c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        prev = line
        if row == y:
            px = line[x*ch:(x+1)*ch]
            if ch >= 3: return tuple(px[:3])
            return (px[0],)*3
        if row > y:
            break
    return None

EXPECTED = {'dark': (13, 13, 16), 'paper': (247, 245, 240)}

if __name__ == '__main__':
    path = sys.argv[1]
    want = sys.argv[2] if len(sys.argv) > 2 else None
    rgb = read_png_pixel(path, 8, 700)
    if want is None:
        print(rgb)
        sys.exit(0)
    exp = EXPECTED[want]
    ok = all(abs(a - b) <= 6 for a, b in zip(rgb, exp))
    print(f"{path}: {rgb} expected {want}{exp} -> {'OK' if ok else 'MISMATCH'}")
    sys.exit(0 if ok else 1)
