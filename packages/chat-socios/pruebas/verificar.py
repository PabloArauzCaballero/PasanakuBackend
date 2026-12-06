#!/usr/bin/env python3
"""Las reglas propias del frontend para @aportaya/chat-socios (mismas que `verificar_frontend.py ui`).

    python3 packages/chat-socios/pruebas/verificar.py

`scripts/verificar_frontend.py` todavía no tiene el blanco `chat-socios` y ese script no está en la
lista de archivos del lote L4 de la Ola 3: la brecha está registrada en
docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L4/REPORTE.md con el cambio exacto. Mientras tanto
este barrido corre en el `lint` del paquete.

  1 · sin red en vista        HttpClient/fetch/XMLHttpRequest/WebSocket fuera de dominio/ (el doble es dato de prueba)
  2 · sin literal de diseño   hex, px sueltos, font-family literal
  3 · sin console             console.* en runtime
  4 · tamaño                  archivo de más de 200 líneas
"""
import pathlib
import re
import sys

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

P = pathlib.Path(__file__).resolve().parent.parent
fallas = []


def check(ok, msg):
    print(f"  {'OK   ' if ok else 'FALLA'} · {msg}")
    if not ok:
        fallas.append(msg)


def archivos(sufijos, excluir=(".spec.ts",)):
    for raiz in (P / "src", P / "demo"):
        for p in raiz.rglob("*"):
            if p.is_file() and p.suffix in sufijos and not any(e in p.as_posix() for e in excluir):
                yield p


def barrer(nombre, sufijos, patron, permitido):
    hallazgos = []
    for p in archivos(sufijos):
        if permitido(p):
            continue
        for n, linea in enumerate(p.read_text(encoding="utf-8").splitlines(), 1):
            if re.search(patron, linea) and "// permitido:" not in linea:
                hallazgos.append(f"{p.relative_to(P)}:{n}")
    check(not hallazgos, f"{nombre} {hallazgos[:5] or ''}")


print("=== packages/chat-socios (Angular) ===")
barrer("sin red en vista", {".ts"}, r"((?<!provide)HttpClient\b|fetch\(|XMLHttpRequest|new WebSocket\()",
       lambda p: "/dominio/" in p.as_posix() or "/doble/" in p.as_posix())
barrer("sin literal de diseño", {".ts", ".html", ".css"}, r"(#[0-9a-fA-F]{3,6}\b|(?<![\w-])\d+px\b|font-family:(?!\s*var\())",
       lambda p: False)
barrer("sin console", {".ts"}, r"console\.(log|warn|error)\(", lambda p: False)
grandes = [f"{p.relative_to(P)} ({len(p.read_text(encoding='utf-8').splitlines())})"
           for p in archivos({".ts", ".html", ".css"}) if len(p.read_text(encoding="utf-8").splitlines()) > 200]
check(not grandes, f"ningún archivo de más de 200 líneas {grandes or ''}")
print()
print(f"{len(fallas)} FALLAS" if fallas else "TODO OK")
sys.exit(1 if fallas else 0)
