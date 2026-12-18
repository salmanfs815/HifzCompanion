"""Frame raw app screenshots for the Play Store listing.

Each raw screenshot (1080x2160, from the release build on an emulator) goes in
play-store/screenshots/raw/. This puts it on the green background in a rounded
frame with a soft shadow, under a two-line headline, and writes a 1080x1920 PNG
of the same name to play-store/screenshots/.

    python play-store/frame_screenshots.py

Needs Pillow and the Calibri Bold font (Windows).
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HEADLINES = {
    "01-dashboard": ("Your daily revision,", "planned for you"),
    "02-review": ("Rate each page", "in seconds"),
    "03-weekly-summary": ("Your week", "at a glance"),
    "04-statistics": ("See how strong", "your hifz is"),
    "05-activity": ("Every review logged,", "and easy to correct"),
    "06-setup-plan": ("A plan sized", "to your hifz"),
    "07-settings": ("Tune the schedule", "to your routine"),
    "08-intro": ("Private and offline.", "No account needed."),
}

SIZE = (1080, 1920)
BACKGROUND = (23, 92, 53)
TEXT = (243, 240, 229)
FONT = "C:/Windows/Fonts/calibrib.ttf"
FONT_SIZE = 72
FIRST_LINE_TOP = 128  # top of the first line's capitals
LINE_PITCH = 83
SCREEN_TOP, SCREEN_BOTTOM = 340, 1900
RADIUS = 40


def frame(raw: Image.Image, lines: tuple[str, str]) -> Image.Image:
    out = Image.new("RGB", SIZE, BACKGROUND)
    height = SCREEN_BOTTOM - SCREEN_TOP
    width = round(raw.width * height / raw.height)
    left = (SIZE[0] - width) // 2
    box = (left, SCREEN_TOP, left + width, SCREEN_BOTTOM)

    # Soft shadow, a little stronger below the screen.
    shadow = Image.new("L", SIZE, 0)
    ImageDraw.Draw(shadow).rounded_rectangle(
        (box[0], box[1] + 10, box[2], box[3] + 10), RADIUS, fill=120)
    shadow = shadow.filter(ImageFilter.GaussianBlur(20))
    out.paste((0, 0, 0), (0, 0), shadow)

    mask = Image.new("L", (width, height), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, width - 1, height - 1), RADIUS, fill=255)
    out.paste(raw.convert("RGB").resize((width, height), Image.LANCZOS), box[:2], mask)

    draw = ImageDraw.Draw(out)
    font = ImageFont.truetype(FONT, FONT_SIZE)
    cap_top = font.getbbox("H", anchor="ls")[1]  # negative: capital height above the baseline
    for i, line in enumerate(lines):
        baseline = FIRST_LINE_TOP - cap_top + i * LINE_PITCH
        draw.text((SIZE[0] / 2, baseline), line, font=font, fill=TEXT, anchor="ms")
    return out


def main() -> None:
    folder = Path(__file__).parent / "screenshots"
    for name, lines in HEADLINES.items():
        raw = Image.open(folder / "raw" / f"{name}.png")
        frame(raw, lines).save(folder / f"{name}.png", optimize=True)
        print(f"{name}.png")


if __name__ == "__main__":
    main()
