# Reporte — Lote L4 (H1.S1.M4) · Íconos 3D de categorías

> **AVANCE: 5 / 6 — 83,3 %. CI del PR #614 en ROJO: el guard `scripts/ci/sin_capturas.sh` rechaza los 56 assets nuevos (no están en su allowlist). Fuera del alcance del lote; propuesta en el PR, decide Pablo.**

- Fecha: 2026-12-05 · Plan: [l4-PLAN.md](./l4-PLAN.md) · Rama: `claude/mkt-iconos-3d` (desde `origin/dev` @ `045906ba5`)
- Peldaño de evidencia: **RUNS + inspección visual** para los assets (el script corre y produce los 14 con las dimensiones y pesos pedidos; las hojas se miraron). **No hay `VERIFIED` en app**: ningún widget los consume todavía (eso es H1.S5.M1) y no se pudo correr Flutter.
- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/614 (a `dev`, abierto, **no mergeado**).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L4.M1 | `modelar.py` modela por código y renderiza un ícono con Cycles, fondo transparente | `blender -b --factory-startup -P herramientas/iconos-3d/modelar.py -- <codigo> <png> 96 1600` | PASS · `l4-generar.log` (14 × `Saved:`) |
| L4.M2 | 14 masters 1080×1080 RGBA | `identify` | PASS · `l4-identify.txt` (14 × `1080x1080 srgba`) |
| L4.M3 | 42 WebP 120/240/360; el @3x más pesado pesa 20 662 B (almacen), tope 61 440 B | `identify` + `stat -c %s` | PASS · 14/14 `PASS` en `l4-identify.txt`, 0 `FAIL` |
| L4.M6 | Commit `91307c95a`, push y PR #614 a `dev` con comentario de hojas y evidencia | `gh api repos/.../pulls/614` | PASS · `l4-pr.txt` (`state=open merged=false`) |
| L4.M4 | Hojas de contacto claro y oscuro, a 200 px y a 40 px | `identify` + inspección (abajo) | PASS · hojas publicadas en https://claude.ai/artifact/RdecDBcL56ffKHicFmxfrW (privada de Pablo). Los PNG de `evidencia/` están ignorados por `.gitignore` (`**/evidencia/**/*.png`) y no se versionan |

## A medias
### L4.M5 — Declaración en pubspec + LICENCIA.md
- Qué anda: `pubspec.yaml` de `diseno_flutter` declara las 14 carpetas (`grep -c -- '- assets/categorias/'` = 14); `assets/categorias/LICENCIA.md` declara procedencia propia.
- Qué no anda: no se comprobó que Flutter resuelva los assets (sin `flutter pub get` ni `flutter build`).
- Qué falta exactamente: en una máquina con Flutter 3.44, `cd packages/diseno_flutter && flutter pub get` y un `Image.asset('assets/categorias/almacen/icono.webp', package: 'aportaya_diseno')` en un widget test (lo natural es hacerlo en H1.S5.M1).
- Dónde quedó: `packages/diseno_flutter/pubspec.yaml`, rama `claude/mkt-iconos-3d`. YAML válido (lo parsea `python3 -c "import yaml"`, ver Evidencia).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna | — |

## Evidencia
- `l4-generar.log`: corrida completa `herramientas/iconos-3d/generar.sh 96 1600`, `real 34m1.600s`, exit 0, 14 `Saved:` y los pesos de los 42 WebP.
- `l4-identify.txt`: `identify` + `file` + bytes de los 56 archivos, chequeo de tope @3x y conteos.

```text
webp: 42 (esperado 42)
masters: 14 (esperado 14)
pubspec entradas: 14 (esperado 14; cuenta líneas '- assets/categorias/')
PASS 20662 .../almacen/3.0x/icono.webp      ← el más pesado
PASS 11912 .../bebes/3.0x/icono.webp        ← el más liviano
```

### Revisión crítica de las hojas (miradas, no solo tomadas)
Primero salió un borrador (16 muestras, 500 px) que **no pasaba**, y se rehizo:
- el *shadow catcher* de Cycles dejaba un velo gris en todo el piso → el recorte tomaba el cuadro entero y a 40 px los íconos ocupaban un cuarto de la celda. Corrección: `exportar.py` conserva solo la sombra de contacto (atenuada por distancia al objeto) y encuadra todos con el mismo margen del 7 %;
- `hogar`: el techo estaba invertido (V) → corregido el signo del giro;
- `restaurantes`: tenedor y cuchillo cruzados formaban una «V»/tilde → cubiertos a los costados del plato (cubierto de mesa clásico);
- `ferreteria`: la llave quedaba tapada por el martillo → cruce en X con las dos cabezas arriba;
- `mascotas`: el hueso no se veía y la almohadilla era un trapecio → solo la pata, almohadilla ovalada;
- `deportes`: no se veían las costuras de la pelota → costuras de básquet (ecuador, meridiano y dos curvas laterales).

