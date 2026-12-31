"""Ukur apakah telapak maskot Kitsune Maple menapak di garis atas kolom komposer.

Dipakai sebagai gerbang rilis (fail closed) dan bisa dijalankan manual:

    python3 tools/qa/measure_mascot.py --self-test                 # gerbang bisa gagal & lulus
    python3 tools/qa/measure_mascot.py --sidecar placement.json    # bukti utama: angka dari tes
    python3 tools/qa/measure_mascot.py screenshot1.png screenshot2.png   # bukti visual piksel

Butuh Pillow. Keluaran JSON; exit 0 bila ada minimal satu screenshot yang lulus
(--self-test: exit 0 hanya bila kedua harapan terpenuhi).

Acuan geometri (lihat ChatScreen.kt dan Mascot.kt):
- tombol kirim: lingkaran Coral 42 dp (ChatScreen.kt:1379-1382);
- kolom komposer: kotak putih #FFFFFF dengan border Ink 1,5 dp (ChatScreen.kt:1339-1346);
- panggung maskot 100 x 76 dp, dasar panggung = garis atas kolom + 1 dp;
- ink frame berpose berbeda-beda: untuk panggung 76 dp terukur 57,6-72,0 dp, untuk panggung
  yang dikoersi 56 dp (bug 1.10.4) 42,4-53,1 dp. Batas lulus 57-75 dp karena itu memisahkan
  kedua kelas tanpa menolak pose lompat (frame #32 berhenti 5,1 dp di atas dasar panggung).

Sidecar placement.json (ditulis tes, bukti UTAMA): angka bounds dari Compose, bukan warna.
Piksel hanya bukti visual untuk manusia, karena kalibrasi warna bisa gagal saat tombol kirim
nonaktif (sending == true, 0xFFE7DFD3) atau saat pose frame menyembunyikan kontak kaki.
"""

import json
import os
import sys
import tempfile

from PIL import Image, ImageDraw

CORAL = (255, 126, 107)
SEND_DP = 42.0
BORDER_DP = 1.5
STAGE_DP = 76.0
INK_RATIO = 0.80  # bagian tinggi panggung yang terisi ink pada frame berdiri

GAP_MIN_DP, GAP_MAX_DP = -2.0, 7.5
INK_MIN_DP, INK_MAX_DP = 57.0, 75.0
DENSITY_MIN, DENSITY_MAX = 1.5, 4.0


def is_white(c):
    return c[0] >= 250 and c[1] >= 250 and c[2] >= 250


def is_coral(c, tol=10):
    return all(abs(c[i] - CORAL[i]) <= tol for i in range(3))


def is_fur(c):
    return c[0] >= 110 and c[0] - c[2] >= 45 and c[1] <= 185 and not is_coral(c, 12)


def longest_white_run(px, width, y):
    best = run = 0
    start = left = right = None
    for x in range(width):
        if is_white(px[x, y]):
            if start is None:
                start = x
            run += 1
            if run > best:
                best, left, right = run, start, x
        else:
            run = 0
            start = None
    return best, left, right


def white_band(px, width, height):
    """Band putih kolom komposer, dicari tanpa memakai densitas.

    Densitas sengaja tidak dipakai di sini: nilainya baru dihitung setelah band
    ketemu, supaya tidak ada siklus saling bergantung.
    """
    bands = []
    current = None
    for y in range(int(height * 0.55), int(height * 0.995)):
        run, left, right = longest_white_run(px, width, y)
        if run >= 0.25 * width:
            if current is None:
                current = {"top": y, "bottom": y, "left": left, "right": right}
            else:
                current["bottom"] = y
                current["left"] = min(current["left"], left)
                current["right"] = max(current["right"], right)
        elif current is not None:
            bands.append(current)
            current = None
    if current is not None:
        bands.append(current)
    bands = [b for b in bands if b["bottom"] - b["top"] + 1 >= 30]
    if not bands:
        return None
    return max(bands, key=lambda b: b["bottom"])


