#!/usr/bin/env python3
"""Makes the pictures' models small enough for the app (background eraser, picks 3B, 6C, 10B; 2026-12-23).

pack.py IN.onnx OUT.mapk [--bits 8|16] [--only-first-output]

The big float tables of an ONNX file become 8 bit numbers with one factor per output channel, or half floats (16);
everything else stays byte for byte. data/cut/PackedModel.kt turns the file back into a normal ONNX file on the phone,
which OpenCV reads. Checked with OpenCV 4.10: MI-GAN and IS-Net give the same pictures with 8 bits, U²-Net-p does not
(its masks get holes), so that one uses 16.

  u2netp.mapk        --bits 16                       U²-Net-p, Apache-2.0, github.com/danielgatis/rembg releases v0.0.0
  migan.mapk         --bits 8                        MI-GAN 512 places2, MIT, github.com/Sanster/models release migan
  isnet-general.mapk --bits 8 --only-first-output    IS-Net general use, Apache-2.0, rembg releases; loaded on demand

Needs: pip install onnx numpy
"""
import struct
import sys

import numpy as np
import onnx

MIN_BYTES = 4096


def first_output(m):
    g = m.graph
    while len(g.output) > 1:
        g.output.pop()
    del g.value_info[:]
    need, keep = {g.output[0].name}, []
    for n in reversed(g.node):
        if any(o in need for o in n.output):
            keep.append(n)
            need.update(n.input)
    keep.reverse()
    del g.node[:]
    g.node.extend(keep)
    tables = [t for t in g.initializer if t.name in need]
    del g.initializer[:]
    g.initializer.extend(tables)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    bits = int(sys.argv[sys.argv.index("--bits") + 1]) if "--bits" in sys.argv else 8
    m = onnx.load(src)
    if "--only-first-output" in sys.argv:
        first_output(m)
    raw = m.SerializeToString()
    parts, last = [], 0
    # tables lie in the list of tables or, after folding, inside "Constant" steps
    tables = [a.t for n in m.graph.node if n.op_type == "Constant" for a in n.attribute if a.name == "value"]
    for t in tables + list(m.graph.initializer):
        if t.data_type != onnx.TensorProto.FLOAT or len(t.raw_data) < MIN_BYTES:
            continue
        at = raw.find(t.raw_data, last)
        assert at >= 0, t.name
        last = at + len(t.raw_data)
        parts.append((at, np.frombuffer(t.raw_data, "<f4").reshape(t.dims)))
    assert not any(b[0] < a[0] + a[1].nbytes for a, b in zip(parts, parts[1:]))
    out, pos = [b"MAPK2", struct.pack("<II", len(raw), len(parts))], 0
    for at, a in parts:
        ch = a.shape[0]
        f = a.reshape(ch, -1)
        out += [struct.pack("<I", at - pos), raw[pos:at], struct.pack("<BII", bits, ch, f.shape[1])]
        if bits == 8:
            k = np.maximum(np.abs(f).max(1), 1e-12) / 127
            out += [k.astype("<f4").tobytes(), np.rint(f / k[:, None]).astype(np.int8).tobytes()]
        else:
            out.append(f.astype("<f2").tobytes())
        pos = at + a.nbytes
    out.append(raw[pos:])
    with open(dst, "wb") as o:
        o.write(b"".join(out))
    print(dst, len(raw), "->", sum(map(len, out)), "bytes,", len(parts), "tables")


main()
