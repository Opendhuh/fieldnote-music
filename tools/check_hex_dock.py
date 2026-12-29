"""Offline integration checks for the three DOCK housings and eight page stacks.

Run python tools/check_hex_dock.py [--fallback]. Only local assets and a
synthetic Android message port are used. No account, player or network needed.
"""
import argparse
import json
import os
import shutil
import time
from playwright.sync_api import sync_playwright
from check_hex_flip import asset, ORIGIN


def exercise(browser, hardware):
    page = browser.new_page(viewport={"width": 393, "height": 820}, has_touch=True, is_mobile=True)
    page.set_default_timeout(30_000)
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.route("**/*", asset)
    ev = page.evaluate

    def wait(expr, seconds=12):
        deadline = time.monotonic() + seconds
        while not ev(expr):
            if errors or time.monotonic() > deadline:
                raise AssertionError((expr, errors, ev("[dock.mode,body.key,s.face,events.slice(-3)]")))
            page.wait_for_timeout(50)

    def post(name, value):
        ev("([key,v])=>sendNative(key,v)", [name, value])

    def status(playing, position=68000):
        post("status", dict(id=7, duration=227000, position=position, source="TEST",
                            title="Fieldnote", artist="Player", playing=playing, loop="LIST"))

    def latest_pose():
        return json.loads(ev("events.filter(e=>e.startsWith('pose|')).at(-1).slice(5)"))

    def open_page(saved=None):
        page.goto(ORIGIN + "index.html")
        ev("""() => {
           window.events=[]
           const channel=new MessageChannel()
           channel.port1.onmessage=e=>events.push(e.data)
           window.sendNative=(k,v)=>channel.port1.postMessage(k+'|'+JSON.stringify(v))
           window.postMessage('hex', 'https://hex.local', [channel.port2])
        }""")
        wait("events[0]==='ready|'")
        post("reduce", True)
        if saved:
            post("pose", saved)
        post("library", {"accounts": [], "favorites": 2, "local": 3})
        post("queue", {"rows": [], "offset": 0, "total": 0})
        post("visible", True)
        status(False)
        wait("foreground && reduced.matches && s.index===7")
        assert ev("!!gpu") == hardware

    def center(selector):
        box = page.locator(selector).first.bounding_box(timeout=4_000)
        assert box, (selector, ev("[body.key,s.face,dock.mode]"))
        return (box["x"] + box["width"] / 2, box["y"] + box["height"] / 2)

    def tap(selector):
        x, y = center(selector)
        page.touchscreen.tap(x, y)

    def swipe(selector, dx, dy):
        x, y = center(selector)
        page.mouse.move(x, y)
        page.mouse.down()
        page.mouse.move(x + dx, y + dy, steps=6)
        page.mouse.up()

    def turn(a, b):
        ev("([a,b])=>{q=Q(X(a),Y(b));drawDevice();wake()}", [a, b])

    def bank(i):
        tap(f'[data-bank="0"][data-screen="{i}"]')
        wait(f"s.face==={i} && allFaces[{i}].shown")

    def model(i):
        return f"dock.parked && !dock.busy && body.id==={i}"

    def action(key):
        return f'[data-station="{key}"]'

    def stowed():
        wait("""dock.mode==='air' && !dock.visible && get('.station').hidden &&
                get('.station').inert && !get('.station').getClientRects().length &&
                !get('.seat-keys').getClientRects().length""")

    def check_recall():
        # The old switch strip must have no hit area, even after recreation.
        wait("events.filter(e=>e.startsWith('pose|')).at(-1)?.includes('\\\"visible\\\":false')")
        saved = latest_pose()
        open_page(saved)
        stowed()
        assert ev("hitsCase({x:w/2,y:h/2}) && !hitsCase({x:40,y:55})")
        page.touchscreen.tap(40, 55)
        pointer = page.context.new_cdp_session(page)

        def touch(kind, *points):
            pointer.send("Input.dispatchTouchEvent", {
                "type": "touch" + kind,
                "touchPoints": [dict(x=x, y=y, id=i+1) for i, (x, y) in enumerate(points)]
            })

        touch("Start", (40, 55))
        touch("Cancel")
        touch("Start", (40, 55))
        touch("Start", (40, 55), (280, 55))
        page.wait_for_timeout(575)
        touch("End")
        stowed()
        touch("Start", (40, 55))
        touch("Move", (88, 55))
        page.wait_for_timeout(575)
        touch("End")
        stowed()
        # Backgrounding a held touch must not summon the pad on return.
        touch("Start", (40, 55))
        post("visible", False)
        wait("!foreground")
        touch("Cancel")
        post("visible", True)
        wait("foreground")
        page.wait_for_timeout(575)
        stowed()
        touch("Start", (40, 55))
        wait(model(0))
        touch("End")
        assert not ev("events.some(e=>/^(play|prev|next|move|seek|panel|entry)\\|/.test(e))")
        assert ev("!get('.station').inert && !get('.station').hidden")
        pointer.detach()
        # Undo the intentional drag but keep the selected finish and paint.
        open_page(saved)
        print("  hidden pad, cold restore, hold, cancel, drag, pinch and interruption OK")

    try:
        open_page()
        original = ev("q")
        # A short touch or cancelled press must not force upright alignment.
        tap(action("down"))
        swipe(action("down"), 45, 1)
        page.wait_for_timeout(545)
        assert ev("dock.mode==='air'") and ev("q") == original
        page.mouse.move(*center(action("down")))
        page.mouse.down()
        wait(model(0))
        page.mouse.up()
        tap(action("paint"))
        hex_color = ev("s.shell")
        tap(action("coat"))
        hex_finish = ev("s.finish")
        tap(action("up"))
        stowed()
        assert ev("q") == original
        check_recall()
        assert ev("[s.shell,s.finish]") == [hex_color, hex_finish]
        print("  recall, cancellation, home orientation and launch OK")
        # An untouched landing and one deliberately rotated on the platter
        # have different launch poses, including after process recreation.
        ev("dock.land()")
        wait("JSON.parse(events.filter(e=>e.startsWith('pose|')).at(-1).slice(5)).rack.parked")
        open_page(latest_pose())
        wait(model(0))
        tap(action("up"))
        wait("dock.mode==='air'")
        assert ev("q.every((x,i)=>Math.abs(x-rest[i])<1e-6)")
        ev("dock.land()")
        swipe(".mainkey", 65, 0)
        wait("events.filter(e=>e.startsWith('pose|')).length>=3")
        rotated = latest_pose()
        assert rotated["rack"]["parked"] and rotated["q"] != original
        open_page(rotated)
        wait(model(0))
        tap(action("up"))
        wait("dock.mode==='air'")
        assert ev("q.every((x,i)=>Math.abs(x-Q(X(-16),Y(dock.yaw))[i])<1e-6)")
        print("  parked orientation and cold relaunch OK")
        # Make a hidden diary editor and an already scrolled library page.
        turn(0, -120)
        post("flip3", dict(face=3, id=77, depth=1, rev=1, title="日记", rows=[
            dict(k="input", t="草稿", id="body", value="", multi=True, submit="保存", a=1)]))
        wait("document.querySelector('.fx-field')!==null")
        tap(".fx-field")
        page.keyboard.insert_text("保留内容|draft")
        turn(0, 60)
        post("flip0", dict(face=0, id=99, depth=1, rev=1, title="日推", rows=[
            dict(k="row", t=f"记录{i}", a=i) for i in range(25)]))
        wait("allFaces[0].querySelector('.fx-scroll')!==null")
        scroll = ev("allFaces[0].querySelector('.fx-scroll').scrollTop=164")
        ev("dock.land()")
        swipe(action("coat"), -65, 0)
        wait(model(1))
        assert ev("s.shell") != hex_color
        tap(action("paint"))
        lime_change = ev("s.shell")
        tap(action("up"))
        turn(0, 0)
        bank(0)
        assert ev("allFaces[0].querySelector('.fx-scroll').scrollTop") == scroll
        bank(3)
        assert ev("get('.fx-field').value") == "保留内容|draft"
        for i in (4, 2, 5, 1):
            bank(i)
        turn(-90, 0)
        wait("s.face===6 && caps[0].shown")
        turn(90, 0)
        wait("s.face===7 && caps[1].shown")
        turn(0, 0)
        assert ev("s.index===7 && s.elapsed===68 && new Set(banks[1]).size===4")
        print("  CUBE, side keys, end caps, scroll and draft persistence OK")
        ev("dock.land()")
        tap(action("next"))
        wait(model(2))
        tap(action("up"))
        turn(0, 0)
        for i in (0, 1, 2, 3, 4, 5, 6, 7, 1):
            bank(i)
        assert ev("allFaces[0].querySelector('.fx-scroll').scrollTop") == scroll
        assert ev("get('.fx-field').value") == "保留内容|draft"
        # Ray inversion follows the same mount as a real on-screen tap.
        tap(".bar")
        wait("events.some(cmd=>cmd.startsWith('seek|7:'))")
        progress = int(ev("events.filter(e=>e.startsWith('seek|')).at(-1).split(':')[1]"))
        assert 110000 < progress < 117000, progress
        tap(".mainkey")
        wait("events.includes('play|')")
        assert ev("events.filter(e=>/^(next|prev|entry|move|play|seek)\\|/.test(e)).length") == 2
        ev("dock.land()")
        tap(action("paint"))
        tape_color = ev("s.shell")
        tap(action("prev"))
        wait(model(1))
        assert ev("s.shell") == lime_change
        tap(action("prev"))
        wait(model(0))
        assert ev("[s.shell,s.finish]") == [hex_color, hex_finish]
        tap(action("prev"))
        wait(model(2))
        assert ev("s.shell") == tape_color
        wait("events.filter(e=>e.startsWith('pose|')).at(-1)?.includes('\\\"model\\\":2')")
        saved = latest_pose()
        assert len(json.dumps(saved, ensure_ascii=False)) <= 768
        open_page(saved)
        wait(model(2))
        assert ev("s.shell") == tape_color
        print("  TAPE, all banks, transport, profiles and cold restore OK")
        # Resize in place. A button must be visible, large enough to tap,
        # and never end up under a projected screen or a transparent old mesh.
        for width, height in [(320, 600), (820, 390), (720, 1024), (393, 820)]:
            page.set_viewport_size(dict(width=width, height=height))
            wait(f"w==={width} && h==={height} && !anim")
            assert ev("""() => all('.seat-keys button').filter(el=>el.offsetWidth).every(el=>{
              const b=el.getBoundingClientRect()
              const hit=document.elementFromPoint(b.x+b.width/2,b.y+b.height/2)
              return b.width>=34 && b.height>=39 && b.x>0 && b.bottom<h &&
                     hit?.closest('button')===el
            })"""), (width, height)
        post("reduce", False)
        wait("!reduced.matches && !anim")
        status(True)
        wait("s.playing && !!anim && !!get('.hub').style.transform")
        before = ev("get('.hub').style.transform")
        wait(f"get('.hub').style.transform!=={json.dumps(before)}")
        status(False, 179000)
        wait("!s.playing && !anim && get('.tape-timer b').textContent==='−00:48'")
        post("reduce", True)
        wait("reduced.matches")
        tap(action("up"))
        turn(0, 0)
        play_count = ev("events.filter(e=>e==='play|').length")
        tap(".cassette")
        wait(f"events.filter(e=>e==='play|').length==={play_count + 1}")
        print("  compact/landscape/tablet layouts, idle stop and cassette clock OK")
        bank(5)
        tap("[data-finish=more]")
        wait("events.includes('panel|5:MACHINE')")
        post("flip5", dict(face=5, id=88, depth=1, rev=1, title="机身", rows=[dict(k="controls")]))
        wait("!!get('[data-gear=pad]')")
        stowed()
        tap("[data-gear=dock]")
        wait(model(2))
        tap("[data-gear=dock]")
        stowed()
        tap("[data-gear=pad]")
        wait("dock.visible && !get('.station').hidden")
        tap("[data-gear=dock]")
        wait(model(2))
        tap("[data-gear=pad]")
        wait("!dock.visible && dock.mode==='air'")
        tap("[data-gear=pad]")
        print("  hardware menu and hidden base OK")
        # Ignore repeated commands while the motor is running. A hidden WebView
        # must be able to settle deterministically with no running frame loop.
        post("reduce", False)
        wait("!reduced.matches")
        ev("()=>{dock.land();dock.swap(-1);dock.launch()}")
        wait(model(2))
        ev("()=>{dock.swap(-1);dock.swap(-1);dock.launch()}")
        wait(model(1))
        ev("dock.launch()")
        post("visible", False)
        wait("!foreground && !anim && dock.mode==='air'")
        stowed()
        ev("events.splice(0)")
        post("visible", True)
        wait("foreground && events.some(e=>e==='face|'+s.face)")
        post("reduce", True)
        wait("reduced.matches && !anim")
        # Sweep every case through a complete turn. At each pose the visible
        # panel must agree with the inverse hit test and GL must cover the
        # projected centre. Sampling the RGBA frame is test-only.
        for case in (1, 2, 0):
            result = ev("""() => {
              const gl=gpu?shellCanvas.getContext('webgl'):null
              const px=new Uint8Array(4), invalid=[]
              const a=area.getBoundingClientRect()
              const dims=[shellCanvas.width,shellCanvas.height]
              for(let angle=0; angle<360; angle+=5){
                q=Q(X(-21),Y(angle));drawDevice()
                const {R,scale,x,y}=scene
                if(!Number.isFinite(x+y+scale)||scale<=0)invalid.push('pose'+angle)
                for(let i=0;i<8;i++)if(allFaces[i].shown){
                  const f=frames[i]
                  const [u,v,z]=transform(R,...f.z.map((n,j)=>n*f.height+f.x[j]*f.cx+f.y[j]*f.cy))
                  const k=scale*focal/(focal+apothem-z)
                  const point={x:a.x+a.width/2+x+u*k,y:a.y+a.height/2+y+v*k}
                  const [ox,oy]=projectHand(point,i)
                  if(!(Math.hypot(ox-f.ox,oy-f.oy)<.01))invalid.push('ray'+angle+':'+i)
                }
                if(!gl)continue
                const [W,H]=dims
                if(shellCanvas.width!==W||shellCanvas.height!==H)invalid.push('resize'+angle)
                gl.readPixels((.5+x/w)*W,(.5-y/h)*H,1,1,gl.RGBA,gl.UNSIGNED_BYTE,px)
                if(px[3]!==255||gl.getError())invalid.push('shell'+angle)
              }
              return [body.id,invalid]
            }""")
            assert result == [case, []], result
            if case:
                ev("()=>{dock.land();dock.swap(1);dock.launch()}")
        print("  3 x 360 degrees, shell coverage and projection OK")
        if hardware:
            post("reduce", False)
            wait("!reduced.matches")
            ev("""() => {
              dock.land()
              dock.stepToEnd()
              dock.swap(1)
              dock.stepToEnd()
              dock.launch()
              dock.stepToEnd()
              resolution=1
              slow=stable=budgetAfter=0
              hand={kind:'turn'}
              for(let k=0;k<150;k++)frameBudget(.04)
              window.whileTurning = resolution
              cancelGesture()
            }""")
            assert ev("whileTurning===1")
            steps = ev("""() => {
              resolution=1
              slow=stable=0
              const ratings=[]
              for(const interval of [.04,.04,.04,.016,.016,.016]) {
                budgetAfter=0
                for(let j=0;j<330;j++)frameBudget(interval)
                ratings.push(resolution)
              }
              return ratings
            }""")
            assert steps == [.82, .64, .64, .82, 1, 1], steps
            if ev("!!shellCanvas.getContext('webgl').getExtension('WEBGL_lose_context')"):
                ev("""() => {
                  window.ext=shellCanvas.getContext('webgl').getExtension('WEBGL_lose_context')
                  ext.loseContext()
                }""")
                wait("!gpu && !!get('.backup')")
                page.wait_for_timeout(180)
                ev("ext.restoreContext()")
                wait("!!gpu && !get('.backup')")
        assert not errors, errors
        print("  animated swaps, interruptions and rendering OK")
    except Exception:
        print("Errors:", errors)
        print(ev("[events.slice(-4),dock.mode,body.key,s.face]"))
        raise
    finally:
        page.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fallback", action="store_true")
    args = parser.parse_args()
    with sync_playwright() as pw:
        chromium = pw.chromium.launch(
            executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"),
            args=["--disable-webgl"] if args.fallback else ["--enable-unsafe-swiftshader"],
        )
        exercise(chromium, not args.fallback)
        chromium.close()
        print("DOCK OK", "fallback" if args.fallback else "WebGL")
