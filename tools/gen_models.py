#!/usr/bin/env python3
"""
Generates the 3D cartridge / disc models used by Slotted's shelf view.

Every model is a binary glTF (.glb) with these node names, which the app relies on:
  Label  - the sticker / printed surface. Material "Label" has a placeholder baseColor
           texture that the app swaps for the game's art at runtime.
  Shell  - the plastic body. The app may tint it via baseColorFactor.
  Accent - grip ridges and trim (optional).
  Under  - disc underside / rim (discs only).
  Hub    - disc centre ring (discs only).

Units: models are normalised so the largest of width/height is 1.0, centred on the origin,
facing +Z (front = +Z, up = +Y), which is what the renderer expects.

Also writes ModelSpecs.kt so the Kotlin side knows each model's label aspect ratio.

You can replace any model with your own: export a .glb with a node and material named
"Label" (with a baseColor texture) and drop it at <ROM root>/_models/<model name>.glb.

usage: python3 gen_models.py <assets/models dir> <ModelSpecs.kt path> [preview.png]
"""
import io, json, math, struct, sys
import numpy as np
from PIL import Image

# ---------------------------------------------------------------- geometry helpers

def rounded_polygon(points, radii, seg=8):
    """Convex polygon (CCW) with each corner filleted. Returns (pts Nx2, normals Nx2)."""
    n = len(points)
    pts, nrm = [], []
    P = [np.array(p, float) for p in points]
    for i in range(n):
        p0, p1, p2 = P[i - 1], P[i], P[(i + 1) % n]
        r = radii[i] if isinstance(radii, (list, tuple)) else radii
        a = p1 - p0; a /= np.linalg.norm(a)
        b = p2 - p1; b /= np.linalg.norm(b)
        na = np.array([a[1], -a[0]])  # outward normal of incoming edge (CCW polygon)
        nb = np.array([b[1], -b[0]])
        if r <= 1e-6:
            n_avg = na + nb; n_avg /= np.linalg.norm(n_avg)
            pts.append(p1); nrm.append(n_avg)
            continue
        cos_t = np.clip(np.dot(-a, b), -1, 1)
        theta = math.acos(cos_t)  # interior angle
        t = r / math.tan(theta / 2)
        center = p1 - na * r - a * t  # center sits r inside incoming edge, t before corner
        ang0 = math.atan2(na[1], na[0])
        ang1 = math.atan2(nb[1], nb[0])
        while ang1 < ang0:
            ang1 += 2 * math.pi
        for k in range(seg + 1):
            ang = ang0 + (ang1 - ang0) * k / seg
            d = np.array([math.cos(ang), math.sin(ang)])
            pts.append(center + d * r); nrm.append(d)
    return np.array(pts), np.array(nrm)


def rect_pts(x, y, w, h):
    return [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]


class Mesh:
    def __init__(self):
        self.pos, self.nrm, self.uv, self.idx = [], [], [], []

    def add_vertex(self, p, n, uv=(0, 0)):
        self.pos.append(p); self.nrm.append(n); self.uv.append(uv)
        return len(self.pos) - 1

    def tri(self, a, b, c):
        self.idx += [a, b, c]

    def empty(self):
        return not self.idx


def extrude_shell(mesh, pts, nrm, depth, bevel):
    h = depth / 2
    n = len(pts)
    inner = pts - nrm * bevel
    # front face (inset), fan from centroid
    c = inner.mean(axis=0)
    ci = mesh.add_vertex((c[0], c[1], h), (0, 0, 1))
    f = [mesh.add_vertex((p[0], p[1], h), (0, 0, 1)) for p in inner]
    for i in range(n):
        mesh.tri(ci, f[i], f[(i + 1) % n])
    # back face
    cb = mesh.add_vertex((c[0], c[1], -h), (0, 0, -1))
    bk = [mesh.add_vertex((p[0], p[1], -h), (0, 0, -1)) for p in inner]
    for i in range(n):
        mesh.tri(cb, bk[(i + 1) % n], bk[i])
    # side walls
    sf = [mesh.add_vertex((p[0], p[1], h - bevel), (q[0], q[1], 0)) for p, q in zip(pts, nrm)]
    sb = [mesh.add_vertex((p[0], p[1], -h + bevel), (q[0], q[1], 0)) for p, q in zip(pts, nrm)]
    for i in range(n):
        j = (i + 1) % n
        mesh.tri(sb[i], sb[j], sf[j]); mesh.tri(sb[i], sf[j], sf[i])
    # front bevel ring
    s2 = 1 / math.sqrt(2)
    of = [mesh.add_vertex((p[0], p[1], h - bevel), (q[0] * s2, q[1] * s2, s2)) for p, q in zip(pts, nrm)]
    inf = [mesh.add_vertex((p[0], p[1], h), (q[0] * s2, q[1] * s2, s2)) for p, q in zip(inner, nrm)]
    for i in range(n):
        j = (i + 1) % n
        mesh.tri(of[i], of[j], inf[j]); mesh.tri(of[i], inf[j], inf[i])
    # back bevel ring
    ob = [mesh.add_vertex((p[0], p[1], -h + bevel), (q[0] * s2, q[1] * s2, -s2)) for p, q in zip(pts, nrm)]
    ib = [mesh.add_vertex((p[0], p[1], -h), (q[0] * s2, q[1] * s2, -s2)) for p, q in zip(inner, nrm)]
    for i in range(n):
        j = (i + 1) % n
        mesh.tri(ib[i], ib[j], ob[j]); mesh.tri(ib[i], ob[j], ob[i])