def coral_components(px, width, height):
    """Komponen coral 4-terhubung di area bawah layar."""
    mask = set()
    for y in range(int(height * 0.60), int(height * 0.999)):
        for x in range(int(width * 0.40), width):
            if is_coral(px[x, y]):
                mask.add((x, y))
    seen = set()
    comps = []
    for seed in mask:
        if seed in seen:
            continue
        stack = [seed]
        seen.add(seed)
        pts = []
        while stack:
            cx, cy = stack.pop()
            pts.append((cx, cy))
            for neighbour in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                if neighbour in mask and neighbour not in seen:
                    seen.add(neighbour)
                    stack.append(neighbour)
        xs = [p[0] for p in pts]
        ys = [p[1] for p in pts]
        comps.append({
            "area": len(pts),
            "left": min(xs), "right": max(xs),
            "top": min(ys), "bottom": max(ys),
        })
    return comps


def measure(path):
    try:
        return _measure(path)
    except Exception as exc:  # berkas rusak/terpotong tidak boleh membuat gerbang crash
        return {"screenshot": os.path.basename(path), "pass": False,
                "alasan": "gagal membaca gambar: %s" % exc}


def _measure(path):
    image = Image.open(path).convert("RGB")
    width, height = image.size
    px = image.load()
    out = {"screenshot": os.path.basename(path), "width": width, "height": height}

    band = white_band(px, width, height)
    if band is None:
        out.update({"pass": False, "alasan": "band putih kolom komposer tidak ditemukan"})
        return out
    interior_top = band["top"]
    center_x = (band["left"] + band["right"]) / 2.0
    out["field_interior_top_px"] = interior_top

    # Densitas dari komponen coral TERBESAR yang bbox-nya mendekati persegi: itu
    # tombol kirim 42 dp. Chip "lompat ke bawah" juga memakai Coral
    # (ChatScreen.kt:633) lewat bubble jumlah pesan, tetapi bbox-nya jauh lebih
    # kecil, jadi tidak menang dan kalibrasi tidak tercemar badge antrean.
    send = None
    for comp in sorted(coral_components(px, width, height), key=lambda c: -c["area"]):
        comp_w = comp["right"] - comp["left"] + 1
        comp_h = comp["bottom"] - comp["top"] + 1
        if comp_h <= 0 or not 0.70 <= comp_w / comp_h <= 1.40:
            continue
        if comp["bottom"] < interior_top or comp["top"] > band["bottom"]:
            continue  # bukan bagian baris komposer
        send = comp
        break
    if send is None:
        out.update({"pass": False, "alasan": "tombol kirim coral tidak ditemukan di baris komposer"})
        return out
    send_w = send["right"] - send["left"] + 1
    send_h = send["bottom"] - send["top"] + 1
    density = (send_w + send_h) / 2.0 / SEND_DP
    out["density"] = round(density, 3)
    out["send_button_px"] = [send_w, send_h]
    if not DENSITY_MIN <= density <= DENSITY_MAX:
        out.update({"pass": False,
                    "alasan": "densitas %.3f di luar %.1f-%.1f" % (density, DENSITY_MIN, DENSITY_MAX)})
        return out

    # Ink maskot persis di atas kolom. Daftar pesan punya contentPadding bawah 76 dp
    # saat agen berjalan (ChatScreen.kt:551-556), jadi bubble tidak masuk strip ini.
    strip_top = max(0, int(interior_top - 74 * density))
    strip_bottom = min(height - 1, int(interior_top + 2 * density))
    x_lo = int(center_x - 0.18 * width)
    x_hi = int(center_x + 0.18 * width)
    rows = [(y, sum(1 for x in range(x_lo, x_hi) if is_fur(px[x, y])))
            for y in range(strip_top, strip_bottom + 1)]
    strong = [y for y, n in rows if n >= 8]
    faint = [y for y, n in rows if n >= 3]
    if not strong:
        out.update({"pass": False, "alasan": "ink maskot tidak ditemukan di atas kolom komposer"})
        return out
    ink_bottom = max(strong)
    ink_top = min(faint)
    line_y = interior_top - round(BORDER_DP * density)
    gap_dp = (line_y - ink_bottom) / density
    ink_dp = (ink_bottom - ink_top + 1) / density
    out.update({
        "line_y_px": line_y,
        "ink_bottom_px": ink_bottom,
        "gap_dp": round(gap_dp, 2),
        "ink_height_dp": round(ink_dp, 2),
    })
    if not GAP_MIN_DP <= gap_dp <= GAP_MAX_DP:
        out.update({"pass": False, "alasan": "telapak %.2f dp dari garis atas kolom (batas %.1f..%.1f dp)"
                    % (gap_dp, GAP_MIN_DP, GAP_MAX_DP)})
        return out
    if not INK_MIN_DP <= ink_dp <= INK_MAX_DP:
        out.update({"pass": False, "alasan": "tinggi ink maskot %.2f dp (batas %.1f..%.1f dp); panggung 76 dp "
                    "menghasilkan 57,6-72,0 dp, panggung yang dikoersi 56 dp menghasilkan 42,4-53,1 dp"
                    % (ink_dp, INK_MIN_DP, INK_MAX_DP)})
        return out
    out.update({"pass": True, "alasan": "telapak %.2f dp dari garis atas kolom, tinggi ink %.2f dp"
                % (gap_dp, ink_dp)})
    return out