Render final (96 muestras, 1600 → 1080):
- **Coherencia**: misma cámara (85 mm, 22° de elevación, 18° de azimut), misma luz de tres puntos, mismo material arcilla con barniz, misma sombra de contacto. Paleta solo de `tokens.json`: verdes `g200–g800` y naranjas `o200–o700` dominan, con `crema`/`white` de apoyo y `ink`/`slate` en detalles; `err` solo en la manzana y el labial, `warn` en los faros. Se lee como una familia.
- **Legibilidad a 40 px** (ampliación ×2 en `l4-zoom-40px-*.png`): se reconocen los 14. Los más claros: hogar, salud (cruz de farmacia), moda (remera), educación (birrete), bebés (mamadera), mascotas (pata), restaurantes (plato y cubiertos), movilidad (auto). Más débiles:
  - `tecnologia`: el teléfono es angosto y ocupa poco ancho de la celda; se reconoce por la pantalla verde con íconos. En oscuro el cuerpo `ink` se funde con el fondo `#07130D` y la silueta la da solo la pantalla. Aceptable; si en el carrusel se ve flaco, acostarlo o sumar un auricular.
  - `belleza`: labial y perfume son finos; a 40 px se ve «labial + frasco» pero sin detalle.
  - `deportes`: la pesa se pierde un poco a 40 px; la pelota de básquet alcanza para leer «deporte».
  - `servicios`: engranaje con tilde. Se entiende como «servicio/trabajo hecho», pero también puede leerse como «configuración». Es el más abstracto porque la categoría es abstracta; **lo dejo como decisión para Pablo** (alternativas: maletín, persona con casco, timbre de recepción).
- **Claro vs oscuro**: en oscuro todo destaca bien (verdes y naranjas saturados sobre casi negro); la sombra de contacto se pierde sobre el fondo oscuro, lo que es esperable y no molesta. En claro (`crema`) la sombra ancla los objetos.
- Nada salió ilegible, así que no se rehizo ninguno más después del render final.

## Bloqueo de CI
- `Detectar impacto del cambio` falla en `bash scripts/ci/sin_capturas.sh`: «el cambio agrega 56 captura(s)». Lo reproduje local con `bash scripts/ci/sin_capturas.sh origin/dev`, exit 1. Son los 42 WebP y los 14 masters PNG de `packages/diseno_flutter/assets/categorias/`: assets del producto que la allowlist del guard (goldens, appiconset, mipmap, web/icons, landing/assets) no contempla.
- Lo destraba un cambio de una línea en `scripts/ci/` (sumar `^packages/diseno_flutter/assets/` a `ALLOWLIST`), o sacar los masters del repo y permitir solo los WebP. Es una decisión de **Pablo o de quien sea dueño del guard**: este lote no está autorizado a tocar `scripts/ci/`. La propuesta está en el comentario https://github.com/PabloArauzCaballero/PasanakuBackend/pull/614#issuecomment-7431841741.
- Los otros checks del PR pasan: `Bóveda, seguridad, carriles y despliegue coherentes` y `Esquema, semillas y prueba de humo`. El resto quedó en *skipped* porque el job de impacto falló.

## No cubierto
- Flutter: ni `flutter pub get` ni carga real del asset en un widget (no hay Flutter en el contenedor).
- Goldens y capturas en la app real (3 viewports × 2 temas): corresponden a H1.S5.M1, que todavía no existe.
- Reproducibilidad con otra versión de Blender: se probó **solo** con 4.0.2 (Ubuntu 24.04). El binario oficial de blender.org no se pudo bajar: el proxy de salida rechazó `download.blender.org` con 403.
- Ruido: la build de Ubuntu no trae OpenImageDenoise; con 96 muestras adaptativas y la reducción 1600 → 1080 no se ve grano en las hojas, pero no se midió.

## Desvíos del plan
- El plan y el reporte del lote viven en `evidencia/l4-*` y no en el `PLAN.md` padre, porque la orden solo autoriza tocar esas rutas. La fila H1.S1.M4 del plan padre la actualiza la orquestadora.
- Blender por apt (4.0.2) en lugar del binario oficial (bloqueado por el proxy).
- El master se entrega como PNG 1080 en `fuente/` (no se declara en pubspec → no entra al bundle). Pesa ~1 MB por ícono (11 MB en total en el repo).

## Riesgos residuales
- 11 MB de PNG master versionados en git sin LFS (el repo no tiene reglas LFS). Si molesta, se pueden sacar del repo y regenerarlos con el script cuando haga falta.
- Si cambia la lista de categorías (A1), hay que agregar o quitar la función en `modelar.py` y regenerar (≈2,5 min por ícono en 4 CPU).
- El candado `blocker_gate.py` marca `H9.S1.M5 [BLOQUEADO]` en `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`, que es de **otro trabajo** y queda fuera del alcance de este lote: no se tocó.

## Decisiones y ambigüedades
- A1 (lista de categorías): se usaron los 14 códigos de la orden; los confirma **Pablo** antes del merge.
- Estructura de densidades de Flutter (`icono.webp`, `2.0x/`, `3.0x/`) y nombre `icono.webp`: confirmar con quien implemente `CarruselDeCategorias` (H1.S5.M1).
- `servicios` (engranaje + tilde): la metáfora la confirma **Pablo**.
- `salud` usa la cruz verde (farmacia), no la roja (Cruz Roja), para no usar un emblema protegido y para respetar la paleta.