def flat_label(mesh, x, y, w, h, r, z):
    pts, _ = rounded_polygon(rect_pts(x, y, w, h), r, seg=6)
    c = pts.mean(axis=0)
    def uv(p):
        return ((p[0] - x) / w, 1 - (p[1] - y) / h)
    ci = mesh.add_vertex((c[0], c[1], z), (0, 0, 1), uv(c))
    v = [mesh.add_vertex((p[0], p[1], z), (0, 0, 1), uv(p)) for p in pts]
    for i in range(len(v)):
        mesh.tri(ci, v[i], v[(i + 1) % len(v)])


def box(mesh, x0, y0, z0, x1, y1, z1):
    faces = [
        ((0, 0, 1), [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]),
        ((0, 0, -1), [(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)]),
        ((1, 0, 0), [(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)]),
        ((-1, 0, 0), [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)]),
        ((0, 1, 0), [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)]),
        ((0, -1, 0), [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]),
    ]
    for n, quad in faces:
        v = [mesh.add_vertex(p, n) for p in quad]
        mesh.tri(v[0], v[1], v[2]); mesh.tri(v[0], v[2], v[3])


def annulus(mesh, r0, r1, z, up, seg, uv_r=None):
    nz = 1 if up else -1
    ring0, ring1 = [], []
    for k in range(seg):
        a = 2 * math.pi * k / seg
        for r, ring in ((r0, ring0), (r1, ring1)):
            x, y = r * math.cos(a), r * math.sin(a)
            uv = (x / (2 * uv_r) + 0.5, 0.5 - y / (2 * uv_r)) if uv_r else (0, 0)
            ring.append(mesh.add_vertex((x, y, z), (0, 0, nz), uv))
    for k in range(seg):
        j = (k + 1) % seg
        if up:
            mesh.tri(ring0[k], ring1[k], ring1[j]); mesh.tri(ring0[k], ring1[j], ring0[j])
        else:
            mesh.tri(ring0[k], ring1[j], ring1[k]); mesh.tri(ring0[k], ring0[j], ring1[j])


def cylinder_wall(mesh, r, z0, z1, seg, outward):
    s = 1 if outward else -1
    lo, hi = [], []
    for k in range(seg):
        a = 2 * math.pi * k / seg
        c, sn = math.cos(a), math.sin(a)
        lo.append(mesh.add_vertex((r * c, r * sn, z0), (s * c, s * sn, 0)))
        hi.append(mesh.add_vertex((r * c, r * sn, z1), (s * c, s * sn, 0)))
    for k in range(seg):
        j = (k + 1) % seg
        if outward:
            mesh.tri(lo[k], lo[j], hi[j]); mesh.tri(lo[k], hi[j], hi[k])
        else:
            mesh.tri(lo[k], hi[j], lo[j]); mesh.tri(lo[k], hi[k], hi[j])

# ---------------------------------------------------------------- model definitions (mm)

def hexrgb(h):
    h = h.lstrip('#')
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]


