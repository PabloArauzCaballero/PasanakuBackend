#!/usr/bin/env python3
"""Las reglas propias del frontend como barrido de texto (docs/planes/10 §6).

    python3 scripts/verificar_frontend.py diseno|ui|movil|backoffice|web|portal-socios|todo

Corre en el `lint` de cada app hasta que F1 las escriba como custom_lint (Flutter) y
reglas de angular-eslint (Angular). Enumera; no revisa.

  1 · sin red en vista        dio/http/HttpClient/fetch fuera de dominio/ y nucleo/
  2 · sin literal de diseno   Color(0x, Colors., EdgeInsets.all(N), fontFamily:, hex, px sueltos fuera de tokens
      (portal-socios, además: rem/px dentro de minmax(), stroke-width y r="N" de SVG)
  3 · sin formato de dinero   NumberFormat, toStringAsFixed, toFixed, Intl.NumberFormat fuera de Monto/formatear
  4 · sin plataforma en vista Platform.is* fuera de infraestructura/ (ADR-036)
  5 · tamano                  archivo de pantalla/componente > 200 lineas bloquea
  6 · sin print               print/debugPrint/console.* en runtime
  7 · shell intacto           (informativo) que archivos del shell existen
  8 · variable CSS existente  (backoffice) var(--x) solo si x es token, de una hoja global o se declara en algún
      componente (p. ej. una propiedad que el padre le pasa al hijo). DEUDA_DE_VARIABLES lista lo ya roto, con dueño.
"""
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import verificar_estados_frontend as estados  # noqa: E402  (regla 95.2)

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

R = pathlib.Path(__file__).resolve().parent.parent
fallas = []


def check(ok, msg):
    print(f"  {'OK   ' if ok else 'FALLA'} · {msg}")
    if not ok:
        fallas.append(msg)


def archivos(raiz, sufijos, excluir=()):
    for p in raiz.rglob("*"):
        if p.suffix in sufijos and p.is_file() and not any(e in p.as_posix() for e in excluir):
            yield p


