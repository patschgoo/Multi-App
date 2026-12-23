# Zusatzmodelle

Diese Dateien stecken **nicht** in der App. Multi-App lädt sie nur, wenn jemand sie dort antippt, und prüft sie dann mit SHA-256.

- `isnet-general.mapk.gz` (39 MB): „Fein“ in Werkzeuge › Freistellen. IS-Net general use, Apache-2.0, [xuebinqin/DIS](https://github.com/xuebinqin/DIS), ONNX-Datei von [danielgatis/rembg](https://github.com/danielgatis/rembg/releases/tag/v0.0.0), verkleinert mit `tools/models/pack.py`.
- `mobile-sam.mapk.gz` (18 MB): „Genauer antippen“ in Werkzeuge › Freistellen. MobileSAM, Apache-2.0, [ChaoningZhang/MobileSAM](https://github.com/ChaoningZhang/MobileSAM), umgewandelt mit `tools/models/export_sam.py`, verkleinert mit `tools/models/pack.py`.

Eine neue Fassung braucht einen neuen Dateinamen, sonst passt die Prüfsumme älterer App-Versionen nicht mehr (`data/cut/FineModel.kt`).
