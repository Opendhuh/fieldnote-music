"""Measure HEX panel changes and rotation of a fixed material sample.

Run python tools/check_hex_optics.py. Pass --reference to report the same
measurements on another checkout's assets/hex directory first. Absolute
brightness depends on the GPU. Compare results on the same device only.
"""
import argparse
import os
from pathlib import Path
import shutil
from playwright.sync_api import sync_playwright
import check_hex_flip as renderer


PROBE = """finish=>{
    const gl=shellCanvas.getContext('webgl')
    if(!gl||!gpu)throw Error("WebGL required for this check")
    nativeReduced=true
    if(typeof dock!=='undefined')dock.show(false)
    s.finish=finish
    s.shell='#bdc1c9'
    resolution=1
    resize()
    refreshFinish()
    const samples=[],metal=[],edge=[],prev=[],alpha=[]
    let peak=0,opacity=0
    const pixels=new Uint8Array(w*h*4)
    for(let yaw=0;yaw<=56;yaw++){
        q=Y(yaw)
        lastPose=''
        drawDevice()
        if(gl.drawingBufferWidth!==w||gl.drawingBufferHeight!==h)throw Error('expected DPR 1')
        // WebGL may discard earlier buffers. Read in the same task as the draw.
        gl.readPixels(0,0,w,h,gl.RGBA,gl.UNSIGNED_BYTE,pixels)
        if(gl.getError()!==gl.NO_ERROR)throw Error('readback failed')
        for(let y=-16;y<16;y+=2)for(let x=-16;x<16;x+=2){
            if(pixels[((h/2+y)*w+w/2+x)*4+3]<241)throw Error('shell gap at '+yaw)
        }
        // 0.9.1 animated an independent backlight over a grey panel. The
        // new screen is opaque and only the shading of the glass changes.
        const next=typeof glows==='undefined' ? 1-Number(walls[1].overlay.style.opacity)
                                              : Number(glows[1].style.opacity)
        if(yaw)peak=Math.max(peak,Math.abs(next-opacity))
        opacity=next
        // Track the same 66 physical positions on the two thin window rails.
        const {R,scale,x,y}=scene
        for(let j=0;j<66;j++){
            const [u,v,z]=transform(R,(j%2?1:-1)*139.4,5+(Math.floor(j/2)-17)*10,apothem)
            const k=scale*focal/(focal+apothem-z)
            const sx=Math.floor(w/2+x+u*k),sy=Math.floor(h/2-y-v*k)
            const at=(sy*w+sx)*4,value=pixels[at+1],coverage=pixels[at+3]
            if(yaw){
                const delta=Math.abs(value-prev[j])
                samples.push(delta)
                // MSAA samples at the outer silhouette can be mixed with the
                // transparent canvas. Keep those in the total but report apart.
                const group=coverage===255&&alpha[j]===255?metal:edge
                group.push(delta)
            }
            prev[j]=value
            alpha[j]=coverage
        }
    }
    function metrics(values){
        values.sort((a,b)=>a-b)
        const n=values.length
        return {n,mean:values.reduce((a,b)=>a+b,0)/Math.max(1,n),p95:values[Math.floor(n*.95)]||0}
    }
    return {peak,total:metrics(samples),metal:metrics(metal),edge:metrics(edge)}
}"""


def measure(browser, assets, reference=False):
    original = renderer.ASSETS
    view = browser.new_page(viewport={"width": 360, "height": 740}, device_scale_factor=1,
                            is_mobile=True, has_touch=True)
    try:
        renderer.ASSETS = assets
        view.route("**/*", renderer.asset)
        view.goto(renderer.ORIGIN + "index.html")
        print("Reference" if reference else "Current", "  rail green delta (0–255)  /  panel opacity step")
        for i, name in enumerate(("brushed", "oxide", "blast", "paint", "gloss", "mirror")):
            sample = view.evaluate(PROBE, i)
            values = []
            for group in ("total", "metal", "edge"):
                data = sample[group]
                values.append(f"{group} {data['n']:4} × mean {data['mean']:5.2f}, p95 {data['p95']:3}")
            print(f"{name:8}  {'  /  '.join(values)}  /  peak {sample['peak']:.3f}")
            assert sample["metal"]["n"] > 0
            if not reference:
                # Bound the panel light modulation independently of the metal sheen.
                assert 0 < sample["peak"] <= .025, sample
    finally:
        view.close()
        renderer.ASSETS = original


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", type=Path, help="previous local assets/hex directory")
    args = parser.parse_args()
    with sync_playwright() as pw:
        chromium = pw.chromium.launch(
            executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"),
            args=["--enable-unsafe-swiftshader"],
        )
        if args.reference:
            measure(chromium, args.reference.resolve(), reference=True)
        measure(chromium, renderer.ASSETS)
        chromium.close()
