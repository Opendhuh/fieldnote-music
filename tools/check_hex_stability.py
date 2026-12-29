"""Check the DOCK spindle and the composited view, including content outside WebGL.

Requires Playwright, Chromium and Pillow. Use --fallback to exercise CSS metal.
An Android WebView can have different compositor behaviour, so also check a device.
"""
import argparse
from io import BytesIO
import os
import shutil

from PIL import Image
from playwright.sync_api import sync_playwright
from check_hex_flip import ORIGIN, asset


# Do not infer stability from the corners: in perspective the front corner is
# meant to move. The two ends of the physical spindle and the zoom must stay put.
SWEEP = """step=>{
 const low=[Infinity,Infinity,Infinity,Infinity,Infinity]
 const high=low.map(n=>-n)
 let error=0,localError=0
 const marker=document.createElement('i')
 marker.style.cssText='position:absolute;left:63px;top:183px;width:0;height:0;pointer-events:none'
 for(let yaw=-180;yaw<=180;yaw+=step){
  dock.spin(yaw)
  drawDevice()
  const {x,y,scale,R}=scene
  const project=([u,v,z])=>{
    const k=scale*focal/(focal+apothem-z)
    return [w/2+x+u*k,h/2+y+v*k]
  }
  const sample=[scale,...project(transform(R,0,body.halfHeight,0)),
                      ...project(transform(R,0,-body.halfHeight,0))]
  sample.forEach((v,i)=>{
   low[i]=Math.min(low[i],v)
   high[i]=Math.max(high[i],v)
  })
  if(yaw%10===0){
   for(const plane of walls.filter(el=>el.shown)){
    // Compare a point on a real DOM face with its physical mount in the shell.
    const i=+plane.dataset.face
    const f=frames[i]
    plane.append(marker)
    const b=marker.getBoundingClientRect()
    const local=f.z.map((n,j)=>n*f.height+f.x[j]*(f.cx+(63-f.ox)*f.scale)
                                      +f.y[j]*(f.cy+(183-f.oy)*f.scale))
    const [px,py]=project(transform(R,...local))
    error=Math.max(error,Math.hypot(px-b.left,py-b.top))
    // A grazing plane a fraction of a pixel wide has a nearly singular
    // inverse. Check its display error above and test touch in usable views.
    if(dot(f.z,[R[2],R[5],R[8]])>.3){
     const [u,v]=projectHand({x:b.left,y:b.top},i)
     localError=Math.max(localError,Math.abs(u-63),Math.abs(v-183))
    }
   }
  }
 }
 marker.remove()
 return {delta:high.map((n,i)=>n-low[i]),error,localError}
}"""

# Optical probes use the actual DOM, clock art and control plate. A successful
# gl.readPixels() on the housing cannot detect the blank layers seen on Android.
POINTS = """yaw=>{
 dock.spin(yaw)
 drawDevice()
 deskScreen.update(!!caps[0].shown,true)
 const {R,scale,x,y}=scene
 const grid=(i,rx,ry)=>{
  const points=[],f=frames[i]
  for(let row=-8;row<=8;row++)for(let col=-9;col<=9;col++){
    const local=f.z.map((n,j)=>n*f.height+
       f.x[j]*(f.cx+col*rx*f.scale/9)+f.y[j]*(f.cy+row*ry*f.scale/8))
    const [a,b,c]=transform(R,...local)
    const k=scale*focal/(focal+apothem-c)
    points.push([w/2+x+a*k,h/2+y+b*k])
  }
  return points
 }
 const key=get('[data-station=up]').getBoundingClientRect()
 const panels=[],titles=[]
 for(let i=0;i<6;i++){
  const f=frames[i]
  if(!allFaces[i].shown||dot(f.z,[R[2],R[5],R[8]])<=.49)continue
  panels.push(grid(i,104,143))
  const title=views[i].querySelector('.panehead b').getBoundingClientRect()
  titles.push([title.left,title.top,title.right,title.bottom])
 }
 return {panels,titles,top:caps[0].shown?grid(6,140,125):[],
         key:[key.left+key.width*.15,key.top+key.height*.4]}
}"""


def check_pixels(view, name, angles):
    for angle in angles:
        points = view.evaluate(POINTS, angle)
        picture = Image.open(BytesIO(view.screenshot(scale="css"))).convert("RGB")

        def sample(p):
            return picture.getpixel((int(p[0]), int(p[1])))

        if name != "TAPE":
            assert points["panels"] and points["top"], ("missing display", name, angle)
        for panel, bounds in zip(points["panels"], points["titles"]):
            tint = sum(r > b + 13 and r > 90 for r, _, b in map(sample, panel))
            assert tint > .36 * len(panel), ("missing panel", name, angle, tint)
            # Read contrast in the actual title, independently of its backlight.
            dark, bright = picture.crop(bounds).getchannel("R").getextrema()
            assert bright - dark > 24, ("missing title", name, angle, dark, bright)
        if points["top"]:
            top = list(map(sample, points["top"]))
            assert sum(r > 65 for r, _, _ in top) > len(top) * .21, ("desk", name, angle)
        assert sample(points["key"])[0] > 145, ("missing platform", name, angle)


def exercise(browser, fallback, dpr):
    view = browser.new_page(viewport={"width": 393, "height": 788}, device_scale_factor=dpr,
                            is_mobile=True, has_touch=True)
    errors = []
    view.on("pageerror", lambda e: errors.append(str(e)))
    view.route("**/*", asset)
    view.goto(ORIGIN + "index.html")
    view.evaluate("""()=>{
        nativeReduced=true
        library()
        accounts()
        queue()
        days=Array.from({length:7},(_,i)=>({counts:Array(24).fill(i),date:'2026-12-'+(22+i),rows:[]}))
        calendar()
        s.shell='#25262a'
        s.finish=4
        refreshFinish()
        dock.land()
    }""")
    assert view.evaluate("!!gpu") != fallback
    for i, name in enumerate(("HEX", "CUBE", "TAPE")):
        if i:
            view.evaluate("dock.swap(1)")
        assert view.evaluate("body.name") == name
        result = view.evaluate(SWEEP, 1 if fallback else 5)
        assert max(result["delta"]) < .001, (name, result)
        assert result["error"] < .01 and result["localError"] < .06, (name, result)
        # Cover head-on and grazing angles, especially either side of a handover.
        angles = sorted(set(range(-180, 180, 12)) | {-61, -59, -46, -44, -1, 0, 1, 44, 46, 89, 90, 91})
        check_pixels(view, name, angles)
        print(f"{name} · {len(angles)} composited frames, spindle stable, "
              f"projection error {result['error']:.4f}px")
    assert not errors, errors
    view.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fallback", action="store_true")
    parser.add_argument("--dpr", type=float, default=1)
    args = parser.parse_args()
    with sync_playwright() as pw:
        chromium = pw.chromium.launch(
            executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"),
            args=["--disable-webgl"] if args.fallback else ["--enable-unsafe-swiftshader"],
        )
        exercise(chromium, args.fallback, args.dpr)
        chromium.close()