def cart(name, outline, radii, depth, label, shell, accent=None, ridges=(), bevel=1.2, rough=0.55):
    """label = (x, y, w, h, r); ridges = list of (x0, y0, x1, y1, height)."""
    pts, nrm = rounded_polygon(outline, radii)
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    cx, cy = (lo + hi) / 2
    scale = 1 / max(hi - lo)
    meshes = {"Shell": Mesh(), "Label": Mesh(), "Accent": Mesh()}
    extrude_shell(meshes["Shell"], pts, nrm, depth, bevel)
    lx, ly, lw, lh, lr = label
    flat_label(meshes["Label"], lx, ly, lw, lh, lr, depth / 2 + 0.15)
    for x0, y0, x1, y1, hgt in ridges:
        box(meshes["Accent"], x0, y0, depth / 2 - 0.2, x1, y1, depth / 2 + hgt)
    mats = {
        "Shell": dict(color=hexrgb(shell), metallic=0.0, rough=rough),
        "Label": dict(color=[1, 1, 1], metallic=0.0, rough=0.62, texture=True),
        "Accent": dict(color=hexrgb(accent or shell), metallic=0.0, rough=rough + 0.1),
    }
    xf = lambda p: ((p[0] - cx) * scale, (p[1] - cy) * scale, p[2] * scale)
    return dict(name=name, kind="CART", meshes=meshes, mats=mats, xf=xf, aspect=lw / lh)


def disc(name, diameter, hole, hub, under, rim=None, thick=2.4, label_r0=0.36):
    R = diameter / 2
    seg = 96
    meshes = {"Label": Mesh(), "Hub": Mesh(), "Under": Mesh()}
    h = thick / 2
    annulus(meshes["Label"], R * label_r0, R, h, True, seg, uv_r=R)
    annulus(meshes["Hub"], hole, R * label_r0, h, True, seg)
    annulus(meshes["Under"], hole, R, -h, False, seg)
    cylinder_wall(meshes["Under"], R, -h, h, seg, True)
    cylinder_wall(meshes["Hub"], hole, -h, h, seg, False)
    mats = {
        "Label": dict(color=[1, 1, 1], metallic=0.0, rough=0.5, texture=True),
        "Hub": dict(color=hexrgb(hub), metallic=0.3, rough=0.35),
        "Under": dict(color=hexrgb(under), metallic=1.0 if under != "#151515" else 0.2, rough=0.18),
    }
    scale = 1 / diameter
    xf = lambda p: (p[0] * scale, p[1] * scale, p[2] * scale)
    return dict(name=name, kind="DISC", meshes=meshes, mats=mats, xf=xf, aspect=1.0)


def ridge_rows(x0, x1, y0, y1, count, thick, height):
    step = (y1 - y0) / max(count - 1, 1)
    return [(x0, y0 + i * step - thick / 2, x1, y0 + i * step + thick / 2, height) for i in range(count)]