# --- sidecar placement.json: bukti UTAMA dari tes ---------------------------

SIDECAR_STAGE_DP = 76.0
SIDECAR_STAGE_WIDTH_DP = 100.0
SIDECAR_SIZE_TOL_DP = 0.5
SIDECAR_GAP_MIN_DP, SIDECAR_GAP_MAX_DP = -1.5, 1.5

STAGE_KEYS = ("stageHeightDp", "stage_height_dp", "stageHeight", "stage_height", "stage",
              "stageWidthDp", "stage_width_dp", "stageWidth", "stage_width")
GAP_KEYS = ("gapDp", "gap_dp", "gap", "feetGapDp", "feet_gap_dp")


def _as_float(value):
    return float(value) if isinstance(value, (int, float)) else None


def _stage_dims(entry):
    """(lebar, tinggi) panggung dalam dp dari beberapa bentuk sidecar yang wajar."""
    for key in STAGE_KEYS:
        value = entry.get(key)
        if isinstance(value, dict):
            width = _as_float(value.get("widthDp", value.get("width_dp", value.get("width"))))
            height = _as_float(value.get("heightDp", value.get("height_dp", value.get("height"))))
            return width, height
    width = height = None
    for key in ("stageWidthDp", "stage_width_dp", "stageWidth", "stage_width"):
        width = width if width is not None else _as_float(entry.get(key))
    for key in ("stageHeightDp", "stage_height_dp", "stageHeight", "stage_height"):
        height = height if height is not None else _as_float(entry.get(key))
    return width, height


def _gap(entry):
    for key in GAP_KEYS:
        value = _as_float(entry.get(key))
        if value is not None:
            return value
    return None


def _entries(document):
    if isinstance(document, dict):
        for key in ("states", "measurements", "entries", "cases", "results"):
            if isinstance(document.get(key), list):
                return [item for item in document[key] if isinstance(item, dict)]
        return [document]
    if isinstance(document, list):
        return [item for item in document if isinstance(item, dict)]
    return []


