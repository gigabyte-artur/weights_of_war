"""Генератор бесшовной текстуры мягкой белой кирпичной кладки для командной панели.

По аналогии с tools/grass/make_grass.py, но кладка процедурная, а не из фото, и
бесшовность гарантирована самим построением, без пуассоновского замыкания:

  1. раскладка — целое число кирпичей по обеим осям (8 рядов x 4 кирпича),
     нечётные ряды смещены на полкирпича; чётное число рядов замыкает перевязку
     по вертикали, а остаток по модулю ширины кирпича — по горизонтали;
  2. тон каждого кирпича выбирается по его индексу внутри тайла (row, col % 4),
     поэтому кирпич, пересекающий границу тайла, с обеих сторон один и тот же;
  3. весь шум (зерно, пятна, мягкость швов) сглаживается гауссом с mode='wrap' —
     свёртка периодична, шва на границе не возникает.

«Мягкость»: низкий контраст (кладка чуть теплее белого, шов светло-серый),
размытые кромки кирпича и деликатный фасочный рельеф вместо резких линий.

Запуск:  python tools/bricks/make_bricks.py [размер тайла, по умолчанию 512]
Результат: assets/bricks.png и build/bricks_previews/ (тайл, замощение, макет панели).
"""

import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, gaussian_filter1d

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "build", "bricks_previews")
LUMA_WEIGHTS = np.array([0.2126, 0.7152, 0.0722])

ROWS = 8                                                                    # Рядов кирпичей в тайле (чётное — перевязка замыкается).
COLS = 4                                                                    # Кирпичей в ряду (перевязка со смещением на полкирпича).
MORTAR_HALF = 3.0                                                           # Полуширина шва, px тайла.
MORTAR_SOFT = 2.5                                                           # Ширина мягкого перехода шов->кирпич, px.

BRICK_RGB = np.array([0.925, 0.915, 0.895])                                 # Тёплый белый кирпича.
MORTAR_RGB = np.array([0.800, 0.790, 0.775])                                # Светло-серый шва.

# Игровой масштаб: тайл 512 px рисуется в 256 экранных px (кирпич 64x32 px),
# панель шириной 300 px (GameWorld.COMMAND_PANEL_WIDTH).
DRAW_TILE = 256
PANEL_WIDTH = 300
PANEL_HEIGHT = 800


def wrap_blur(field, sigma):
    return gaussian_filter(field, sigma, mode="wrap")


def smoothstep(t):
    t = np.clip(t, 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def make_bricks(size):
    if size % (ROWS * 2) or size % (COLS * 2):
        raise ValueError("размер тайла должен делиться на %d" % (ROWS * COLS * 2))
    bh = size // ROWS
    bw = size // COLS
    rng = np.random.default_rng(20261217)

    yy, xx = np.mgrid[0:size, 0:size]
    row = yy // bh
    offset = (row % 2) * (bw // 2)
    x_in = (xx + offset) % bw                                               # Позиция внутри кирпича (перевязка периодична по X).
    y_in = yy % bh
    col = ((xx + offset) // bw) % COLS

    # Расстояние до ближайшего шва; шов центрирован на границе кирпича.
    dx = np.minimum(x_in, bw - 1 - x_in)
    dy = np.minimum(y_in, bh - 1 - y_in)
    d = np.minimum(dx, dy)
    brick_mask = smoothstep((d - MORTAR_HALF) / MORTAR_SOFT + 0.5)
    brick_mask = wrap_blur(brick_mask, size / 512.0)

    # Свой тон каждого кирпича: яркость и лёгкий тёплый/холодный сдвиг.
    tint = rng.normal(0.0, 0.012, (ROWS, COLS))
    warm = rng.normal(0.0, 0.005, (ROWS, COLS))
    brick_tone = BRICK_RGB[None, None, :] + tint[row, col][..., None]
    brick_tone = brick_tone + warm[row, col][..., None] * np.array([1.0, 0.0, -1.0])

    # Мягкая фаска: свет по верхней и левой кромке, тень по нижней и правой,
    # плюс лёгкое затемнение кирпича у самого шва (аналог ambient occlusion).
    scale = size / 512.0
    bevel = (0.020 * (np.exp(-y_in / (7 * scale)) - np.exp(-(bh - 1 - y_in) / (7 * scale)))
             + 0.010 * (np.exp(-x_in / (7 * scale)) - np.exp(-(bw - 1 - x_in) / (7 * scale))))
    bevel -= 0.018 * np.exp(-np.maximum(d - MORTAR_HALF, 0.0) / (5 * scale))

    # Зерно и крупные пятна — периодичны за счёт wrap-свёртки, амплитуды малы.
    grain = wrap_blur(rng.normal(0.0, 1.0, (size, size)), 0.7 * scale) * 0.010
    mottle = wrap_blur(rng.normal(0.0, 1.0, (size, size)), 18.0 * scale) * 0.010
    surface = brick_tone + (bevel + grain + mottle)[..., None]

    rgb = MORTAR_RGB[None, None, :] * (1.0 - brick_mask[..., None]) + surface * brick_mask[..., None]
    return np.clip(rgb, 0.0, 1.0)


def seam_metrics(rgb, sigma=8.0):
    """(отношение, уровни) видимости шва — метрика из make_grass.py: низкочастотный
    перепад через границу замощения против перепада между соседними строками внутри."""
    q = np.round(np.clip(rgb, 0, 1) * 255.0)

    def lowpass(profile):
        return gaussian_filter1d(profile, sigma, axis=0, mode="wrap")

    edge = max(np.abs(lowpass(q[:, -1, :] - q[:, 0, :])).mean(),
               np.abs(lowpass(q[-1, :, :] - q[0, :, :])).mean())
    transposed = np.transpose(q, (1, 0, 2))
    inner = max(np.abs(lowpass(q[:, 1:, :] - q[:, :-1, :])).mean(),
                np.abs(lowpass(transposed[1:, :, :] - transposed[:-1, :, :])).mean())
    return edge / max(inner, 1e-3), edge


def write_png(path, rgb):
    Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8)).save(
        path, optimize=True, compress_level=9)


def save(name, rgb):
    write_png(os.path.join(OUT, name), rgb)


def resize_to(rgb, side):
    img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8))
    return np.asarray(img.resize((side, side), Image.BOX), dtype=np.float64) / 255.0


