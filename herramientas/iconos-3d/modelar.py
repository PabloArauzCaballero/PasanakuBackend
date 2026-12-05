"""Modela y renderiza UN ícono 3D de categoría del marketplace de AportaYa.

Se corre dentro de Blender, sin interfaz:

    blender -b --factory-startup -P herramientas/iconos-3d/modelar.py -- <icono_clave> <salida.png> [muestras]

Toda la geometría se construye acá, con primitivas y contornos 2D extruidos: no se carga
ningún asset de terceros, así que el resultado es obra propia (ver LICENCIA.md en los assets).

Estilo común a los 14: arcilla brillante (Principled con capa de barniz), luz de estudio
de tres puntos, sombra de contacto suave sobre un «shadow catcher» y fondo transparente.
Los colores salen de `packages/tokens/tokens.json` (`primitivas`), sin inventar ninguno.
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector

RAIZ = Path(__file__).resolve().parents[2]
TOKENS = json.loads((RAIZ / "packages/tokens/tokens.json").read_text(encoding="utf-8"))["primitivas"]
PALETA = TOKENS.get("color", TOKENS)


# ---------------------------------------------------------------- materiales

def _lineal(c: float) -> float:
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def color(nombre: str) -> tuple[float, float, float, float]:
    h = PALETA[nombre].lstrip("#")
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
    return (_lineal(r), _lineal(g), _lineal(b), 1.0)


_MATS: dict[str, bpy.types.Material] = {}


def mat(nombre: str, rugosidad: float = 0.38, barniz: float = 0.35, metal: float = 0.0):
    clave = f"{nombre}-{rugosidad}-{barniz}-{metal}"
    if clave in _MATS:
        return _MATS[clave]
    m = bpy.data.materials.new(clave)
    m.use_nodes = True
    p = m.node_tree.nodes["Principled BSDF"]
    p.inputs["Base Color"].default_value = color(nombre)
    p.inputs["Roughness"].default_value = rugosidad
    p.inputs["Metallic"].default_value = metal
    p.inputs["Coat Weight"].default_value = barniz
    p.inputs["Coat Roughness"].default_value = 0.12
    _MATS[clave] = m
    return m


# ---------------------------------------------------------------- primitivas

PIEZAS: list[bpy.types.Object] = []
AUXILIARES: list[bpy.types.Object] = []  # cortadores booleanos: se mueven con el ícono, no se ven


def girar(objetos, grados_xyz, pivote=(0, 0, 0)):
    """Gira un grupo de piezas alrededor de un pivote común (no cada una sobre sí misma)."""
    from mathutils import Euler
    giro = Euler([math.radians(a) for a in grados_xyz])
    pv = Vector(pivote)
    for o in objetos:
        rel = o.location - pv
        rel.rotate(giro)
        o.location = pv + rel
        o.rotation_euler.rotate(giro)


def _registrar(o, material, suave=True):
    o.data.materials.append(material)
    if suave:
        for pol in o.data.polygons:
            pol.use_smooth = True
        if hasattr(o.data, "use_auto_smooth"):
            o.data.use_auto_smooth = True
            o.data.auto_smooth_angle = math.radians(35)
    PIEZAS.append(o)
    return o


def _aplicar_escala(o):
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)


def _bisel(o, ancho, segmentos=8):
    b = o.modifiers.new("bisel", "BEVEL")
    b.width = ancho
    b.segments = segmentos
    b.limit_method = "NONE"
    return o


def caja(tam, pos=(0, 0, 0), rot=(0, 0, 0), bisel=0.08, material=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=pos, rotation=[math.radians(a) for a in rot])
    o = bpy.context.object
    o.scale = tam
    _aplicar_escala(o)
    _bisel(o, min(bisel, min(tam) * 0.49))
    return _registrar(o, material)


def cilindro(r, alto, pos=(0, 0, 0), rot=(0, 0, 0), bisel=0.04, material=None, lados=72):
    bpy.ops.mesh.primitive_cylinder_add(vertices=lados, radius=r, depth=alto, location=pos,
                                        rotation=[math.radians(a) for a in rot])
    o = bpy.context.object
    if bisel:
        _bisel(o, min(bisel, r * 0.49, alto * 0.49), 6)
    return _registrar(o, material)


def esfera(r, pos=(0, 0, 0), escala=(1, 1, 1), rot=(0, 0, 0), material=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64, ring_count=32, radius=r, location=pos,
                                         rotation=[math.radians(a) for a in rot])
    o = bpy.context.object
    o.scale = escala
    _aplicar_escala(o)
    return _registrar(o, material)


def toro(mayor, menor, pos=(0, 0, 0), rot=(0, 0, 0), material=None):
    bpy.ops.mesh.primitive_torus_add(major_radius=mayor, minor_radius=menor, major_segments=96,
                                     minor_segments=24, location=pos,
                                     rotation=[math.radians(a) for a in rot])
    return _registrar(bpy.context.object, material)


def cono(r1, r2, alto, pos=(0, 0, 0), rot=(0, 0, 0), material=None):
    bpy.ops.mesh.primitive_cone_add(vertices=64, radius1=r1, radius2=r2, depth=alto, location=pos,
                                    rotation=[math.radians(a) for a in rot])
    o = bpy.context.object
    _bisel(o, min(r1, r2 if r2 else r1, alto) * 0.3, 5)
    return _registrar(o, material)


def redondear(puntos, radio, pasos=6):
    """Redondea cada esquina de un polígono 2D (filete aproximado)."""
    n = len(puntos)
    salida = []
    for i in range(n):
        p0, p1, p2 = Vector(puntos[i - 1]), Vector(puntos[i]), Vector(puntos[(i + 1) % n])
        a, b = (p0 - p1), (p2 - p1)
        la, lb = a.length, b.length
        if la < 1e-6 or lb < 1e-6:
            continue
        r = min(radio, la * 0.45, lb * 0.45)
        ini, fin = p1 + a.normalized() * r, p1 + b.normalized() * r
        for k in range(pasos + 1):
            t = k / pasos
            # Bézier cuadrática ini → p1 → fin
            q = (1 - t) ** 2 * ini + 2 * (1 - t) * t * p1 + t ** 2 * fin
            salida.append((q.x, q.y))
    return salida


def circulo(cx, cy, r, n=64, desde=0.0, hasta=2 * math.pi):
    return [(cx + r * math.cos(desde + (hasta - desde) * k / n),
             cy + r * math.sin(desde + (hasta - desde) * k / n)) for k in range(n)]


def contorno(trazos, grosor, bisel=0.05, pos=(0, 0, 0), rot=(90, 0, 0), material=None):
    """Extruye uno o varios contornos 2D cerrados (los interiores quedan como huecos).

    Con rot=(90,0,0) el plano XY del dibujo queda de frente a la cámara (X derecha, Y arriba).
    """
    cu = bpy.data.curves.new("contorno", "CURVE")
    cu.dimensions = "2D"
    cu.fill_mode = "BOTH"
    cu.extrude = grosor / 2
    cu.bevel_depth = bisel
    cu.bevel_resolution = 6
    cu.offset = -bisel * 0.0
    for trazo in trazos:
        sp = cu.splines.new("POLY")
        sp.points.add(len(trazo) - 1)
        for i, (x, y) in enumerate(trazo):
            sp.points[i].co = (x, y, 0, 1)
        sp.use_cyclic_u = True
    o = bpy.data.objects.new("contorno", cu)
    bpy.context.collection.objects.link(o)
    o.location = pos
    o.rotation_euler = [math.radians(a) for a in rot]
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.convert(target="MESH")
    o = bpy.context.object
    return _registrar(o, material)


# ---------------------------------------------------------------- los 14 íconos
# Convención: Z arriba, la cámara mira desde -Y (y un poco desde la derecha).

def almacen():
    verde, verde_claro = mat("g500"), mat("g300")
    caja((1.9, 1.25, 0.95), (0, 0, 0.475), bisel=0.18, material=verde)
    caja((1.62, 0.98, 0.2), (0, 0, 0.9), bisel=0.05, material=mat("g800", 0.6, 0.0))  # interior
    borde = redondear([(-1.0, -0.68), (1.0, -0.68), (1.0, 0.68), (-1.0, 0.68)], 0.2)
    hueco = list(reversed(redondear([(-0.82, -0.5), (0.82, -0.5), (0.82, 0.5), (-0.82, 0.5)], 0.1)))
    contorno([borde, hueco], 0.12, bisel=0.05, pos=(0, 0, 0.97), rot=(0, 0, 0),
             material=verde_claro)
    for x in (-0.55, 0, 0.55):  # listones del canasto
        caja((0.08, 0.04, 0.55), (x, -0.64, 0.45), bisel=0.02, material=verde_claro)
    toro(0.78, 0.075, (0, 0, 1.0), rot=(90, 0, 0), material=mat("g700"))
    pan = esfera(0.2, (-0.45, 0.12, 1.25), escala=(1, 1, 4.2), rot=(0, 28, 0), material=mat("o400"))
    for k in (-0.35, 0, 0.35):  # cortes del pan
        caja((0.2, 0.05, 0.05), (-0.45 + 0.47 * k - 0.0, -0.05, 1.25 + 0.88 * k), rot=(0, 28 - 30, 0),
             bisel=0.02, material=mat("o200"))
    _ = pan
    esfera(0.36, (0.42, -0.12, 1.08), material=mat("o500"))
    cilindro(0.03, 0.14, (0.42, -0.12, 1.47), material=mat("g700"))
    esfera(0.12, (0.52, -0.1, 1.48), escala=(1.6, 0.6, 0.45), rot=(0, -25, 0), material=mat("g400"))
    esfera(0.33, (0.08, 0.3, 1.1), material=mat("err", 0.3, 0.5))  # manzana
    cilindro(0.025, 0.15, (0.08, 0.3, 1.47), material=mat("g800"))


def tecnologia():
    cuerpo = caja((1.15, 0.16, 2.1), (0, 0, 1.05), bisel=0.16, material=mat("slate", 0.3, 0.5))
    caja((1.0, 0.02, 1.86), (0, -0.08, 1.05), bisel=0.1, material=mat("g500", 0.25, 0.6))
    caja((0.3, 0.02, 0.06), (0, -0.095, 1.86), bisel=0.03, material=mat("slate"))
    colores = ["o400", "white", "g300", "crema", "o300", "g200"]
    for i, c in enumerate(colores):
        fila, col = divmod(i, 2)
        caja((0.3, 0.05, 0.3), (-0.2 + col * 0.4, -0.11, 1.48 - fila * 0.42), bisel=0.08,
             material=mat(c))
    caja((0.5, 0.03, 0.05), (0, -0.1, 0.27), bisel=0.025, material=mat("g200"))
    girar(PIEZAS, (-6, 0, -14), (0, 0, 0))
    _ = cuerpo


def hogar():
    crema, naranja = mat("crema"), mat("o500")
    caja((1.6, 1.4, 1.05), (0, 0, 0.525), bisel=0.08, material=crema)
    # frontón (triángulo) delante y detrás
    tri = redondear([(-0.8, 0), (0.8, 0), (0, 0.62)], 0.06)
    contorno([tri], 1.4, bisel=0.04, pos=(0, 0, 1.03), material=crema)
    for s in (-1, 1):  # aguas del techo
        caja((1.18, 1.65, 0.16), (s * 0.43, 0, 1.38), rot=(0, s * 36, 0), bisel=0.07,
             material=naranja)
    caja((0.26, 0.26, 0.6), (0.48, 0.25, 1.65), bisel=0.05, material=mat("o700"))
    caja((0.4, 0.08, 0.66), (-0.3, -0.7, 0.33), bisel=0.08, material=mat("g500"))
    esfera(0.04, (-0.18, -0.75, 0.35), material=mat("o300"))
    caja((0.42, 0.06, 0.38), (0.4, -0.7, 0.6), bisel=0.06, material=mat("g300", 0.2, 0.6))
    caja((0.04, 0.08, 0.38), (0.4, -0.72, 0.6), bisel=0.015, material=crema)
    caja((0.42, 0.08, 0.04), (0.4, -0.72, 0.6), bisel=0.015, material=crema)


def salud_farmacia():
    brazo, rad = 0.42, 0.14
    cruz = [(-brazo, 1.2), (brazo, 1.2), (brazo, brazo), (1.2, brazo), (1.2, -brazo),
            (brazo, -brazo), (brazo, -1.2), (-brazo, -1.2), (-brazo, -brazo), (-1.2, -brazo),
            (-1.2, brazo), (-brazo, brazo)]
    contorno([redondear(cruz, rad)], 0.42, bisel=0.12, pos=(0, 0.2, 1.25), material=mat("g400"))
    # cápsula: dos mitades
    for color_, s in (("o500", 1), ("white", -1)):
        cilindro(0.24, 0.5, (0.55 + s * 0.2, -0.45, 0.42 + s * 0.11), rot=(0, 90 - 28, 0),
                 bisel=0.0, material=mat(color_))
        esfera(0.24, (0.55 + s * 0.42, -0.45, 0.42 + s * 0.23), material=mat(color_))


def belleza_cuidado():
    dorado = mat("o300", 0.25, 0.4, 0.55)
    cilindro(0.3, 0.8, (-0.38, 0, 0.4), bisel=0.05, material=dorado)
    cilindro(0.32, 0.08, (-0.38, 0, 0.8), bisel=0.03, material=mat("o600", 0.3, 0.4, 0.4))
    cilindro(0.23, 0.35, (-0.38, 0, 1.0), bisel=0.02, material=dorado)
    labial = cilindro(0.19, 0.75, (-0.38, 0, 1.45), bisel=0.08, material=mat("err", 0.3, 0.5))
    corte = cilindro(0.5, 0.6, (-0.38, 0, 2.0), rot=(0, 38, 0), bisel=0, material=mat("err"))
    PIEZAS.remove(corte)
    AUXILIARES.append(corte)
    bo = labial.modifiers.new("corte", "BOOLEAN")
    bo.operation = "DIFFERENCE"
    bo.object = corte
    corte.hide_render = True
    # frasco de perfume
    caja((0.95, 0.55, 1.0), (0.5, 0.15, 0.5), bisel=0.2, material=mat("g300", 0.12, 0.8))
    caja((0.6, 0.57, 0.6), (0.5, 0.15, 0.5), bisel=0.15, material=mat("g200", 0.12, 0.8))
    cilindro(0.11, 0.2, (0.5, 0.15, 1.08), bisel=0.02, material=dorado)
    esfera(0.22, (0.5, 0.15, 1.35), material=dorado)


def moda_calzado():
    remera = [(-0.45, 1.0), (-1.15, 0.7), (-1.4, 0.05), (-0.92, -0.12), (-0.72, 0.25),
              (-0.72, -1.05), (0.72, -1.05), (0.72, 0.25), (0.92, -0.12), (1.4, 0.05),
              (1.15, 0.7), (0.45, 1.0)]
    # cuello: curva hacia abajo entre (0.45,1.0) y (-0.45,1.0)
    cuello = [(0.45 * math.cos(t), 1.0 - 0.32 * math.sin(t))
              for t in [k * math.pi / 16 for k in range(1, 16)]]
    contorno([redondear(remera + cuello, 0.18)], 0.38, bisel=0.12, pos=(0, 0, 1.15),
             material=mat("o500"))
    # ribete del cuello: banda que sigue el escote, apoyada en la cara frontal (no sobresale del borde)
    ribete = ([(0.45 * math.cos(t), 1.0 - 0.32 * math.sin(t)) for t in [k * math.pi / 24 for k in range(25)]]
              + [(0.6 * math.cos(t), 1.0 - 0.47 * math.sin(t))
                 for t in [math.pi - k * math.pi / 24 for k in range(25)]])
    contorno([ribete], 0.06, bisel=0.02, pos=(0, -0.3, 1.13), material=mat("o700"))
    for s in (-1, 1):  # franjas en las mangas, sobre la cara frontal
        caja((0.1, 0.08, 0.42), (s * 1.02, -0.31, 1.33), rot=(0, s * -62, 0), bisel=0.03,
             material=mat("crema"))
    # zapatilla al pie: «calzado» (perfil lateral extruido; la punta mira a +X)
    perfil = [(-0.64, 0.0), (0.62, 0.0), (0.74, 0.12), (0.66, 0.27), (0.3, 0.36), (-0.02, 0.5),
              (-0.16, 0.66), (-0.34, 0.56), (-0.56, 0.68), (-0.7, 0.4)]
    zapa = [contorno([redondear(perfil, 0.1)], 0.5, bisel=0.06, pos=(0, 0, 0.16),
                     material=mat("g500"))]
    zapa.append(caja((1.62, 0.7, 0.2), (0.04, 0, 0.1), bisel=0.08, material=mat("crema")))  # suela
    for k in range(2):  # dos franjas laterales en diagonal
        zapa.append(caja((0.09, 0.66, 0.34), (-0.12 + k * 0.17, 0, 0.42), rot=(0, -28, 0), bisel=0.03,
                         material=mat("crema")))
    zapa.append(caja((0.32, 0.4, 0.06), (-0.36, 0, 0.74), bisel=0.03, material=mat("g800")))  # boca
    for k in range(3):  # cordones
        zapa.append(caja((0.08, 0.44, 0.08), (0.24 - k * 0.15, 0, 0.58 + k * 0.08),
                         rot=(0, -30, 0), bisel=0.03, material=mat("white")))
    for o in zapa:
        o.location += Vector((0.95, -0.7, 0))
    girar(zapa, (0, 0, 14), pivote=(0.95, -0.7, 0))


def educacion_libreria():
    caja((1.9, 1.2, 0.34), (0, 0, 0.17), bisel=0.06, material=mat("g500"))
    caja((1.78, 1.1, 0.28), (0.04, 0, 0.17), bisel=0.03, material=mat("crema"))
    caja((1.7, 1.12, 0.3), (0.05, 0.02, 0.5), rot=(0, 0, 8), bisel=0.06, material=mat("o500"))
    caja((1.58, 1.02, 0.24), (0.09, 0.02, 0.5), rot=(0, 0, 8), bisel=0.03, material=mat("white"))
    tinta = mat("slate", 0.35, 0.4)
    cilindro(0.5, 0.42, (0, 0, 0.88), bisel=0.06, material=tinta)
    caja((1.7, 1.7, 0.1), (0, 0, 1.12), rot=(0, 0, 45), bisel=0.04, material=tinta)
    esfera(0.08, (0, 0, 1.2), material=mat("o400"))
    caja((0.72, 0.05, 0.05), (0.36, -0.02, 1.19), rot=(0, 0, -45), bisel=0.02, material=mat("o400"))
    cilindro(0.035, 0.5, (0.56, -0.56, 0.95), bisel=0.01, material=mat("o400"))
    cono(0.09, 0.04, 0.2, (0.56, -0.56, 0.66), material=mat("o400"))


def bebes_ninos():
    cuerpo = mat("white", 0.2, 0.7)
    cilindro(0.55, 1.45, (0, 0, 0.73), bisel=0.2, material=cuerpo)
    for z in (0.45, 0.75, 1.05):  # marcas de medida
        caja((0.3, 0.05, 0.04), (-0.15, -0.55, z), bisel=0.015, material=mat("g300"))
    toro(0.55, 0.05, (0, 0, 0.25), material=mat("g200"))
    cilindro(0.6, 0.3, (0, 0, 1.55), bisel=0.08, material=mat("g400"))
    cilindro(0.38, 0.12, (0, 0, 1.75), bisel=0.04, material=mat("o300", 0.3))
    cono(0.32, 0.16, 0.35, (0, 0, 1.97), material=mat("o300", 0.3))
    esfera(0.17, (0, 0, 2.17), escala=(1, 1, 1.2), material=mat("o300", 0.3))
    girar(PIEZAS, (0, 10, 0), (0, 0, 0))


def mascotas():
    pata = mat("o500")
    # almohadilla: un óvalo achatado abajo, con una muesca suave arriba al centro
    almohadilla = [(0.66 * math.cos(t) * (1 - 0.12 * math.sin(t)),
                    -0.12 + 0.46 * math.sin(t) - 0.08 * max(0.0, math.sin(t)) ** 8)
                   for t in [k * 2 * math.pi / 96 for k in range(96)]]
    contorno([almohadilla], 0.34, bisel=0.12, pos=(-0.1, 0, 0.75), material=pata)
    for x, z, r in ((-0.86, 0.36, 0.2), (-0.34, 0.68, 0.23), (0.34, 0.68, 0.23), (0.86, 0.36, 0.2)):
        esfera(r, (-0.1 + x, -0.02, 0.75 + z), escala=(1, 0.7, 1.15), rot=(0, x * 30, 0),
               material=pata)


def deportes():
    pelota = mat("o500", 0.45, 0.2)
    costura = mat("slate", 0.5, 0.1)
    r = 0.85
    esfera(r, (0.35, 0.35, r), material=pelota)
    c = Vector((0.35, 0.35, r))
    toro(r, 0.035, c, rot=(0, 0, 0), material=costura)  # ecuador
    toro(r, 0.035, c, rot=(90, 0, 18 + 90), material=costura)  # meridiano, visto de canto
    for lado in (-1, 1):  # las dos curvas laterales
        phi = math.radians(18 + lado * 55)
        n = Vector((math.sin(phi), -math.cos(phi), 0))
        toro(r * 0.8, 0.035, c + n * 0.6 * r, rot=(90, 0, math.degrees(phi)), material=costura)
    verde, gris = mat("g500"), mat("slate", 0.3, 0.4, 0.3)
    piezas_pesa = []
    piezas_pesa.append(cilindro(0.08, 1.5, (0, 0, 0), rot=(0, 90, 0), bisel=0.03, material=gris))
    for s in (-1, 1):
        piezas_pesa.append(cilindro(0.34, 0.2, (s * 0.5, 0, 0), rot=(0, 90, 0), bisel=0.07,
                                    material=verde))
        piezas_pesa.append(cilindro(0.28, 0.14, (s * 0.67, 0, 0), rot=(0, 90, 0), bisel=0.05,
                                    material=verde))
    girar(piezas_pesa, (0, 0, -20))
    for o in piezas_pesa:
        o.location += Vector((-0.35, -0.6, 0.34))


def ferreteria_construccion():
    R, s, w, largo = 0.5, 0.2, 0.15, 1.9
    a0 = math.atan2(-math.sqrt(R * R - w * w), w)
    a1 = math.atan2(math.sqrt(R * R - s * s), s)
    a2 = math.atan2(math.sqrt(R * R - s * s), -s)
    a3 = math.atan2(-math.sqrt(R * R - w * w), -w) + 2 * math.pi
    pts = [(w, -largo)] + circulo(0, 0, R, 24, a0, a1) + [(s, math.sqrt(R * R - s * s)),
                                                       (s, 0.05), (-s, 0.05),
                                                       (-s, math.sqrt(R * R - s * s))]
    pts += circulo(0, 0, R, 24, a2, a3) + [(-w, -largo)]
    contorno([redondear(pts, 0.05, 3)], 0.2, bisel=0.06, pos=(0.55, 0.2, 1.8),
             rot=(90, 35, 0), material=mat("g400", 0.3, 0.5, 0.2))
    mango = mat("o300", 0.5, 0.2)
    cabeza = mat("slate", 0.28, 0.5, 0.35)
    martillo = [cilindro(0.11, 2.0, (0, 0, 0), bisel=0.08, material=mango),
                cilindro(0.13, 0.4, (0, 0, -0.85), bisel=0.08, material=mat("o600")),
                caja((1.05, 0.38, 0.4), (0.12, 0, 0.92), bisel=0.08, material=cabeza),
                cilindro(0.2, 0.22, (-0.48, 0, 0.92), rot=(0, 90, 0), bisel=0.05, material=cabeza)]
    girar(martillo, (0, -35, 0))
    for o in martillo:
        o.location += Vector((0, -0.25, 1.02))


def restaurantes_comida():
    plato = cilindro(1.05, 0.12, (0, 0.25, 1.15), rot=(90, 0, 0), bisel=0.05, material=mat("crema"))
    toro(0.98, 0.07, (0, 0.18, 1.15), rot=(90, 0, 0), material=mat("o400"))
    cilindro(0.65, 0.04, (0, 0.17, 1.15), rot=(90, 0, 0), bisel=0.02, material=mat("white"))
    _ = plato
    cubierto = mat("g500", 0.3, 0.5)
    # tenedor
    tenedor = [(-0.08, -1.05), (0.08, -1.05), (0.08, 0.15), (0.24, 0.35), (0.24, 1.05),
               (0.15, 1.05), (0.15, 0.55), (0.05, 0.55), (0.05, 1.05), (-0.05, 1.05),
               (-0.05, 0.55), (-0.15, 0.55), (-0.15, 1.05), (-0.24, 1.05), (-0.24, 0.35),
               (-0.08, 0.15)]
    contorno([redondear(tenedor, 0.04, 3)], 0.1, bisel=0.035, pos=(-1.35, 0.1, 1.15),
             rot=(90, 0, 0), material=cubierto)
    cuchillo = [(-0.08, -1.05), (0.08, -1.05), (0.09, 0.15), (0.14, 0.4), (0.12, 0.85),
                (0.0, 1.1), (-0.13, 1.05), (-0.13, 0.15)]
    contorno([redondear(cuchillo, 0.05, 4)], 0.1, bisel=0.035, pos=(1.35, 0.1, 1.15),
             rot=(90, 0, 0), material=cubierto)


def movilidad_repuestos():
    naranja = mat("o500")
    piezas = [caja((2.1, 1.05, 0.55), (0, 0, 0.6), bisel=0.24, material=naranja),
              caja((1.2, 0.95, 0.55), (-0.1, 0, 1.0), bisel=0.24, material=naranja)]
    vidrio = mat("g700", 0.12, 0.8)
    for x, ancho in ((-0.42, 0.44), (0.18, 0.44)):
        piezas.append(caja((ancho, 0.98, 0.34), (x, 0, 1.05), bisel=0.1, material=vidrio))
    piezas.append(caja((0.08, 0.98, 0.34), (0.44, 0, 1.0), rot=(0, -25, 0), bisel=0.03,
                       material=vidrio))
    goma, llanta = mat("slate", 0.55, 0.1), mat("crema", 0.3, 0.5)
    for x in (-0.65, 0.65):
        for y in (-0.5, 0.5):
            piezas.append(cilindro(0.3, 0.22, (x, y, 0.3), rot=(90, 0, 0), bisel=0.08,
                                   material=goma))
            piezas.append(cilindro(0.13, 0.24, (x, y, 0.3), rot=(90, 0, 0), bisel=0.04,
                                   material=llanta))
    for y in (-0.33, 0.33):
        piezas.append(esfera(0.11, (1.04, y, 0.66), escala=(0.5, 1, 1), material=mat("warn", 0.2)))
    piezas.append(caja((0.08, 0.7, 0.1), (1.05, 0, 0.42), bisel=0.04, material=mat("crema")))
    girar(piezas, (0, 0, -28))


def servicios():
    dientes, r_ext, r_int = 10, 1.05, 0.82
    pts = []
    for k in range(dientes):
        base = 2 * math.pi * k / dientes
        paso = 2 * math.pi / dientes
        for f, r in ((0.0, r_int), (0.12, r_int), (0.22, r_ext), (0.5, r_ext), (0.6, r_int)):
            a = base + f * paso
            pts.append((r * math.cos(a), r * math.sin(a)))
    agujero = list(reversed(circulo(0, 0, 0.34, 48)))
    contorno([redondear(pts, 0.05, 3), agujero], 0.38, bisel=0.08, pos=(-0.15, 0.25, 1.25),
             material=mat("g500"))
    cilindro(0.55, 0.26, (0.62, -0.35, 0.65), rot=(90, 0, 0), bisel=0.1, material=mat("o500"))
    tilde = [(-0.26, 0.02), (-0.08, -0.17), (0.28, 0.2)]
    for (x0, y0), (x1, y1) in zip(tilde, tilde[1:]):
        dx, dy = x1 - x0, y1 - y0
        largo = math.hypot(dx, dy)
        ang = math.degrees(math.atan2(dy, dx))
        caja((largo + 0.12, 0.1, 0.12), (0.62 + (x0 + x1) / 2, -0.5, 0.65 + (y0 + y1) / 2),
             rot=(0, -ang, 0), bisel=0.05, material=mat("white"))


ICONOS = {f.__name__: f for f in (
    almacen, tecnologia, hogar, salud_farmacia, belleza_cuidado, moda_calzado, educacion_libreria,
    bebes_ninos, mascotas, deportes, ferreteria_construccion, restaurantes_comida, movilidad_repuestos,
    servicios)}  # clave = icono_clave de categoria_comercial (contrato de assets, LOTES-OLA-1.md)


# ---------------------------------------------------------------- escena

def _limites():
    dg = bpy.context.evaluated_depsgraph_get()
    lo = Vector((1e9, 1e9, 1e9))
    hi = -lo
    for o in PIEZAS:
        if o.hide_render:
            continue
        ev = o.evaluated_get(dg)
        for v in ev.to_mesh().vertices:
            w = ev.matrix_world @ v.co
            lo = Vector(map(min, lo, w))
            hi = Vector(map(max, hi, w))
        ev.to_mesh_clear()
    return lo, hi


def escena(codigo: str, salida: str, muestras: int, lado: int = 1600):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    ICONOS[codigo]()

    lo, hi = _limites()
    centro = (lo + hi) / 2
    # todo el ícono apoyado en z=0 y centrado en XY
    for o in PIEZAS + AUXILIARES:
        o.location += Vector((-centro.x, -centro.y, -lo.z))
    alto = hi.z - lo.z
    radio = (hi - lo).length / 2

    bpy.ops.mesh.primitive_plane_add(size=40, location=(0, 0, 0))
    piso = bpy.context.object
    piso.is_shadow_catcher = True

    escena_ = bpy.context.scene
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 85
    cam = bpy.data.objects.new("cam", cam_data)
    escena_.collection.objects.link(cam)
    elev, azim = math.radians(22), math.radians(18)
    dist = radio / math.sin(math.atan(18 / 85)) * 1.15
    objetivo = Vector((0, 0, alto * 0.5))
    cam.location = objetivo + dist * Vector((math.sin(azim) * math.cos(elev),
                                             -math.cos(azim) * math.cos(elev), math.sin(elev)))
    cam.rotation_euler = (objetivo - cam.location).to_track_quat("-Z", "Y").to_euler()
    escena_.camera = cam

    def luz(nombre, energia, tam, pos, col=(1, 1, 1)):
        ld = bpy.data.lights.new(nombre, "AREA")
        ld.energy = energia * radio * radio
        ld.size = tam * radio
        ld.color = col
        lo_ = bpy.data.objects.new(nombre, ld)
        escena_.collection.objects.link(lo_)
        lo_.location = Vector(pos) * radio + objetivo
        lo_.rotation_euler = (objetivo - lo_.location).to_track_quat("-Z", "Y").to_euler()

    luz("clave", 230, 3.0, (-2.2, -2.6, 3.2), (1.0, 0.97, 0.92))
    luz("relleno", 70, 4.0, (3.0, -2.2, 1.2), (0.92, 0.97, 1.0))
    luz("contra", 160, 2.0, (0.8, 3.2, 3.0))

    mundo = bpy.data.worlds.new("mundo")
    mundo.use_nodes = True
    mundo.node_tree.nodes["Background"].inputs["Color"].default_value = (0.8, 0.82, 0.8, 1)
    mundo.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.55
    escena_.world = mundo

    escena_.render.engine = "CYCLES"
    escena_.cycles.device = "CPU"
    escena_.cycles.samples = muestras
    # El denoiser solo si la build de Blender lo trae (la de Ubuntu no trae OIDN); sin él se
    # compensa con más muestras y con la reducción 1600 → 1080 de exportar.py.
    escena_.cycles.use_denoising = bool(getattr(bpy.app.build_options, "openimagedenoise", False))
    escena_.cycles.use_adaptive_sampling = True
    escena_.cycles.adaptive_threshold = 0.006
    escena_.render.film_transparent = True
    escena_.render.resolution_x = escena_.render.resolution_y = lado
    escena_.render.resolution_percentage = 100
    escena_.view_settings.view_transform = "Standard"
    escena_.view_settings.look = "None"
    escena_.render.image_settings.file_format = "PNG"
    escena_.render.image_settings.color_mode = "RGBA"
    escena_.render.image_settings.color_depth = "8"
    escena_.render.filepath = salida
    bpy.ops.render.render(write_still=True)


if __name__ == "__main__":
    argumentos = sys.argv[sys.argv.index("--") + 1:]
    escena(argumentos[0], str(Path(argumentos[1]).resolve()),
           int(argumentos[2]) if len(argumentos) > 2 else 96,
           int(argumentos[3]) if len(argumentos) > 3 else 1600)