def check_sidecar(path):
    """Validasi angka bounds dari tes. Ini bukti utama; piksel hanya bukti visual."""
    out = {"sidecar": os.path.basename(path), "pass": False, "states": []}
    try:
        with open(path, encoding="utf-8") as handle:
            document = json.load(handle)
    except Exception as exc:
        out["alasan"] = "tidak bisa membaca sidecar: %s" % exc
        return out
    entries = _entries(document)
    if not entries:
        out["alasan"] = "sidecar tidak memuat objek pengukuran"
        return out
    all_ok = True
    for index, entry in enumerate(entries):
        width, height = _stage_dims(entry)
        gap = _gap(entry)
        errors = []
        if height is None:
            errors.append("tanpa tinggi panggung (kunci: %s)" % ", ".join(sorted(entry)))
        elif abs(height - SIDECAR_STAGE_DP) > SIDECAR_SIZE_TOL_DP:
            errors.append("tinggi panggung %.2f dp, harus %.0f +/- %.1f dp"
                          % (height, SIDECAR_STAGE_DP, SIDECAR_SIZE_TOL_DP))
        if width is not None and abs(width - SIDECAR_STAGE_WIDTH_DP) > SIDECAR_SIZE_TOL_DP:
            errors.append("lebar panggung %.2f dp, harus %.0f +/- %.1f dp"
                          % (width, SIDECAR_STAGE_WIDTH_DP, SIDECAR_SIZE_TOL_DP))
        if gap is None:
            errors.append("tanpa jarak telapak (gap)")
        elif not SIDECAR_GAP_MIN_DP <= gap <= SIDECAR_GAP_MAX_DP:
            errors.append("telapak %.2f dp dari garis atas kolom (batas %.1f..%.1f dp)"
                          % (gap, SIDECAR_GAP_MIN_DP, SIDECAR_GAP_MAX_DP))
        state = {
            "state": entry.get("state", "state-%d" % index),
            "stage_width_dp": width,
            "stage_height_dp": height,
            "gap_dp": gap,
            "pass": not errors,
        }
        if errors:
            state["alasan"] = "; ".join(errors)
            all_ok = False
        out["states"].append(state)
    out["pass"] = all_ok
    out["alasan"] = "semua state lulus" if all_ok else "ada state yang gagal (lihat states)"
    return out


def check_sidecars(paths):
    files = [check_sidecar(path) for path in paths]
    lulus = sum(1 for item in files if item["pass"])
    ok = bool(files) and lulus == len(files)
    print(json.dumps({"mode": "sidecar", "kandidat": len(files), "lulus": lulus, "files": files},
                     indent=2, ensure_ascii=False))
    return 0 if ok else 1


# --- self-test: buktikan gerbang bisa LULUS dan bisa GAGAL -------------------