def panel_strip(tile):
    """Макет панели 300x800: ровно то замощение с обрезкой крайних плиток, что рисует
    CommandPanel.Show — узор заякорен снизу, верхняя обрезанная плитка показывает
    низ текстуры, правая — её левую часть."""
    drawn = resize_to(tile, DRAW_TILE)
    yy, xx = np.mgrid[0:PANEL_HEIGHT, 0:PANEL_WIDTH]
    src_row = DRAW_TILE - 1 - ((PANEL_HEIGHT - 1 - yy) % DRAW_TILE)
    src_col = xx % DRAW_TILE
    strip = drawn[src_row, src_col]

    img = Image.fromarray((strip * 255).astype(np.uint8))
    draw = ImageDraw.Draw(img)
    # Тёмные элементы панели поверх кладки — проверка контраста (мини-карта и кнопки).
    mx = (PANEL_WIDTH - 250) // 2
    draw.rectangle([mx, 10, mx + 250, 260], fill=(13, 13, 20))
    draw.rectangle([(PANEL_WIDTH - 140) // 2, 280, (PANEL_WIDTH + 140) // 2, 325], fill=(51, 51, 51))
    draw.rectangle([(PANEL_WIDTH - 220) // 2, 335, (PANEL_WIDTH + 220) // 2, 380], fill=(51, 51, 51))
    return np.asarray(img, dtype=np.float64) / 255.0


def main():
    size = int(sys.argv[1]) if len(sys.argv) > 1 else 512
    os.makedirs(OUT, exist_ok=True)

    bricks = make_bricks(size)
    save("tile.png", bricks)

    luma = bricks @ LUMA_WEIGHTS
    ratio, levels = seam_metrics(bricks)
    print("bricks     luma mean %.3f  std %.3f  seam x%.1f (%.1f/255)"
          % (luma.mean(), luma.std(), ratio, levels))

    drawn = resize_to(bricks, DRAW_TILE)
    save("mosaic.png", np.tile(drawn, (3, 3, 1)))
    print("mosaic.png: замощение 3x3 в игровом масштабе (тайл %d px)" % DRAW_TILE)

    save("panel.png", panel_strip(bricks))
    print("panel.png: макет командной панели %dx%d с обрезкой плиток по краям" % (PANEL_WIDTH, PANEL_HEIGHT))

    write_png(os.path.join(ROOT, "assets", "bricks.png"), bricks)
    print("asset ->", os.path.join(ROOT, "assets", "bricks.png"))
    print("sheets ->", OUT)


if __name__ == "__main__":
    main()