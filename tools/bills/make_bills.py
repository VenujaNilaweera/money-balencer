"""Draws 40 made-up bills and "photographs" them: tilted, blurred, shaded, faded, crumpled.

    pip install pillow numpy opencv-python-headless
    python3 tools/bills/make_bills.py
    python3 tools/bills/make_bills.py unseen   # other shops, wording and damage, to check honestly

The photos and their right answers go to app/src/androidTest/assets/bills, where TextReaderTest
reads them on a phone or emulator. The same bills come out each time.
"""
import pathlib
import random
import sys

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/androidTest/assets/bills"
F = "/usr/share/fonts/truetype/"
FONTS = [F + p for p in (
    "liberation/LiberationMono-Regular.ttf", "dejavu/DejaVuSansMono.ttf", "liberation/LiberationSans-Regular.ttf",
    "liberation/LiberationMono-Bold.ttf", "jetbrains-mono/JetBrainsMono-Medium.ttf",
)]
SHOPS = [
    ("KEELLS SUPER", "EGGS LARGE 10S|MILK 1L|SAMBA RICE 5KG|SUGAR 1KG|KIST JAM 500G|TISSUE ROLL"),
    ("CARGILLS FOOD CITY", "CREAM CRACKER|TEA 200G|YOGHURT|RED ONIONS|CHICKEN 1KG|SUNLIGHT SOAP"),
    ("SAMAN STORES", "BREAD|DHAL 500G|COCONUT OIL|MATCHES|SOYA MEAT"),
    ("SAMPATH HOTEL", "CHICKEN KOTTU|PLAIN TEA|EGG ROLL|WATER 500ML"),
    ("PIZZA HUT", "PAN PIZZA LARGE|GARLIC BREAD|PEPSI 1.5L"),
    ("LANKA IOC", "PETROL 92 OCTANE"),
    ("UNION CHEMISTS", "PANADOL 500MG|VITAMIN C|BANDAGE"),
    ("SARASAVI BOOKSHOP", "CR BOOK 160P|BLUE PEN|RULER 30CM|GLUE STICK"),
    ("NO LIMIT", "LADIES BLOUSE|SOCKS 3 PACK|T SHIRT M"),
    ("PERERA & SONS", "FISH BUN|CHOCOLATE CAKE|ICED COFFEE"),
]
LABELS = ["NET TOTAL", "TOTAL", "Grand Total", "Total Amount", "BALANCE DUE", "NET AMOUNT", "Total Rs."]
CHANGE, EXTRA, SEED = "CHANGE", [], 1000
UNSEEN = "unseen" in sys.argv
if UNSEEN:
    SHOPS = [
        ("ARPICO SUPERCENTRE", "BASMATI 5KG|TOOTHPASTE|DETERGENT 1KG|NOODLES 5PK"),
        ("ROYAL BAKERY", "MALU PAAN|BUTTER CAKE|KIMBULA BANIS|SEENI SAMBOL BUN"),
        ("HEALTHGUARD PHARMACY", "CETIRIZINE 10MG|COUGH SYRUP|FACE MASK 50S"),
        ("BURGER KING", "WHOPPER MEAL|FRIES REG|COLA MED"),
        ("CEYPETCO FILLING STATION", "LANKA PETROL 95|ENGINE OIL 1L"),
        ("NILWALA RESTAURANT", "FRIED RICE|DEVILLED CHICKEN|LIME JUICE|HOPPERS X4"),
        ("ODEL", "LINEN SHIRT|LEATHER BELT"),
        ("RATHNA HARDWARE", "BULB 9W LED|EXTENSION CORD|PAINT BRUSH 2IN"),
        ("CAFE KUMBUK", "FLAT WHITE|AVOCADO TOAST|BROWNIE"),
        ("SOFTLOGIC GLOMARK", "CHEESE 200G|APPLES 1KG|ORANGE JUICE"),
        ("STUDENT PHOTOCOPY CENTRE", "COPIES A4 X120|SPIRAL BINDING"),
    ]
    LABELS = ["Amount Payable", "BILL TOTAL", "TOTAL DUE", "Net Payable", "GRAND TOTAL (LKR)", "Total Payable", "TOTAL LKR",
              "To Pay", "INVOICE TOTAL"]
    CHANGE, EXTRA, SEED = "BALANCE", [("Total Savings", "85.00"), ("Loyalty Points", "1240"), ("Total Qty", "7")], 9000
MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split()
DATES = [
    lambda y, m, d: f"{d:02}/{m:02}/{y}", lambda y, m, d: f"{y}-{m:02}-{d:02}", lambda y, m, d: f"{d:02}-{m:02}-{y % 100:02}",
    lambda y, m, d: f"{d:02} {MONTHS[m - 1]} {y}", lambda y, m, d: f"{d:02}.{m:02}.{y}", lambda y, m, d: f"{MONTHS[m - 1]} {d}, {y}",
    lambda y, m, d: f"{y}/{m:02}/{d:02}", lambda y, m, d: f"{d:02}-{MONTHS[m - 1].upper()}-{y}",
]
TIMES = [
    lambda h, m: f"{h:02}:{m:02}:{(h * m) % 60:02}", lambda h, m: f"{h:02}:{m:02}",
    lambda h, m: f"{(h - 1) % 12 + 1}:{m:02} {'PM' if h >= 12 else 'AM'}",
    lambda h, m: f"{(h - 1) % 12 + 1:02}:{m:02}{'pm' if h >= 12 else 'am'}",
]


def bill(r, n):
    """Returns the printed rows, as (left, right, size) or a centred string, and the right answers."""
    shop, items = SHOPS[n % len(SHOPS)]
    chosen = r.sample(items.split("|"), r.randint(1, len(items.split("|"))))
    prices = [r.randint(4, 260) * 10 for _ in chosen]
    y, m, d = r.choice([(2026, 12, r.randint(13, 28)), (2026, 11, r.randint(1, 30)), (2026, 12, r.randint(1, 12))])
    h, mi = r.randint(7, 21), r.randint(0, 59)
    date, time = DATES[n % len(DATES)](y, m, d), TIMES[n % len(TIMES)](h, mi)
    money = lambda v: f"{v:,.2f}" if n % 5 != 3 else f"{v}/="
    subtotal, discount = sum(prices), (r.randint(1, 9) * 10 if n % 3 == 0 and sum(prices) > 200 else 0)
    total, paid = subtotal - discount, ((subtotal // 1000) + 1) * 1000
    layout = n % 4

    rows = [(shop, 1.5), r.choice(["No 12, Galle Road, Colombo 03", "Main Street, Matara", "245 Kandy Road, Kadawatha"]), "Tel: 011 2303 500"]
    if layout == 0:
        rows += [(f"Date: {date}", f"Time: {time}"), ("Bill No: 0045231", "Cashier: 07"), "-" * 32]
        rows += [(i, money(p)) for i, p in zip(chosen, prices)]
    elif layout == 1:
        rows += ["TAX INVOICE", (f"{date} {time}", ""), "=" * 32, ("ITEM", "AMOUNT")]
        for i, p in zip(chosen, prices):
            rows += [(i, ""), (f"   1 x {money(p)}", money(p))]
    elif layout == 2:
        rows += [("Invoice", f"#{r.randint(1000, 99999)}"), "-" * 32] + [(f"1 {i}", money(p)) for i, p in zip(chosen, prices)]
    else:
        rows += [(date, time), ""] + [(i, f"{money(p)}") for i, p in zip(chosen, prices)]
    rows.append("-" * 32)
    if discount:
        rows += [("Sub Total", money(subtotal)), ("Discount", money(discount))]
    label = LABELS[n % len(LABELS)]
    rows.append((label, money(total), 1.25 if n % 2 else 1))
    if n % 3 != 1:
        rows += [("CASH", money(paid)), (CHANGE, money(paid - total))]
    else:
        rows += [("VISA ****4821", money(total))]
    rows += [("No of items", str(len(chosen)))]
    if EXTRA:
        rows.append(r.choice(EXTRA))
    if layout == 2:
        rows += [(date, time)]
    rows += ["", "Thank you, come again!", "Open daily 8.00 AM to 10.00 PM"]
    return rows, (total * 100, f"{y}-{m:02}-{d:02}", f"{h:02}:{mi:02}", shop)


def paper(rows, font, ink):
    width, size = 760, 30
    image = Image.new("L", (width, 60 + len(rows) * 46 + 60), 250)
    draw, y = ImageDraw.Draw(image), 50
    for row in rows:
        scale = 1.0
        if isinstance(row, tuple) and isinstance(row[-1], float | int):
            *row, scale = row
        face = ImageFont.truetype(font, int(size * scale))
        parts = [row] if isinstance(row, str) else list(row)
        if len(parts) == 1:
            text = parts[0]
            while draw.textlength(text, face) > width - 60 and text:
                text = text[:-1]
            draw.text(((width - draw.textlength(text, face)) / 2, y), text, ink, face)
        else:
            draw.text((36, y), parts[0], ink, face)
            draw.text((width - 36 - draw.textlength(parts[1], face), y), parts[1], ink, face)
        y += int(44 * max(1, scale * 0.95))
    return np.array(image.crop((0, 0, width, min(image.height, y + 40))))


def photo(sheet, r, n, rng):
    """Lays the paper on a table and takes a hand-held picture of it."""
    h, w = sheet.shape
    if n % 6 == 5:  # creased: rows wave a little
        shift = 5 * np.sin(np.arange(w) / w * np.pi * 2)
        ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
        sheet = cv2.remap(sheet, xs, ys + shift.astype(np.float32), cv2.INTER_LINEAR, borderValue=250)
    W, H = 1500, max(2000, int(h * 1.5))
    scale = min(W * 0.8 / w, H * 0.85 / h)
    cx, cy, pw, ph = W / 2, H / 2, w * scale / 2, h * scale / 2
    corners = np.array([[-pw, -ph], [pw, -ph], [pw, ph], [-pw, ph]])
    a = np.radians(r.uniform(-9, 9) if n % 4 == 1 else r.uniform(-3, 3))
    corners = corners @ np.array([[np.cos(a), np.sin(a)], [-np.sin(a), np.cos(a)]]) + [cx, cy]
    corners += rng.uniform(-28, 28, (4, 2))  # seen from a slight angle
    move = cv2.getPerspectiveTransform(np.float32([[0, 0], [w, 0], [w, h], [0, h]]), np.float32(corners))
    table = np.full((H, W), r.randint(70, 150), np.uint8)
    mask = cv2.warpPerspective(np.full((h, w), 255, np.uint8), move, (W, H))
    seen = np.where(mask > 128, cv2.warpPerspective(sheet, move, (W, H)), table).astype(np.float32)
    light = np.linspace(1, r.uniform(0.55, 0.95), W)[None, :] * np.linspace(1, r.uniform(0.7, 1), H)[:, None]
    seen *= light
    if n % 5 == 2:  # a hand's shadow
        seen[int(H * 0.45):, : int(W * 0.5)] *= 0.62
    if n % 7 in (3, 6):
        seen = cv2.GaussianBlur(seen, (0, 0), r.uniform(1.4, 2.4))
    seen += rng.normal(0, r.uniform(2, 8), seen.shape)
    return cv2.cvtColor(np.clip(seen, 0, 255).astype(np.uint8), cv2.COLOR_GRAY2BGR)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    answers = []
    for n in range(40):
        r, rng = random.Random(SEED + n), np.random.default_rng(SEED + n)
        rows, answer = bill(r, n)
        ink = 120 if n % 8 == 4 else 30  # some thermal paper has faded
        picture = photo(paper(rows, FONTS[n % len(FONTS)], ink), r, n, rng)
        cv2.imwrite(str(OUT / f"{n:02}.jpg"), picture, [cv2.IMWRITE_JPEG_QUALITY, 72])
        answers.append("|".join(map(str, (f"{n:02}.jpg", *answer))))
    (OUT / "answers.txt").write_text("\n".join(answers) + "\n")


main()
