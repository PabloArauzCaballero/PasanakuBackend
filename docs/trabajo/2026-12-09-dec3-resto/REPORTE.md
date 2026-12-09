> **AVANCE: 1 / 4 filas pedidas HECHO — 25,0 %.** (H3.S1.M1 HECHO; H2.S1.M3, H2.S1.M2 y H2.S4.M1 siguen A MEDIAS con causa). Planes: produccion-beta 7/8 · recorridos 8/9 (`plan_status.py`).

- Fecha: 2026-12-09 · Rama: `claude/dec3-dec2-resto-20261209` · Peldaño: H3.S1.M1 `TESTED`-documental (comprobación de rutas); comercial positivo `VERIFIED` en stack local (sin regresión completa).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| produccion-beta H3.S1.M1 (D32) | Inventario aprobado por Pablo; 189/189 refs ruta:línea existen; hash = aprobado | script en `produccion-beta/evidencia/H3.S1.M1-rutas.txt` | PASS |
| tableros H5.S2.M2 (mitad positiva, dentro de recorridos H2.S1.M2) | Tablero comercial con COMERCIAL: pantalla = API = tabla = origen; capturas 3×2 vistas | `yarn playwright test -c playwright.real.config.ts tableros` | 3 passed. Verificado en stack local; el recorrido en TEST lo hace el orquestador desde la Mac |

## A medias
### recorridos H2.S1.M2 — sistemas (H6.S3.M4)
- Qué anda: comercial completo. Qué no anda: sistemas, sin Prometheus local. Falta: Prometheus + Collector + operador con `TABLERO_SISTEMAS_VER`, simulación de tres niveles (regla 65) no hecha. Dónde quedó: solo documentación y `tableros.real.ts`.
### produccion-beta H2.S1.M3 — pausa
- Qué anda: pausa con tope 0 probada contra Postgres y arranque integrado. Qué no anda: rechazo contra servicio vivo con pagos en marcha (no ejercitado). Falta: crear grupo/alta con topes 0 por API y comparar conteos; frenar CU-69 es DECISION_REQUIRED (D31 no lo nombra) → Pablo.
### recorridos H2.S4.M1 — triage
- Qué anda: muestreo de causas de las 60 filas (ver fila del plan). Qué no anda: no se revisaron una por una. Falta: revisión fila por fila; la mayoría exige Flutter/teléfono/TEST/credencial de Pablo o son defectos B1/B8/B11/B32. Dónde quedó: documentación.

## Pendiente
Ninguna fila nueva.

## Evidencia
`docs/trabajo/2026-12-09-dec2-recorridos/evidencia/tableros/corrida-comercial-positiva.txt`; `docs/trabajo/2026-12-09-dec2-produccion-beta/evidencia/H3.S1.M1-rutas.txt`.

## No cubierto
Tablero de sistemas; rechazo vivo de pausa; tres viewports solo para comercial/financiero; regresión completa del backoffice; gates de CI (no se tocó código de producción, solo un spec E2E real, un script de ensayo y docs).

## Desvíos del plan
`perfil_interno.py` inserta `usuario_interno` en la base descartable del ensayo (andamiaje; el alta real no enrola TOTP). No se sembró en el generador de dev para no tocar catálogos.

## Riesgos residuales
El spec positivo depende de que el ensayo asigne COMERCIAL (no corre en CI). `gradlew.bat` aparecía modificado por fin de línea; se descartó.

## Decisiones y ambigüedades
Ninguna nueva. D32 citada en H3.S1.M1.
