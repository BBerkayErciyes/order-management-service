"""Runs a few API calls against a fresh dev stack and draws them as docs/demo.gif.

The output is what the API returned. Tokens and signatures are never drawn.
Needs Pillow and a monospace font: python scripts/record-demo.py [font.ttf]
"""
import json
import sys
import urllib.request

from PIL import Image, ImageDraw, ImageFont

BASE_URL = "http://localhost:8080/api"
FONT = ImageFont.truetype(sys.argv[1] if len(sys.argv) > 1 else "C:/Windows/Fonts/CascadiaMono.ttf", 17)
WIDTH, HEIGHT, PADDING, LINE = 1000, 520, 20, 25
BACKGROUND, TEXT, COMMENT, PROMPT, RESULT = "#0d1117", "#e6edf3", "#8b949e", "#3fb950", "#79c0ff"

token = None
lines, frames, durations = [], [], []


def call(method, path, body=None, headers=None):
    request = urllib.request.Request(BASE_URL + path, method=method, data=json.dumps(body).encode() if body else None)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    for name, value in (headers or {}).items():
        request.add_header(name, value)
    with urllib.request.urlopen(request, timeout=10) as response:
        return json.load(response)


def frame(milliseconds):
    image = Image.new("RGB", (WIDTH, HEIGHT), BACKGROUND)
    draw = ImageDraw.Draw(image)
    for i, parts in enumerate(lines):
        x = PADDING
        for text, color in parts:
            draw.text((x, PADDING + i * LINE), text, font=FONT, fill=color)
            x += draw.textlength(text, font=FONT)
    frames.append(image.quantize(32, dither=Image.Dither.NONE))
    durations.append(milliseconds)


def comment(text):
    lines.append([("# " + text, COMMENT)])
    frame(900)


def command(text):
    lines.append([])
    for end in range(0, len(text) + 1, 4):
        lines[-1] = [("> ", PROMPT), (text[:end], TEXT)]
        frame(60)
    lines[-1] = [("> ", PROMPT), (text, TEXT)]
    frame(400)


def result(data, *fields):
    lines.append([("  " + json.dumps({f: data[f] for f in fields if f in data}), RESULT)])


token = call("POST", "/auth/login", {"email": "customer@test.com", "password": "123456"})["accessToken"]

comment("Logged in as a demo customer. Two products are in stock")
command("GET /api/products")
products = call("GET", "/products")["content"][:2]
for product in products:
    result(product, "id", "name", "price", "stockQuantity")
frame(2000)

comment("Order one of each, and send the same request twice")
order = {"items": [{"productId": p["id"], "quantity": 1} for p in products]}
for _ in range(2):
    command("POST /api/orders   Idempotency-Key: order-42")
    placed = call("POST", "/orders", order, {"Idempotency-Key": "order-42"})
    result(placed, "id", "status", "totalPrice")
    frame(1300)

comment("One order, and the stock went down once")
command(f"GET /api/products/{products[0]['id']}")
result(call("GET", f"/products/{products[0]['id']}"), "name", "stockQuantity")
frame(2000)

comment("Pay at the mock provider, which sends a signed webhook")
command("POST /api/dev/payments/{reference}")
result(call("POST", f"/dev/payments/{placed['payment']['reference']}"), "webhookStatus")
frame(1500)

comment("Who changed the order?")
command(f"GET /api/orders/{placed['id']}/history")
for change in call("GET", f"/orders/{placed['id']}/history"):
    result(change, "from", "to", "changedBy")
frame(5000)

frames[0].save("docs/demo.gif", save_all=True, append_images=frames[1:], duration=durations, loop=0, optimize=True)
print(f"docs/demo.gif: {len(frames)} frames, {sum(durations) / 1000:.0f} s, {len(lines)} lines")
