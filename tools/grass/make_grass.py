"""Генератор бесшовной фоновой текстуры травы для WeightOfWar.

Исходник — фото газона (assets/grass.jpg). С ним делаются две вещи, и обе гарантируют
периодичность результата, потому что работают в спектре ДПФ (базис ДПФ периодичен) или
wrap-свёрткой (mode='wrap'):

  1. poisson_tileable  — убирает яркостный скачок на границе тайла;
  2. flatten_lattice   — убирает решётку.

Пункт 2 принципиален. Пуассон замыкает тайл, но фото несёт контраст на масштабах,
сопоставимых с размером тайла (пятна света,кусты, направление травы). Замощённый, этот
контраст выстраивается в видимую сетку квадратов — без всякого шва. Лечится только
подавлением самых медленных мод; травинки при этом остаются резкими, потому что их
частоты не затронуты.

Запуск:  python tools/grass/make_grass.py [размер тайла, по умолчанию 512]
Результат: assets/grass.png и build/grass_previews/ (плитки, мозаики, лист масштаба).
"""

import os
import sys

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, gaussian_filter1d

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "build", "grass_previews")
SOURCE = os.path.join(ROOT, "assets", "grass.jpg")
LUMA_WEIGHTS = np.array([0.2126, 0.7152, 0.0722])

# Период в тайлах, крупнее которого контраст подавляется. Ниже единицы моду не бывает,
# так что 1.0 снимает ровно основную решётку замощения; 10 оставляет все пятна мельче
# тайла/10 (для 512 px это 51 px ~ 12 экранного пикселя при тайле в 120 единиц).
LATTICE_BAND = (1.0, 10.0)


def wrap_blur(field, sigma):
    if len(field.shape) == 3:
        return np.stack([gaussian_filter(field[..., c], sigma, mode="wrap")
                         for c in range(field.shape[-1])], axis=-1)
    return gaussian_filter(field, sigma, mode="wrap")


def radial_cycles(size):
    """Частотная сетка в циклах на тайл: 1.0 = одна мода на всю ширину тайла."""
    fy = np.fft.fftfreq(size) * size
    fx = np.fft.rfftfreq(size) * size
    return np.sqrt(fx[None, :] ** 2 + fy[:, None] ** 2)


def spectral_band(rgb, c_low, c_high):
    """Фильтр ДПФ с плавным подъёмом от c_low к c_high (0 = подавлено, 1 = без изменений)."""
    radius = radial_cycles(rgb.shape[0])
    gain = np.clip((radius - c_low) / (c_high - c_low), 0.0, 1.0)
    gain[radius == 0] = 1.0
    return gain


def flatten_lattice(rgb, c_low=LATTICE_BAND[0], c_high=LATTICE_BAND[1]):
    """Гасит медленные моды, выстраивающиеся в решётку при замощении.

    Средний тон (DC) сохраняется, поэтому цвет фона в игре не меняется.
    """
    gain = spectral_band(rgb, c_low, c_high)
    return np.stack([np.real(np.fft.irfft2(np.fft.rfft2(rgb[..., c]) * gain, s=rgb.shape[:2]))
                     for c in range(rgb.shape[2])], axis=-1)


def macro_share(rgb, c=LATTICE_BAND[1]):
    """Доля контраста медленнее тайла/c — численная оценка видимости решётки.

    0.5 = половина размаха картинки сидит в масштабе тайла (замощение читается сеткой),
    <0.15 = решётки на глаз не видно.
    """
    radius = radial_cycles(rgb.shape[0])
    gain = np.where(radius < c, 1.0, 0.0)
    gain[radius == 0] = 0.0
    low = np.stack([np.real(np.fft.irfft2(np.fft.rfft2(rgb[..., ch]) * gain, s=rgb.shape[:2]))
                    for ch in range(rgb.shape[2])], axis=-1)
    return (low @ LUMA_WEIGHTS).std() / max((rgb @ LUMA_WEIGHTS).std(), 1e-9)


def laplacian_free(a):
    """Лапласиан с неклеймящимся (edge) краем — как если бы тайл не замыкался в цикл."""
    padded = np.pad(a, 1, mode="edge")
    return (padded[2:, 1:-1] + padded[:-2, 1:-1]
            + padded[1:-1, 2:] + padded[1:-1, :-2] - 4.0 * a)