MODELS = [
    cart("nes", rect_pts(0, 0, 120, 133), [3, 3, 3, 3], 17,
         (12, 50, 96, 74, 2), "#8e8e8e", "#6c6c6c",
         ridges=ridge_rows(14, 106, 9, 37, 7, 1.6, 1.0)),
    cart("snes", rect_pts(0, 0, 128, 108), [4, 4, 12, 12], 20,
         (15, 40, 98, 56, 3), "#bdbdb8", "#8f8f8b",
         ridges=[(8, 6, 120, 12, 1.2)]),
    cart("n64", [(12, 0), (104, 0), (116, 42), (116, 75), (0, 75), (0, 42)], [4, 4, 3, 5, 5, 3], 18,
         (13, 36, 90, 33, 2), "#3c3c40", "#2a2a2e",
         ridges=ridge_rows(26, 90, 7, 25, 5, 1.4, 0.8)),
    cart("gb", [(0, 0), (57, 0), (57, 58), (50, 65), (0, 65)], [3, 3, 1, 1, 3], 8,
         (5, 7, 47, 43, 2), "#9c9ca4", "#7e7e86",
         ridges=ridge_rows(6, 44, 55, 61, 3, 0.9, 0.5), bevel=0.8),
    cart("gbc", [(0, 0), (57, 0), (57, 58), (50, 65), (0, 65)], [3, 3, 1, 1, 3], 8,
         (5, 7, 47, 43, 2), "#2a2a2e", "#1c1c20",
         ridges=ridge_rows(6, 44, 55, 61, 3, 0.9, 0.5), bevel=0.8),
    cart("gba", rect_pts(0, 0, 57, 35), [3, 3, 6, 6], 7.5,
         (6, 4, 45, 24, 1.5), "#3a3a3e", "#28282c",
         ridges=ridge_rows(10, 47, 30.5, 33, 2, 0.8, 0.4), bevel=0.8),
    cart("genesis", rect_pts(0, 0, 120, 110), [4, 4, 8, 8], 18,
         (12, 40, 96, 62, 2), "#1f1f22", "#121215",
         ridges=ridge_rows(16, 104, 8, 30, 6, 1.6, 1.0)),
    cart("mastersystem", rect_pts(0, 0, 104, 122), [4, 4, 4, 4], 16,
         (10, 36, 84, 78, 2), "#1d1d20", "#c4333a",
         ridges=[(6, 6, 98, 14, 1.0)]),
    cart("gamegear", rect_pts(0, 0, 68, 54), [3, 3, 5, 5], 10,
         (6, 14, 56, 34, 2), "#232326", "#141417",
         ridges=ridge_rows(10, 58, 4, 9, 3, 0.8, 0.5), bevel=1.0),
    cart("atari2600", rect_pts(0, 0, 80, 95), [3, 3, 3, 3], 22,
         (8, 50, 64, 40, 1.5), "#1b1b1b", "#0f0f0f",
         ridges=ridge_rows(10, 70, 8, 40, 8, 1.8, 1.2)),
    cart("hucard", rect_pts(0, 0, 54, 85), [3, 3, 3, 3], 2.4,
         (4, 4, 46, 66, 2), "#e9e7e2", "#bdbab3",
         ridges=[(4, 76, 50, 81, 0.2)], bevel=0.4),
    cart("dscard", [(0, 0), (35, 0), (35, 33), (4, 33), (0, 29)], [1.5, 1.5, 1.5, 0.6, 0.6], 3.8,
         (3, 3, 29, 21, 1), "#2c2c30", "#1c1c20",
         ridges=ridge_rows(5, 30, 27.5, 30.5, 2, 0.6, 0.2), bevel=0.5),
    cart("smallcart", rect_pts(0, 0, 44, 52), [3, 3, 3, 3], 6,
         (4, 5, 36, 36, 1.5), "#2b2b2f", "#1c1c20",
         ridges=ridge_rows(6, 38, 45, 49, 2, 0.7, 0.4), bevel=0.7),
    cart("umd", [(0, 0), (64, 0), (64, 69), (0, 69)], [30, 30, 4, 4], 4.2,
         (8, 34, 48, 30, 2), "#2d2d33", "#1a1a1e",
         ridges=[], bevel=0.6, rough=0.35),
    cart("generic", rect_pts(0, 0, 110, 120), [5, 5, 5, 5], 16,
         (10, 34, 90, 78, 3), "#505058", "#3a3a40",
         ridges=ridge_rows(16, 94, 8, 24, 4, 1.4, 0.8)),
    disc("cd", 120, 7.5, "#d8dde3", "#c9ced6"),
    disc("psx", 120, 7.5, "#3a3a3a", "#151515"),
    disc("dvd", 120, 7.5, "#cfd3da", "#b8bec8", label_r0=0.38),
    disc("minidisc", 80, 5.5, "#d8dde3", "#c3c8cf", label_r0=0.4),
]

# ---------------------------------------------------------------- GLB writer

def placeholder_png():
    img = Image.new("RGB", (64, 64), (232, 230, 225))
    buf = io.BytesIO(); img.save(buf, "PNG")
    return buf.getvalue()


def write_glb(model, path):
    bin_ = bytearray()
    gl = {"asset": {"version": "2.0", "generator": "slotted gen_models.py"},
          "scene": 0, "scenes": [{"nodes": []}], "nodes": [], "meshes": [],
          "materials": [], "accessors": [], "bufferViews": [], "buffers": []}

    def add_view(data, target=None):
        while len(bin_) % 4:
            bin_.append(0)
        off = len(bin_); bin_.extend(data)
        bv = {"buffer": 0, "byteOffset": off, "byteLength": len(data)}
        if target:
            bv["target"] = target
        gl["bufferViews"].append(bv)
        return len(gl["bufferViews"]) - 1

    def add_accessor(arr, ctype, typ, target, minmax=False):
        view = add_view(arr.tobytes(), target)
        acc = {"bufferView": view, "componentType": ctype, "count": int(arr.shape[0]), "type": typ}
        if minmax:
            acc["min"] = arr.min(axis=0).tolist(); acc["max"] = arr.max(axis=0).tolist()
        gl["accessors"].append(acc)
        return len(gl["accessors"]) - 1

    has_tex = False
    for mname, m in model["meshes"].items():
        if m.empty():
            continue
        md = model["mats"][mname]
        mat = {"name": mname, "pbrMetallicRoughness": {
            "baseColorFactor": md["color"] + [1.0], "metallicFactor": md["metallic"],
            "roughnessFactor": md["rough"]}}
        if md.get("texture"):
            mat["pbrMetallicRoughness"]["baseColorTexture"] = {"index": 0}
            has_tex = True
        gl["materials"].append(mat)
        pos = np.array([model["xf"](p) for p in m.pos], np.float32)
        nrm = np.array(m.nrm, np.float32)
        nrm /= np.linalg.norm(nrm, axis=1, keepdims=True)
        uv = np.array(m.uv, np.float32)
        idx = np.array(m.idx, np.uint32)
        attrs = {"POSITION": add_accessor(pos, 5126, "VEC3", 34962, True),
                 "NORMAL": add_accessor(nrm, 5126, "VEC3", 34962),
                 "TEXCOORD_0": add_accessor(uv, 5126, "VEC2", 34962)}
        ind = add_accessor(idx, 5125, "SCALAR", 34963)
        gl["meshes"].append({"name": mname, "primitives": [
            {"attributes": attrs, "indices": ind, "material": len(gl["materials"]) - 1}]})
        gl["nodes"].append({"name": mname, "mesh": len(gl["meshes"]) - 1})
        gl["scenes"][0]["nodes"].append(len(gl["nodes"]) - 1)

    if has_tex:
        view = add_view(placeholder_png())
        gl["images"] = [{"bufferView": view, "mimeType": "image/png", "name": "label"}]
        gl["samplers"] = [{"magFilter": 9729, "minFilter": 9987, "wrapS": 33071, "wrapT": 33071}]
        gl["textures"] = [{"source": 0, "sampler": 0}]

    while len(bin_) % 4:
        bin_.append(0)
    gl["buffers"].append({"byteLength": len(bin_)})
    js = json.dumps(gl, separators=(",", ":")).encode()
    while len(js) % 4:
        js += b" "
    total = 12 + 8 + len(js) + 8 + len(bin_)
    with open(path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(js), 0x4E4F534A)); f.write(js)
        f.write(struct.pack("<II", len(bin_), 0x004E4942)); f.write(bin_)


