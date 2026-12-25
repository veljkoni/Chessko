#!/usr/bin/env python3
"""
build_human_engine.py — pravi `human.bin`, mrezu koja predvidja potez coveka datog rejtinga.

Izvor: Maia-2 (rapid), CSSLab, Univerzitet u Torontu, licenca MIT
  https://github.com/CSSLab/maia2 · tezine: huggingface.co/shermansiu/maia2-rapid
  (revizija 76c5d88b6d3606b06a69a5b0896e9a45caca6b97, model.safetensors)

  python3 build_human_engine.py model.safetensors

Zavisi od numpy i python-chess. Pise istu datoteku za obe platforme:
  Chessko/human.bin  i  ChesskoAndroid/app/src/main/assets/human.bin

Sta radi: spaja BatchNorm u konvolucije, izbacuje izlaze koje aplikacija ne koristi i
zapisuje tezine kao int8 po redu (skala float32). Racun u aplikaciji je u
`Chessko/Logic/HumanNet.swift` i `ChesskoAndroid/app/src/main/cpp/human_net.cpp`.

Oblik (little-endian):
  "MAI1", u32 broj poteza (1880), pa toliko u16: polazno | dolazno<<6 | promocija<<12
  (0 nema, 1 skakac, 2 lovac, 3 top, 4 dama; polje = red*8+kolona, a1 = 0), pa float32:
  7 x (w[1024], b[1024]) LayerNorm, polozaj [8][1024], rejting [11][128], pa matrice redom:
  c0..c11, patch, (qkv, elo, out, ff1, ff2) x 2, head — svaka: skala[izlaz], pomeraj[izlaz],
  int8[izlaz][ulaz], dopunjeno do 4 bajta.
"""
import json, os, struct, sys
import numpy as np
import chess

ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = ["Chessko/human.bin", "ChesskoAndroid/app/src/main/assets/human.bin"]


def all_moves():
    """Redosled izlaza mreze, isti kao `maia2.utils.get_all_possible_moves`."""
    out = []
    for square in range(64):
        for piece in (chess.QUEEN, chess.KNIGHT):
            board = chess.Board(None)
            board.set_piece_at(square, chess.Piece(piece, True))
            out += [(m.from_square, m.to_square, 0) for m in board.legal_moves]
    for f in range(8):
        for t in (f, f - 1, f + 1):
            if 0 <= t < 8:
                out += [(48 + f, 56 + t, p) for p in (4, 3, 2, 1)]
    return out


def main(path):
    raw = open(path, "rb")
    size = struct.unpack("<Q", raw.read(8))[0]
    header = json.loads(raw.read(size))

    def tensor(name):
        a, b = header[name]["data_offsets"]
        raw.seek(8 + size + a)
        return np.frombuffer(raw.read(b - a), dtype="<f4").reshape(header[name]["shape"])

    def fused(conv, norm):
        w, b, mean, var = (tensor(f"{norm}.{x}") for x in ("weight", "bias", "running_mean", "running_var"))
        s = w / np.sqrt(var + 1e-5)
        k = tensor(conv + ".weight") * s[:, None, None, None]
        return k.reshape(k.shape[0], -1), b - mean * s

    c, t = "chess_cnn.", "transformer.elo_layers."
    mats = [fused(c + "conv1", c + "bn1")]
    for i in range(5):
        for j in (1, 2):
            mats.append(fused(f"{c}layers.{i}.conv{j}", f"{c}layers.{i}.bn{j}"))
    mats.append(fused(c + "conv_last", c + "bn_last"))
    mats.append((tensor("to_patch_embedding.0.weight"), tensor("to_patch_embedding.0.bias")))
    for i in range(2):
        a, f = f"{t}{i}.0.", f"{t}{i}.1.net."
        mats += [(tensor(a + "to_qkv.weight"), np.zeros(3072)), (tensor(a + "elo_query.weight"), np.zeros(1024)),
                 (tensor(a + "to_out.0.weight"), tensor(a + "to_out.0.bias")),
                 (tensor(f + "1.weight"), tensor(f + "1.bias")), (tensor(f + "4.weight"), tensor(f + "4.bias"))]
    mats.append((tensor("fc_1.weight"), tensor("fc_1.bias")))

    moves = all_moves()
    assert len(moves) == mats[-1][0].shape[0] == 1880
    blob = b"MAI1" + struct.pack("<I", len(moves))
    blob += b"".join(struct.pack("<H", a | b << 6 | p << 12) for a, b, p in moves)
    norms = ["to_patch_embedding.1", f"{t}0.0.norm", f"{t}0.1.net.0", f"{t}1.0.norm", f"{t}1.1.net.0",
             "transformer.norm", "last_ln"]
    for n in norms:
        blob += tensor(n + ".weight").tobytes() + tensor(n + ".bias").tobytes()
    blob += tensor("pos_embedding").tobytes() + tensor("elo_embedding.weight").tobytes()
    parts = [blob]
    for w, b in mats:
        scale = np.abs(w).max(1) / 127
        scale[scale == 0] = 1
        q = np.round(w / scale[:, None]).astype("i1").tobytes()
        parts += [scale.astype("<f4").tobytes(), b.astype("<f4").tobytes(), q, b"\0" * (-len(q) % 4)]
    data = b"".join(parts)
    for o in OUT:
        open(os.path.join(ROOT, o), "wb").write(data)
    print(len(data), "bajtova")


if __name__ == "__main__":
    main(sys.argv[1])