def poisson_tileable(rgb):
    """Делает фотографию замощаемой, сохраняя резкость.

    Решается пуассоновское уравнение Лаплас J = Лаплас I с периодическими граничными
    условиями: низкочастотный перепад на границе размазывается по всему тайлу, а
    высокочастотная деталь (травинки) остаётся на месте. Размытие тут не нужно.
    """
    size = rgb.shape[0]
    fy = np.fft.fftfreq(size)[:, None]
    fx = np.fft.rfftfreq(size)[None, :]
    kernel = 2.0 * np.cos(2.0 * np.pi * fy) + 2.0 * np.cos(2.0 * np.pi * fx) - 4.0
    singular = kernel == 0.0

    out = np.empty_like(rgb)
    for channel in range(rgb.shape[2]):
        layer = rgb[..., channel]
        spectrum = np.fft.rfft2(laplacian_free(layer))
        spectrum[singular] = 0.0
        solved = np.fft.irfft2(spectrum / np.where(singular, 1.0, kernel), s=(size, size))
        out[..., channel] = solved + (layer.mean() - solved.mean())
    return out


def load_photo(size):
    """Квадратный фрагмент исходного фото. Если size меньше исходника — центральный кроп
    без пересэмплирования, чтобы травинки сохранили нативную резкость."""
    img = Image.open(SOURCE).convert("RGB")
    side = min(img.size)
    img = img.crop(((img.width - side) // 2, (img.height - side) // 2,
                    (img.width - side) // 2 + side, (img.height - side) // 2 + side))
    if side > size:
        offset = (side - size) // 2
        img = img.crop((offset, offset, offset + size, offset + size))
    elif side < size:
        img = img.resize((size, size), Image.LANCZOS)
    return np.asarray(img, dtype=np.float64) / 255.0


def seam_metrics(rgb, sigma=8.0):
    """(отношение, уровни) видимости шва по квантованной в 8 бит картинке.

    Сравнивается низкочастотный перепад через границу замощения с таким же перепадом
    между соседними строками/столбцами внутри тайла. Травинку сглаживаем намеренно:
    глаз различает шов как медленный перепад яркости полосой в несколько пикселей.
    Отношение 1.0 = шва не видно, >3 = видна полоса.
    """
    q = np.round(np.clip(rgb, 0, 1) * 255.0)

    def lowpass(profile):
        return gaussian_filter1d(profile, sigma, axis=0, mode="wrap")

    edge = max(np.abs(lowpass(q[:, -1, :] - q[:, 0, :])).mean(),
               np.abs(lowpass(q[-1, :, :] - q[0, :, :])).mean())
    transposed = np.transpose(q, (1, 0, 2))
    inner = max(np.abs(lowpass(q[:, 1:, :] - q[:, :-1, :])).mean(),
                np.abs(lowpass(transposed[1:, :, :] - transposed[:-1, :, :])).mean())
    return edge / max(inner, 1e-3), edge


def crease_ratio(rgb, sigma=6.0):
    """Видимость «сгиба»: вторая разность через границу замощения против внутренней.

    Отношение ~1 = излом градиента на границе не выделяется среди изгибов самой травы.
    Внутренний эталон берётся максимумом по осям: минимум выбирал вырожденное направление
    и завышал отношение в разы (Пуассон показывал x39 при честном x0.6).
    """
    q = np.round(np.clip(rgb, 0, 1) * 255.0)

    def lowpass(profile):
        return gaussian_filter1d(profile, sigma, axis=0, mode="wrap")

    transposed = np.transpose(q, (1, 0, 2))
    edge = max(
        np.abs(lowpass(q[:, 1, :] - 2.0 * q[:, 0, :] + q[:, -1, :])).mean(),
        np.abs(lowpass(transposed[1, :, :] - 2.0 * transposed[0, :, :]
                       + transposed[-1, :, :])).mean())
    inner = max(
        np.abs(lowpass(q[:, 2:, :] - 2.0 * q[:, 1:-1, :] + q[:, :-2, :])).mean(),
        np.abs(lowpass(transposed[2:, :, :] - 2.0 * transposed[1:-1, :, :]
                       + transposed[:-2, :, :])).mean())
    return edge / max(inner, 1e-3)


def write_png(path, rgb):
    # Палитра 8 bit и JPEG перекомпрессией вносят перепад на границу тайла, поэтому
    # ассет пишется потерянно: 24 бита, максимальное сжатие.
    Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8)).save(
        path, optimize=True, compress_level=9)


