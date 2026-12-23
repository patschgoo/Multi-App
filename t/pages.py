"""Draws test pages with known text, photographed at an angle on a desk with uneven light."""
import cv2, numpy as np, sys, json, pathlib
from PIL import Image, ImageDraw, ImageFont
out = pathlib.Path(sys.argv[1]); out.mkdir(exist_ok=True)
T = {
 'letter_en': ["Dear Ms Whitfield,", "thank you for your order of 14 March. The parcel left our", "warehouse in Leeds this morning and should reach you within", "three working days. Your customer number is 40817-26.", "", "The invoice total is 248.90 pounds, payable by bank transfer", "until 30 April. Please quote the number above.", "", "If anything is missing or damaged, call us on 0113 496 0182", "and we will send a replacement free of charge.", "", "Kind regards", "Harold Pemberton, Customer Service"],
 'brief_de': ["Sehr geehrte Frau Müller,", "vielen Dank für Ihre Anfrage vom 3. Mai. Gerne bieten wir", "Ihnen die Überprüfung Ihrer Heizungsanlage zum Preis von", "189,50 Euro an. Darin enthalten sind Anfahrt und Material.", "", "Der nächste freie Termin wäre Dienstag, der 21. Mai, um", "9:30 Uhr. Bitte bestätigen Sie ihn bis spätestens Freitag.", "", "Für Rückfragen erreichen Sie uns täglich außer sonntags", "unter der Nummer 030 5550 1734.", "", "Mit freundlichen Grüßen", "Jörg Schäfer, Gebäudetechnik"],
 'receipt': ["CORNER GROCERY", "Bread          2.40", "Milk 1L        1.15", "Apples 1kg     2.99", "Coffee 500g    7.49", "Cheese         4.25", "Soap           1.80", "TOTAL         20.08", "CASH          25.00", "CHANGE         4.92"],
 'small': ["Section 4. The tenant keeps the rooms in good order and reports damage without delay.", "Section 5. Repairs up to 75 euros per case are paid by the tenant, at most 300 euros a year.", "Section 6. Pets other than small animals need the written consent of the landlord.", "Section 7. The deposit of 1,350 euros is returned within six months after moving out.", "Section 8. Notice must be given in writing three months before the end of a month.", "Section 9. Changes to this contract are only valid when both sides have signed them.", "Section 10. Should one section be void, the other sections remain in force."] * 3,
}
rng = np.random.default_rng(7)
def font(sz, bold=False): return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf' % ('-Bold' if bold else ''), sz)
truth = {}
W, H = 3000, 4000
light = {'even': 0, 'shadow': 1, 'dim': 2}
n = 0
for name, lines in T.items():
    sz = 26 if name == 'small' else 44
    page = Image.new('RGB', (1654, 2339), (250, 249, 245)); d = ImageDraw.Draw(page); y = 170
    if name == 'receipt': page = Image.new('RGB', (1000, 1500), (250, 249, 246)); d = ImageDraw.Draw(page); y = 120; f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf', 50)
    else: f = font(sz)
    for l in lines: d.text((120, y), l, font=f, fill=(28, 28, 34)); y += int(sz * 1.9)
    if name == 'letter_en': d.rectangle((1250, 1700, 1500, 1950), fill=(200, 60, 50)); d.ellipse((900, 1700, 1150, 1950), fill=(40, 110, 190))
    pg = np.array(page); ph, pw = pg.shape[:2]
    for lt, k in light.items():
        n += 1
        small = rng.integers(0, 40, (H // 40, 60), dtype=np.uint8)
        wood = cv2.resize(small, (W, H), interpolation=cv2.INTER_CUBIC)
        scene = np.empty((H, W, 3), np.uint8)
        for c, base in enumerate((92, 64, 44)): scene[..., c] = cv2.add(wood, base)
        s = min(W * .78 / pw, H * .78 / ph); w2, h2 = pw * s / 2, ph * s / 2
        q = np.float32([[-w2, -h2], [w2, -h2], [w2, h2], [-w2, h2]]) * 1.0
        a = np.deg2rad(rng.uniform(-7, 7)); R = np.float32([[np.cos(a), -np.sin(a)], [np.sin(a), np.cos(a)]])
        q = q @ R.T + [W / 2, H / 2] + rng.uniform(-90, 90, (4, 2)); q = q.astype(np.float32)
        M = cv2.getPerspectiveTransform(np.float32([[0, 0], [pw, 0], [pw, ph], [0, ph]]), q)
        warped = cv2.warpPerspective(pg, M, (W, H), flags=cv2.INTER_AREA)
        mask = cv2.warpPerspective(np.full((ph, pw), 255, np.uint8), M, (W, H))
        scene[mask > 127] = warped[mask > 127]
        if k == 1 and name != 'small':   # a thumb holding the page
            cv2.ellipse(scene, (60, 2400), (330, 120), 8, 0, 360, (214, 160, 130), -1, cv2.LINE_AA)
        if k:   # light falls off from one corner (drawn at quarter size)
            yy, xx = np.mgrid[0:H // 4, 0:W // 4]
            g = (255 - (110 if k == 1 else 60) * (xx / (W / 4) * .6 + yy / (H / 4) * .4) - (0 if k == 1 else 90)).astype(np.uint8)
            if k == 1: g[:, (W // 8):] = (g[:, (W // 8):] * .8).astype(np.uint8); g = cv2.GaussianBlur(g, (61, 61), 0)
            g = cv2.resize(g, (W, H), interpolation=cv2.INTER_LINEAR)
            scene = cv2.multiply(scene, cv2.merge([g, g, g]), scale=1 / 255)
        noise = rng.integers(0, 13, (H, W, 1), dtype=np.uint8)
        scene = cv2.subtract(cv2.add(scene, np.repeat(noise, 3, 2)), (6, 6, 6, 0))
        fn = f'gen_{name}_{lt}.jpg'
        cv2.imwrite(str(out / fn), cv2.cvtColor(scene, cv2.COLOR_RGB2BGR), [cv2.IMWRITE_JPEG_QUALITY, 90])
        truth[fn] = {'text': '\n'.join(l for l in lines if l), 'corners': (q / [W, H]).round(4).tolist()}
json.dump(truth, open(sys.argv[2], 'w'), ensure_ascii=False, indent=1)
