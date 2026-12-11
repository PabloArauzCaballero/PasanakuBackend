> **AVANCE: 2 / 2 — 100 % de las filas de mi lista (dec7-atlas H1.S1.M4 y dec4-atlas H1.S1.M3 en HECHO). dec3-atlas-campania H2.S2.M2 queda como estaba: exige AVD/teléfono.**

# Reporte — dec11 lote19 (filas de ATLAS que piden stack)

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote19-20261211`
- Peldaño de evidencia: recorrido, kyc+almacén y dobles Flutter: `VERIFIED` (runtime observado, capturas miradas). Arreglo de plataforma: `TESTED` (testBarrido, comun-web, kyc y identidad webTest/test en verde: `evidencia/gates-gradle.txt`; verificar_criterios, matriz_negativa 310/0 huecos, bóveda, generadores y gateway sin diff).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec7-atlas H1.S1.M4 (H2.S2.M2) | Stack local de 11 servicios + MinIO + `ng serve`; recorrido de 57 rutas × 3 viewports × 2 temas | `yarn playwright test -c playwright.real.config.ts recorrido-3x2 --trace off` | PASS `1 passed (4.1m)`; 342 celdas: 0 http ≥ 400, 0 desbordes (`evidencia/recorrido-matriz.json`) |
| dec7-atlas H1.S1.M4 (H3.S3.M1) | Alta con fotos a MinIO → aprobación → ACTIVO/BASICO → login | `python3 h7_flujo_aprobada.py` | PASS `evidencia/kyc-minio-h7s1m3-salida.txt` |
| dec7-atlas H1.S1.M4 (H6.S3.M8) | Declarada fuera del alcance de la nube (gama media); fila de origen 2026-10-11-alta-atlas-sesion-premium H6.S3.M8 | — | doble del medidor 15/15 |
| dec4-atlas H1.S1.M3 | `clasificacion.md` con doble en tres niveles por fila | `flutter test test/identidad` · pose/escáner/vida · candado/rendimiento | 228/228 · 26/26 · 15/15 |
| Hallazgo `PUT …/borrador` 401 | Causa demostrada y arreglada (sin cerrar H10.S2.M2) | `repro_borrador.py` + `gradlew :plataforma:comun-web:test --tests '*BearerQueNoTumba*'` | antes/después en `evidencia/borrador-ANTES.txt` y `borrador-DESPUES.txt`; test 7/7 |

## A medias
### dec3-atlas-campania H2.S2.M2
- Qué anda: nada nuevo; el recorrido contra el stack web lo cubre la fila de dec7 (arriba).
- Qué no anda: la fila pide AVD/teléfono/cuenta de ensayo (hardware).
- Qué falta exactamente: correr el alta en un AVD o teléfono con rostro real.
- Dónde quedó: sin cambios, no se tocó.

## Pendiente
Ninguno de mi lista. H10.S2.M2, H10.S2.M4, H6.S3.M8, H6.S2.M3 siguen abiertas por hardware (ver clasificación).

## Evidencia
`docs/trabajo/2026-12-11-dec11-lote19/evidencia/`: `recorrido-*`, `rutas.json`, `stack-*`, `kyc-minio-h7s1m3-salida.txt`, `flutter-*.txt`, `borrador-ANTES/DESPUES.txt`, `repro_borrador.py`.
Capturas (342) quedan fuera del repo (regla 40); miradas: `/sistemas/proveedores` 390 oscuro (11 proveedores, sin error), `/cumplimiento/verificaciones` 1440 claro (estado vacío orientador), `/ayuda` 390 claro (sin desborde).

## Causa del 401 en `PUT …/borrador`
1. La ruta es de `kyc` (`kyc.yaml`), no de `identidad`. Contra `identidad` (como el proxy de dec3) responde 401 por denegar-por-omisión; por ruta completa responde 200 (`borrador-ANTES.txt`).
2. Defecto real adicional: en una ruta `@Publico`, un `Authorization` inservible (vencido, revocado, basura) daba 401 porque el servidor de recursos valida el Bearer aunque la ruta sea abierta. Arreglo: `BearerQueNoTumbaLasRutasAbiertas` (plataforma/comun-web): en ruta abierta un token que no decodifica se ignora; en ruta cerrada sigue siendo 401; un token válido se conserva.

## No cubierto
Kong real (se usó `proxy_local.py` por ruta completa); AVD/teléfono; las 18 rutas redirigidas por permiso del rol ADMIN no se recorrieron con otros roles; MinIO es `bitnamilegacy/minio` (quay.io no resuelve aquí), no la imagen del compose.

## Desvíos del plan
Se regeneraron los clientes Angular/Dart (una pasada incompleta dejó `conjunto.ts` ausente y `ng serve` fallaba): infraestructura de entorno, no cambia el repo (gitignorados).

## Riesgos residuales
El arreglo es de plataforma: toca a todos los servicios; en rutas abiertas decodifica el token dos veces (costo mínimo, solo con Bearer presente).

## Decisiones y ambigüedades
Candado en web: supuesto (opción recomendada) la web no bloquea al arrancar, a confirmar con Pablo.