def write_specs(path):
    lines = ["// Generated by tools/gen_models.py - do not edit by hand.",
             "package com.slotted.app.shelf3d", "",
             "enum class MediaKind { CART, DISC }", "",
             "data class ModelSpec(val name: String, val kind: MediaKind, val labelAspect: Float)", "",
             "object ModelSpecs {",
             "    val all: Map<String, ModelSpec> = listOf("]
    for m in MODELS:
        lines.append(f'        ModelSpec("{m["name"]}", MediaKind.{m["kind"]}, {m["aspect"]:.4f}f),')
    lines += ["    ).associateBy { it.name }", "",
              '    fun get(name: String): ModelSpec = all[name] ?: all.getValue("generic")', "}", ""]
    with open(path, "w") as f:
        f.write("\n".join(lines))


def preview(out_dir, png):
    import trimesh
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from mpl_toolkits.mplot3d.art3d import Poly3DCollection
    cols = 5
    rows = math.ceil(len(MODELS) / cols)
    fig = plt.figure(figsize=(cols * 3, rows * 3), facecolor="#10131c")
    light = np.array([0.4, 0.6, 1.0]); light /= np.linalg.norm(light)
    for i, m in enumerate(MODELS):
        ax = fig.add_subplot(rows, cols, i + 1, projection="3d", facecolor="#10131c")
        scene = trimesh.load(f"{out_dir}/{m['name']}.glb")
        all_t, all_c = [], []
        for node_name in scene.graph.nodes_geometry:
            tf, gname = scene.graph[node_name]
            g = scene.geometry[gname].copy(); g.apply_transform(tf)
            mat_name = node_name
            base = np.array(m["mats"][mat_name]["color"])
            if mat_name == "Label":
                base = np.array([0.95, 0.55, 0.25])
            shade = np.clip(g.face_normals @ light, 0.15, 1.0)[:, None]
            fc = np.clip(base[None, :] * (0.35 + 0.65 * shade), 0, 1)
            tris = g.vertices[g.faces][:, :, [0, 2, 1]]  # x, z, y for matplotlib (y up)
            all_t.append(tris); all_c.append(fc)
        pc = Poly3DCollection(np.concatenate(all_t), facecolors=np.concatenate(all_c), edgecolors=np.concatenate(all_c), linewidths=0.2)
        ax.add_collection3d(pc)
        ax.set_xlim(-0.6, 0.6); ax.set_ylim(-0.6, 0.6); ax.set_zlim(-0.6, 0.6)
        ax.view_init(elev=14, azim=-70)
        ax.set_axis_off(); ax.set_title(m["name"], color="white")
    plt.tight_layout(); plt.savefig(png, dpi=80, facecolor="#10131c")


if __name__ == "__main__":
    out_dir, specs = sys.argv[1], sys.argv[2]
    for m in MODELS:
        write_glb(m, f"{out_dir}/{m['name']}.glb")
    write_specs(specs)
    if len(sys.argv) > 3:
        preview(out_dir, sys.argv[3])
    print("wrote", len(MODELS), "models")
