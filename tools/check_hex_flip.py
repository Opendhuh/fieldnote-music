"""Offline smoke test for the bundled HEX renderer. Requires Playwright Python and Chromium.

Run python tools/check_hex_flip.py. Set CHROMIUM to use a particular local browser.
A synthetic message port replaces Android. No account, stream or network is used.
"""
import os
import shutil
from pathlib import Path

from playwright.sync_api import sync_playwright


ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets/hex"
ORIGIN = "https://hex.local/"


def asset(route):
    name = route.request.url.removeprefix(ORIGIN)
    if "/" in name or not (ASSETS / name).is_file():
        route.abort()
    else:
        route.fulfill(path=ASSETS / name)


def exercise(browser, gpu):
    view = browser.new_page(viewport={"width": 393, "height": 820}, has_touch=True, is_mobile=True)
    errors = []
    view.on("pageerror", lambda e: errors.append(str(e)))
    view.route("**/*", asset)
    view.goto(ORIGIN + "index.html")
    view.evaluate("""() => {
      window.events = []
      const channel = new MessageChannel()
      channel.port1.onmessage = event => events.push(event.data)
      window.packet = ([key, value]) => channel.port1.postMessage(key + '|' + JSON.stringify(value))
      window.postMessage('hex', 'https://hex.local', [channel.port2])
    }""")

    def wait(expression):
        # The Android CSP disables eval, so keep condition polling outside the page.
        for _ in range(80):
            if view.evaluate(expression):
                return
            view.wait_for_timeout(75)
        raise AssertionError((expression, errors, view.evaluate("events.slice(-8)")))

    def post(key, value):
        view.evaluate("args => packet(args)", [key, value])

    def turn(face):
        x, y = ((0, (1 - face) * 60) if face < 6 else (-90 if face == 6 else 90, 0))
        rotation = view.evaluate("a => Q(X(a[0]),Y(a[1]))", [x, y])
        post("pose", dict(q=rotation, scale=1.2, shell="#ff491d", finish=1, color=0, soft=False))
        wait(f"s.face === {face}")

    def screen(face, ident, rows, depth=1, rev=1):
        post(f"flip{face}", dict(id=ident, face=face, title="测试", rows=rows,
                                 rev=rev, depth=depth if ident else 0, scroll=""))

    def seated():
        wait("!document.querySelector('.rotating')")

    def tap(selector):
        box = view.locator(selector).first.bounding_box()
        assert box, selector
        view.touchscreen.tap(box["x"] + box["width"] / 2, box["y"] + box["height"] / 2)

    wait("events[0] === 'ready|'")
    if gpu:
        assert view.evaluate("!!gpu"), "WebGL unavailable, use --fallback for the simplified shell"
    post("visible", True)
    post("library", dict(daily=False, pulse=False, local=0, favorites=0, accounts=[]))
    post("queue", dict(rows=[], offset=0, total=0))
    post("reduce", False)
    turn(0)
    original = view.evaluate("q")
    tap("[data-do=DAILY]")
    wait("events.includes('panel|0:DAILY')")
    songs = [dict(k="song", t=f"测试 {i}", src="NCM", d="演示", a=2*i, menu=2*i+1)
             for i in range(31)]
    screen(0, 11, [dict(k="text", t="载入中")])
    screen(0, 11, songs, rev=2)
    wait("events.includes('seat|0')")
    seated()
    wait("document.querySelectorAll('.fx-menu').length===31")
    assert original == view.evaluate("q")
    tap(".fx-menu")
    wait("events.includes('action|11:2:1:')")

    # A swipe along a recessed list must never move the housing.
    box = view.locator(".fx-scroll").bounding_box()
    pointer = view.context.new_cdp_session(view)
    x, y = box["x"] + box["width"] / 2, box["y"] + box["height"] * .83
    for i in range(7):
        pointer.send("Input.dispatchTouchEvent", {
            "type": "touchStart" if i == 0 else "touchMove",
            "touchPoints": [{"x": x, "y": y - 11*i, "id": 1}],
        })
    view.wait_for_timeout(130)
    pointer.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})
    wait("document.querySelector('.fx-scroll').scrollTop > 45")
    offset = view.evaluate("document.querySelector('.fx-scroll').scrollTop")
    assert original == view.evaluate("q")
    screen(0, 12, [dict(k="text", t="<img src='test'>")], depth=2)
    wait("!!document.querySelector('.fx-text')")
    seated()
    assert not view.locator(".fx-page img").count()
    tap(".fx-back")
    wait("events.includes('prevPage|0:12')")
    screen(0, 11, songs, rev=3)
    wait("document.querySelectorAll('.fx-menu').length===31")
    seated()
    assert abs(offset - view.evaluate("document.querySelector('.fx-scroll').scrollTop")) <= 1

    post("reduce", True)
    turn(3)
    form = [dict(k="input", id="body", t="正文", value="", multi=True, submit="保存", a=1)]
    screen(3, 13, form)
    wait("!!document.querySelector('.fx-field')")
    assert not view.locator(".rotating").count()
    tap(".fx-field")
    view.keyboard.insert_text("a|b:c")
    screen(3, 13, [dict(k="section", t="日记")] + form, rev=2)
    wait("!!document.querySelector('.fx-section')")
    for i in (1, 2, 4, 5, 6, 7):
        turn(i)
        screen(i, 20+i, [dict(k="row", t="查看", a=2)])
        wait(f"""!!document.querySelector('[data-face="{i}"] .fx-page')""")
    assert view.locator(".fx-page").count() == 8
    turn(3)
    tap(".fx-submit")
    wait("events.includes('action|13:2:1:a|b:c')")
    turn(0)
    assert abs(offset - view.evaluate("document.querySelector('.fx-scroll').scrollTop")) <= 1
    assert not errors, errors
    view.close()


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fallback", action="store_true", help="Disable WebGL")
    args = parser.parse_args()
    with sync_playwright() as pw:
        chromium = pw.chromium.launch(
            executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"),
            args=["--disable-webgl"] if args.fallback else ["--enable-unsafe-swiftshader"],
        )
        exercise(chromium, not args.fallback)
        chromium.close()
        print("HEX FLIP OK", "fallback" if args.fallback else "WebGL")