def render(path, stage_dp, density=2.76, width=1080, height=2460, badge=True):
    """Gambar layar sintetis: kolom putih + tombol kirim + chip badge + maskot."""
    image = Image.new("RGB", (width, height), (251, 247, 239))
    draw = ImageDraw.Draw(image)
    field_h = int(40 * density)
    left, right = int(46 * density), width - int(58 * density)
    bottom = height - int(44 * density)
    top = bottom - field_h
    draw.rounded_rectangle([left, top, right, bottom], radius=int(22 * density),
                           fill=(255, 255, 255), outline=(28, 25, 21), width=int(round(1.5 * density)))
    radius = int(SEND_DP * density / 2)
    cx, cy = width - int(33 * density), (top + bottom) // 2
    draw.ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=CORAL)
    if badge:
        # Chip "lompat ke bawah" dengan bubble jumlah pesan berwarna Coral. Wujudnya
        # nyata (ChatScreen.kt:609-638) dan dulu membuat kalibrasi densitas salah.
        chip_w, chip_h = int(34 * density), int(19 * density)
        chip_right = width - int(18 * density)
        chip_bottom = top - int(10 * density)
        chip_top = chip_bottom - chip_h
        draw.rounded_rectangle([chip_right - chip_w, chip_top, chip_right, chip_bottom],
                               radius=chip_h // 2, fill=(255, 178, 94), outline=(28, 25, 21), width=3)
        bubble_r = int(9 * density)
        bx, by = chip_right - bubble_r - int(6 * density), (chip_top + chip_bottom) // 2
        draw.ellipse([bx - bubble_r, by - bubble_r, bx + bubble_r, by + bubble_r], fill=CORAL)
    node_bottom = top + round((1 - (STAGE_DP - stage_dp)) * density)
    ink_h = int(INK_RATIO * stage_dp * density)
    ink_bottom = node_bottom
    ink_top = ink_bottom - ink_h
    fur = [(217, 110, 77), (183, 73, 56), (150, 47, 38), (190, 119, 93)]
    center = (left + right) // 2
    for i in range(ink_h):
        y = ink_top + i
        half = int((0.30 - 0.16 * abs(i / ink_h - 0.6)) * ink_h * 0.55) + int(6 * density)
        for x in range(center - half, center + half):
            draw.point((x, y), fill=fur[(x // 3 + i // 5) % len(fur)])
    for y in range(ink_bottom - int(8 * density), ink_bottom + 1):
        for x in range(center - int(ink_h * 0.30), center + int(ink_h * 0.30)):
            draw.point((x, y), fill=(120, 47, 38))
    image.save(path)
    return path


def self_test():
    results = []
    with tempfile.TemporaryDirectory() as tmp:
        ok_path = render(os.path.join(tmp, "panggung-76dp.png"), 76.0)
        bug_path = render(os.path.join(tmp, "panggung-56dp.png"), 56.0)
        ok = measure(ok_path)
        bug = measure(bug_path)
        good_sidecar = os.path.join(tmp, "placement-baik.json")
        bad_sidecar = os.path.join(tmp, "placement-buruk.json")
        with open(good_sidecar, "w", encoding="utf-8") as handle:
            json.dump({"density": 2.76, "stage": {"width": 100.0, "height": 76.0},
                       "field": {"width": 300.0}, "gap": 1.0, "ink": 66.0}, handle)
        with open(bad_sidecar, "w", encoding="utf-8") as handle:
            json.dump({"density": 2.76, "stage": {"width": 100.0, "height": 56.0},
                       "field": {"width": 300.0}, "gap": 19.0, "ink": 45.0}, handle)
        sc_ok = check_sidecar(good_sidecar)
        sc_bad = check_sidecar(bad_sidecar)
    ok_expected = ok.get("pass") is True
    reason = str(bug.get("alasan", ""))
    bug_expected = bug.get("pass") is False and ("telapak" in reason or "tinggi ink" in reason)
    results.append({"kasus": "panggung 100x76 dp menapak garis kolom", "harapan": "LULUS",
                    "terpenuhi": ok_expected, "keluaran": ok})
    results.append({"kasus": "panggung dikoersi 100x56 dp (bug 1.10.4)",
                    "harapan": "GAGAL karena gap/tinggi ink",
                    "terpenuhi": bug_expected, "keluaran": bug})
    sidecar_ok_expected = sc_ok.get("pass") is True
    sidecar_bad_expected = sc_bad.get("pass") is False
    results.append({"kasus": "sidecar placement.json panggung 76 dp, gap 1,0 dp", "harapan": "LULUS",
                    "terpenuhi": sidecar_ok_expected, "keluaran": sc_ok})
    results.append({"kasus": "sidecar placement.json panggung 56 dp, gap 19 dp", "harapan": "GAGAL",
                    "terpenuhi": sidecar_bad_expected, "keluaran": sc_bad})
    ok_all = ok_expected and bug_expected and sidecar_ok_expected and sidecar_bad_expected
    print(json.dumps({"self_test": "lulus" if ok_all else "gagal", "kasus": results},
                     indent=2, ensure_ascii=False))
    return 0 if ok_all else 1


def main(argv):
    if argv and argv[0] == "--self-test":
        return self_test()
    if argv and argv[0] == "--sidecar":
        return check_sidecars(argv[1:])
    results = [measure(p) for p in argv]
    lulus = sum(1 for r in results if r.get("pass"))
    print(json.dumps({"kandidat": len(results), "lulus": lulus, "screenshots": results},
                     indent=2, ensure_ascii=False))
    return 0 if lulus else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
