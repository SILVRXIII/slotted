#!/usr/bin/env python3
"""Tiny z-buffer software renderer to sanity-check generated models (label UV orientation, shading).
usage: python3 preview_render.py <models dir> <out.png>"""
import glob, math, sys
import numpy as np
import trimesh
from PIL import Image, ImageDraw

S = 220

def test_label(w=256, h=256):
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        c = int(255 * y / h)
        d.line([(0, y), (w, y)], fill=(230, 80 + c // 3, 40 + c // 2))
    d.rectangle([0, 0, w - 1, h // 5], fill=(30, 30, 160))  # blue band marks the TOP of the image
    d.text((w // 3, h // 2), "LABEL", fill=(255, 255, 255))
    return np.asarray(img).astype(np.float32) / 255


def render(path, tex):
    scene = trimesh.load(path)
    img = np.full((S, S, 3), 0.07, np.float32)
    zb = np.full((S, S), -1e9, np.float32)
    ry, rx = math.radians(-28), math.radians(10)
    Ry = np.array([[math.cos(ry), 0, math.sin(ry)], [0, 1, 0], [-math.sin(ry), 0, math.cos(ry)]])
    Rx = np.array([[1, 0, 0], [0, math.cos(rx), -math.sin(rx)], [0, math.sin(rx), math.cos(rx)]])
    R = Rx @ Ry
    light = np.array([0.3, 0.5, 1.0]); light /= np.linalg.norm(light)
    for node in scene.graph.nodes_geometry:
        tf, gname = scene.graph[node]
        g = scene.geometry[gname]
        v = (g.vertices @ R.T)
        n = g.vertex_normals @ R.T
        uv = getattr(g.visual, "uv", None)
        mat = g.visual.material
        base = np.array(getattr(mat, "baseColorFactor", [200, 200, 200, 255])[:3], np.float32)
        if base.max() > 1.5:
            base = base / 255
        is_label = node == "Label"
        px = (v[:, 0] * 0.8 + 0.5) * S
        py = (0.5 - v[:, 1] * 0.8) * S
        for f in g.faces:
            a, b, c = f
            x0, x1, x2 = px[a], px[b], px[c]; y0, y1, y2 = py[a], py[b], py[c]
            area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
            if area >= 0:  # back-facing (screen y is flipped, so CCW front faces give negative area)
                continue
            minx, maxx = int(max(min(x0, x1, x2), 0)), int(min(max(x0, x1, x2) + 1, S))
            miny, maxy = int(max(min(y0, y1, y2), 0)), int(min(max(y0, y1, y2) + 1, S))
            if minx >= maxx or miny >= maxy:
                continue
            xs, ys = np.meshgrid(np.arange(minx, maxx) + 0.5, np.arange(miny, maxy) + 0.5)
            w0 = ((x1 - xs) * (y2 - ys) - (x2 - xs) * (y1 - ys)) / area
            w1 = ((x2 - xs) * (y0 - ys) - (x0 - xs) * (y2 - ys)) / area
            w2 = 1 - w0 - w1
            m = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
            if not m.any():
                continue
            z = w0 * v[a, 2] + w1 * v[b, 2] + w2 * v[c, 2]
            sub = zb[miny:maxy, minx:maxx]
            m &= z > sub
            nn = w0[..., None] * n[a] + w1[..., None] * n[b] + w2[..., None] * n[c]
            shade = np.clip((nn @ light) / np.linalg.norm(nn, axis=-1), 0, 1)
            if is_label and uv is not None:
                u = w0 * uv[a, 0] + w1 * uv[b, 0] + w2 * uv[c, 0]
                t = w0 * uv[a, 1] + w1 * uv[b, 1] + w2 * uv[c, 1]
                # trimesh flips V on import (to OpenGL convention), so flip back to glTF's top-left origin
                tx = np.clip((u * tex.shape[1]).astype(int), 0, tex.shape[1] - 1)
                ty = np.clip(((1 - t) * tex.shape[0]).astype(int), 0, tex.shape[0] - 1)
                col = tex[ty, tx]
            else:
                col = np.broadcast_to(base, xs.shape + (3,))
            out = col * (0.3 + 0.7 * shade[..., None])
            img[miny:maxy, minx:maxx][m] = out[m]
            sub[m] = z[m]
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))


if __name__ == "__main__":
    files = sorted(glob.glob(sys.argv[1] + "/*.glb"))
    tex = test_label()
    cols = 5; rows = math.ceil(len(files) / cols)
    sheet = Image.new("RGB", (cols * S, rows * (S + 16)), (18, 18, 18))
    d = ImageDraw.Draw(sheet)
    for i, f in enumerate(files):
        im = render(f, tex)
        x, y = (i % cols) * S, (i // cols) * (S + 16)
        sheet.paste(im, (x, y + 16))
        d.text((x + 6, y + 2), f.split("/")[-1], fill=(220, 220, 220))
    sheet.save(sys.argv[2])