def barrer(nombre, raiz, sufijos, patron, permitido, excluir=("/test/", "/generado/", ".spec.", ".g.dart", "node_modules", "/e2e/")):
    hallazgos = []
    for p in archivos(raiz, sufijos, excluir):
        if permitido(p):
            continue
        for n, linea in enumerate(p.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
            if re.search(patron, linea) and "// permitido:" not in linea and "/* permitido:" not in linea:
                hallazgos.append(f"{p.relative_to(R)}:{n}")
    check(not hallazgos, f"{nombre} {hallazgos[:5] or ''}")


# Undefined custom properties that already existed when control 8 was added (2026-12-12, L5), by file and owner.
# Listed, not failing: a NEW name in any file (these included) fails. Remove the entry when its owner fixes it.
_L8 = "dependencia de L8"
_SIN = "deuda sin carril"
DEUDA_DE_VARIABLES = {
    "layout/campana-de-notificaciones.ts": (_SIN, {"danger-surface", "danger-ink", "surface-3"}),
    "rutas/tablero/tarjeta-de-bandeja.ts": (_SIN, {"f-mono", "r-xs", "t-rapida"}),
    "rutas/admisiones/tabla-de-admisiones.ts": (_SIN, {"color-primario", "f-mono"}),
    "rutas/admisiones/historial-de-admision.ts": (_SIN, {"sh-1"}),
    "rutas/grupos/listado-de-grupos.ts": (_SIN, {"color-primario"}),
    "rutas/cumplimiento/descargos/descargos.css": (_SIN, {"f-mono"}),
    "rutas/sistemas/bitacora/cajon-detalle-evento.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/bitacora/pantalla-bitacora.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/cuentas-de-servicio/pantalla-cuentas-de-servicio.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/permisos-internos/pantalla-permisos-internos.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/catalogos-operativos/pantalla-catalogo-operativo-detalle.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/catalogos-operativos/modal-cambiar-estado-elemento.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/catalogos-operativos/pantalla-catalogos-operativos.ts": (_SIN, {"f-mono"}),
    "rutas/sistemas/usuarios-internos/pantalla-usuarios-internos.css": (_SIN, {"f-mono"}),
    "rutas/sistemas/usuarios-internos/pantalla-usuario-interno-detalle.ts": (_SIN, {"f-mono", "link"}),
    "rutas/operacion/recargas/ficha-de-recarga.ts": (_SIN, {"t-titulo-chico"}),
    "rutas/operacion/entregas/mesa-de-entrega.ts": (_SIN, {"t-lg"}),
    "nucleo/tabla/tabla-de-datos-virtualizada.css": (_SIN, {"rojo-texto"}),
    "rutas/sistemas/operaciones/seccion-payload-ejemplo.ts": (_L8, {"fondo-tarjeta", "borde-tarjeta", "fondo-control", "f-mono", "fondo-panel"}),
    "rutas/sistemas/operaciones/seccion-arbol-decisiones.ts": (_L8, {"text-suave", "fondo-tarjeta", "borde-tarjeta", "color-ok", "color-aviso", "color-peligro", "f-mono", "text-apagado"}),
    "rutas/sistemas/operaciones/seccion-tablas-impactadas.ts": (_L8, {"text-suave", "f-mono", "text-apagado", "fondo-control", "fondo-control-hover"}),
    "rutas/sistemas/operaciones/seccion-contratos-dto.ts": (_L8, {"fondo-tarjeta", "borde-tarjeta", "text-apagado", "f-mono", "fondo-control", "text-suave"}),
    "rutas/sistemas/operaciones/tabla-operaciones.ts": (_L8, {"f-mono", "text-apagado", "fondo-panel", "borde-tabla", "brand-borde", "text-suave", "fondo-control", "fondo-control-hover"}),
    "rutas/sistemas/flujos/pantalla-flujos.ts": (_L8, {"fondo-tarjeta", "borde-tarjeta", "f-mono", "text-apagado", "fondo-control", "text-suave", "fondo-control-hover", "brand-borde"}),
}
_DECLARA = re.compile(r"--([\w-]+)\s*:|style\.--([\w-]+)|setProperty\(\s*['\"]--([\w-]+)")


def _declaradas(texto):
    return {next(g for g in m.groups() if g) for m in _DECLARA.finditer(texto)}


def variables_css(raiz, globales, componentes):
    """Control 8: every var(--x) names a token, a global sheet property or one some component declares."""
    tokens = R / "packages/tokens/generado/tokens.css"
    if not tokens.exists():
        check(False, "variable CSS existente: falta packages/tokens/generado/tokens.css (corré node packages/tokens/scripts/a-css.mjs)")
        return
    conocidas = _declaradas(tokens.read_text(encoding="utf-8"))
    for g in globales:
        conocidas |= _declaradas(g.read_text(encoding="utf-8"))
    for c in componentes:
        for p in archivos(c, {".ts", ".html", ".css"}, (".spec.", "node_modules")):
            conocidas |= _declaradas(p.read_text(encoding="utf-8", errors="ignore"))
    nuevas, deuda = [], []
    for p in archivos(raiz, {".ts", ".html", ".css"}, (".spec.", "node_modules")):
        rel = p.relative_to(raiz).as_posix()
        dueno, toleradas = DEUDA_DE_VARIABLES.get(rel, ("", set()))
        for n, linea in enumerate(p.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
            for nombre in re.findall(r"var\(\s*--([\w-]+)", linea):
                if nombre in conocidas:
                    continue
                (deuda if nombre in toleradas else nuevas).append(f"{p.relative_to(R)}:{n} --{nombre}" + (f" ({dueno})" if nombre in toleradas else ""))
    if deuda:
        print(f"  DEUDA · {len(deuda)} var(--x) sin definir ya registradas en DEUDA_DE_VARIABLES: {deuda[:3]} …")
    check(not nuevas, f"var(--x) solo con tokens o propiedades declaradas {nuevas[:8] or ''}")


def movil():
    raiz = R / "apps/movil/lib"
    print("=== apps/movil (Flutter) ===")
    barrer("sin red en vista", raiz, {".dart"}, r"\b(Dio\(|HttpClient\(|http\.get|http\.post)",
           lambda p: "/dominio/" in p.as_posix())
    barrer("sin literal de diseño", raiz, {".dart"}, r"(Color\(0x|Colors\.(?!transparent)[a-z]|EdgeInsets\.(all|symmetric|only)\(\s*\d|fontSize:\s*\d|fontFamily:\s*')",
           lambda p: p.name == "tokens.dart")
    # La sonda H6 calcula y muestra duración de cuadros en milisegundos, no dinero.
    barrer("sin formato de dinero", raiz, {".dart"}, r"(NumberFormat|toStringAsFixed|double\.parse|num\.parse)",
           lambda p: p.name in ("formatear.dart", "monto.dart", "main_h6_s3_m8_profile.dart"))
    barrer("sin plataforma en vista", raiz, {".dart"}, r"Platform\.is[A-Z]",
           lambda p: "/infraestructura/" in p.as_posix())
    # Única excepción: diagnóstico HTTP anonimizado y gated por debug/profile (`_diagnosticoActivo`); en
    # release no registra. El resto de print/debugPrint sigue siendo un fallo.
    barrer(
        "sin print",
        raiz,
        {".dart"},
        r"\b(print|debugPrint)\(",
        lambda p: p.name == "diagnostico_api.dart"
        and "if (!_diagnosticoActivo) return;" in p.read_text(encoding="utf-8"),
    )
    # Disciplina del buscador: un select se arma SOLO con `CampoDeSeleccion`, que con
    # más de 12 opciones abre la hoja con buscador. Un `DropdownButton` o un
    # `showDatePicker` suelto en una pantalla se saltea esa regla (y el segundo trae el
    # modo de texto `mm/dd/yyyy` que nadie entiende; las fechas van con `CampoDeFecha`).
    barrer("selects y fechas solo con el sistema de diseño", raiz, {".dart"},
           r"\b(DropdownButton(FormField)?|DropdownMenu|showDatePicker)\b", lambda p: False)
    # Ningún desplegable dentro del sistema de diseño puede saltarse la hoja.
    # Los menús de acción solo se admiten con una excepción comentada por línea.
    raiz_diseno = R / "packages/diseno_flutter/lib"
    barrer("selects con hoja también en diseno_flutter", raiz_diseno, {".dart"},
           r"\b(DropdownButton(FormField)?|DropdownMenu|PopupMenuButton)\b|showMenu\s*\(",
           lambda p: False)
    # `texto_del_contrato.dart` queda fuera por lo mismo que `tokens.dart`: es DATO, no
    # código. Es el contrato de adhesión y el tarifario que se le muestran a la persona,
    # y su largo lo decide lo que el contrato tiene que decir. La regla existe para que
    # no haya widgets de 600 líneas, no para acortar una cláusula.
    grandes = [f"{p.relative_to(R)} ({len(p.read_text(encoding='utf-8', errors='ignore').splitlines())})"
               for p in archivos(raiz, {".dart"}, ("tokens.dart", "texto_del_contrato.dart"))
               if len(p.read_text(encoding="utf-8", errors="ignore").splitlines()) > 200]
    check(not grandes, f"ningún archivo de más de 200 líneas (texto_del_contrato.dart es dato y queda fuera) {grandes or ''}")
    for shell in ("navegacion/rutas.dart", "dominio/cliente.dart", "proveedores/sesion.dart"):
        check((raiz / shell).exists(), f"el shell tiene {shell}")


def angular(app):
    raiz = R / f"apps/{app}/src/app"
    print(f"=== apps/{app} (Angular) ===")
    barrer("sin red en vista", raiz, {".ts"}, r"((?<!provide)HttpClient\b|fetch\(|XMLHttpRequest)",
           lambda p: "/nucleo/" in p.as_posix() or "/dominio/" in p.as_posix() or p.name.endswith(".server.ts") or p.name == "app.config.ts")
    barrer("sin literal de diseño", raiz, {".ts", ".html", ".css"}, r"(#[0-9a-fA-F]{3,6}\b|(?<![\w-])\d+px\b|font-family:(?!\s*var\())",
           lambda p: False)
    barrer("sin formato de dinero", raiz, {".ts", ".html"}, r"(toFixed\(|Intl\.NumberFormat|'Bs '|\"Bs \")",
           lambda p: p.name.startswith("monto") or p.name.startswith("formatear"))
    barrer("sin console", raiz, {".ts"}, r"console\.(log|warn|error)\(", lambda p: p.name == "main.ts")
    if app == "portal-socios":
        # R0-637 H9: medidas sueltas que el patrón de arriba no ve — rem/px dentro de minmax(), grosor de trazo y radio de
        # SVG. Van como token (--s*, --borde-*) o como propiedad CSS con nombre propio declarada en el componente.
        barrer("sin medida suelta en minmax/trazo/radio", raiz, {".ts", ".html", ".css"},
               r"(minmax\([^;]*?(?<![\w-])\d+(\.\d+)?(rem|px)|stroke-width:\s*\d|\sr=\"\d)", lambda p: False)
    if app == "backoffice":
        sin_estados = estados.estados_sin_resolver(raiz)
        check(not sin_estados, f"pantallas con datos de red resuelven los cuatro estados (95.2) {sin_estados[:5] or ''}")
        variables_css(raiz, [R / f"apps/{app}/src/styles.css", R / "packages/ui/src/estilos.css"], [raiz, R / "packages/ui/src"])
    grandes = [f"{p.relative_to(R)} ({len(p.read_text(encoding='utf-8', errors='ignore').splitlines())})" for p in archivos(raiz, {".ts", ".html"})
               if len(p.read_text(encoding="utf-8", errors="ignore").splitlines()) > 200]
    check(not grandes, f"ningún archivo de más de 200 líneas {grandes or ''}")
    tutoriales()
    ui = R / "packages/ui/src"
    if ui.exists():
        barrer("sin literal de diseño en @aportaya/ui", ui, {".ts", ".html", ".css"}, r"(#[0-9a-fA-F]{3,6}\b|(?<![\w-])\d+px\b|font-family:(?!\s*var\())", lambda p: False)


def diseno():
    raiz = R / "packages/diseno_flutter/lib"
    print("=== packages/diseno_flutter (Flutter) ===")
    barrer("sin red en el sistema de diseño", raiz, {".dart"}, r"\b(Dio\(|HttpClient\(|http\.get|http\.post)", lambda p: False)
    barrer("sin literal de diseño", raiz, {".dart"}, r"(Color\(0x|Colors\.(?!transparent)[a-z]|EdgeInsets\.(all|symmetric|only)\(\s*\d|fontSize:\s*\d|fontFamily:\s*')",
           lambda p: p.name == "tokens.dart")
    barrer("sin formato de dinero", raiz, {".dart"}, r"(NumberFormat|toStringAsFixed|double\.parse|num\.parse)",
           lambda p: p.name in ("formatear.dart", "monto.dart"))
    barrer("sin plataforma", raiz, {".dart"}, r"Platform\.is[A-Z]", lambda p: False)
    barrer("sin print", raiz, {".dart"}, r"\b(print|debugPrint)\(", lambda p: False)
    grandes = [f"{p.relative_to(R)} ({len(p.read_text(encoding='utf-8', errors='ignore').splitlines())})" for p in archivos(raiz, {".dart"}, ("tokens.dart", "/catalogo/"))
               if len(p.read_text(encoding="utf-8", errors="ignore").splitlines()) > 200]
    check(not grandes, f"ningún archivo de más de 200 líneas (catalogo/ es datos y queda fuera) {grandes or ''}")


def ui():
    raiz = R / "packages/ui/src"
    print("=== packages/ui (Angular) ===")
    barrer("sin red en el sistema de diseño", raiz, {".ts"}, r"(HttpClient\b|fetch\(|XMLHttpRequest)", lambda p: False)
    barrer("sin literal de diseño", raiz, {".ts", ".html", ".css"}, r"(#[0-9a-fA-F]{3,6}\b|(?<![\w-])\d+px\b|font-family:(?!\s*var\())",
           lambda p: False)
    barrer("sin formato de dinero", raiz, {".ts", ".html"}, r"(toFixed\(|Intl\.NumberFormat|parseFloat\(|'Bs '|\"Bs \")",
           lambda p: p.name.startswith("monto") or p.name.startswith("formatear"))
    barrer("sin console", raiz, {".ts"}, r"console\.(log|warn|error)\(", lambda p: False)
    grandes = [f"{p.relative_to(R)} ({len(p.read_text(encoding='utf-8', errors='ignore').splitlines())})" for p in archivos(raiz, {".ts"}, ("/catalogo/", ".spec.ts"))
               if len(p.read_text(encoding="utf-8", errors="ignore").splitlines()) > 200]
    check(not grandes, f"ningún archivo de más de 200 líneas (catalogo/ es datos y queda fuera) {grandes or ''}")
    piezas = sorted(d.name for d in raiz.iterdir() if d.is_dir() and d.name not in ("catalogo",))
    sin_archivo = [d for d in piezas if not (raiz / d / f"{d}.ts").exists()]
    check(not sin_archivo, f"cada pieza tiene su archivo con el mismo nombre {sin_archivo or ''}")


def tutoriales():
    """El motor de tutoriales que comparten el backoffice y el sitio (packages/tutoriales).

    Vive fuera de `src/app`, así que ni `ng lint` ni el barrido de las apps lo alcanzan:
    las mismas reglas se aplican acá a mano.
    """
    raiz = R / "packages/tutoriales/src"
    # Lo barren las dos apps que lo consumen; con barrerlo una vez alcanza.
    if not raiz.exists() or tutoriales.ya:
        return
    tutoriales.ya = True
    print("=== packages/tutoriales (Angular) ===")
    barrer("sin red fuera del puerto", raiz, {".ts"}, r"(HttpClient\b|fetch\(|XMLHttpRequest)", lambda p: False)
    barrer("sin literal de diseño", raiz, {".ts", ".html", ".css"}, r"(#[0-9a-fA-F]{3,6}\b|(?<![\w-])\d+px\b|font-family:(?!\s*var\())", lambda p: False)
    barrer("sin console", raiz, {".ts"}, r"console\.(log|warn|error)\(", lambda p: False)
    grandes = [f"{p.relative_to(R)} ({len(p.read_text(encoding='utf-8', errors='ignore').splitlines())})" for p in archivos(raiz, {".ts"})
               if len(p.read_text(encoding="utf-8", errors="ignore").splitlines()) > 200]
    check(not grandes, f"ningún archivo de más de 200 líneas {grandes or ''}")


tutoriales.ya = False


def main():
    que = sys.argv[1] if len(sys.argv) > 1 else "todo"
    if que in ("diseno", "todo"):
        diseno()
    if que in ("ui", "todo"):
        ui()
    if que in ("tutoriales", "todo"):
        tutoriales()
    if que in ("movil", "todo"):
        movil()
    if que in ("backoffice", "todo"):
        angular("backoffice")
    if que in ("web", "todo"):
        angular("web")
    if que in ("portal-socios", "todo"):
        angular("portal-socios")
    print()
    if fallas:
        print(f"{len(fallas)} FALLAS")
        return 1
    print("TODO OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