def save(name, rgb):
    write_png(os.path.join(OUT, name), rgb)


def save_asset(name, rgb):
    """Пишет итоговый ассет в assets/: генератор — источник истины для этого файла."""
    write_png(os.path.join(ROOT, "assets", name), rgb)


def report(name, rgb):
    luma = rgb @ LUMA_WEIGHTS
    sat = (rgb.max(axis=2) - rgb.min(axis=2)).mean()
    ratio, levels = seam_metrics(rgb)
    print("%-10s luma std %.3f  sat %.3f  seam x%.1f (%.1f/255)  crease x%.2f  lattice %.2f"
          % (name, luma.std(), sat, ratio, levels, crease_ratio(rgb), macro_share(rgb)))


def resize_to(rgb, side):
    img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8))
    return np.asarray(img.resize((side, side), Image.BOX), dtype=np.float64) / 255.0


def tile_at(rgb, pitch):
    """Тайл, уменьшенный целочисленным BOX-фильтром — ровно то же, что делает GPU на
    мипмапе. Некратное уменьшение (LANCZOS/BILINEAR) само рисует сетку по границам,
    и превью начинает врать."""
    if rgb.shape[0] % pitch:
        raise ValueError("pitch %d должен делить размер тайла %d" % (pitch, rgb.shape[0]))
    return resize_to(rgb, pitch)


def mosaic(rgb, pitch, count):
    return np.tile(tile_at(rgb, pitch), (count, count, 1))


def center_crop(rgb, side):
    start = (rgb.shape[0] - side) // 2
    return rgb[start:start + side, start:start + side]


def paste_asset(img, path, size, x, y):
    if not os.path.exists(path):
        return
    sprite = Image.open(path).convert("RGBA").resize((size, size), Image.LANCZOS)
    img.paste(sprite, (x, y), sprite)


def overlay_units(base, unit_px=25, core_px=100):
    """Юниты (25 мировых единиц) и ядро базы (100) поверх замощения — честный масштаб игры."""
    img = Image.fromarray((np.clip(base, 0, 1) * 255).astype(np.uint8)).convert("RGBA")
    names = ("swordman.png", "archer.png", "priest.png", "shieldman.png", "scout.png")
    step = img.width // (len(names) + 1)
    for index, name in enumerate(names):
        paste_asset(img, os.path.join(ROOT, "assets", "transparent", name), unit_px,
                    step * (index + 1) - unit_px // 2, img.height // 2 - unit_px)
    paste_asset(img, os.path.join(ROOT, "assets", "core.png"), core_px,
                img.width // 2 - core_px // 2, int(img.height * 0.10))
    return np.asarray(img.convert("RGB"), dtype=np.float64) / 255.0


def padded(block, margin=6):
    return np.pad(block, ((margin, margin), (margin, margin), (0, 0)))


def side_by_side(blocks):
    height = min(b.shape[0] for b in blocks)
    return np.concatenate([b[:height] for b in blocks], axis=1)


def main():
    size = int(sys.argv[1]) if len(sys.argv) > 1 else 512
    os.makedirs(OUT, exist_ok=True)

    photo = load_photo(size)
    grass = np.clip(flatten_lattice(poisson_tileable(photo)), 0.0, 1.0)

    for name, rgb in (("current", photo), ("grass", grass)):
        save("tile_%s.png" % name, rgb)
        report(name, rgb)

    pitch = size // 4                       # 128 px при тайле 512 — близко к игровым 120
    rows = [side_by_side([center_crop(rgb, pitch * 4) for rgb in (photo, grass)]),
            side_by_side([mosaic(rgb, pitch, 4) for rgb in (photo, grass)])]
    save("compare.png", np.concatenate([padded(r, 4) for r in rows], axis=0))
    print("compare.png: слева исходное фото, справа grass.png; сверху тайл 1:1, снизу замощение 4x4")

    # Лист масштаба: как тайл выглядит на экране при зуме 1 с юнитами поверх.
    views = [overlay_units(mosaic(grass, pitch, 5), unit_px=25, core_px=100)]
    save("scale.png", views[0])
    print("scale.png: замощение 5x5, юнит 25 и ядро 100 мировых единиц")

    save_asset("grass.png", grass)
    print("asset ->", os.path.join(ROOT, "assets", "grass.png"))
    print("sheets ->", OUT)


if __name__ == "__main__":
    main()
