> **AVANCE: 5 / 5 — 100,0 %.** (microtareas de esta sesión; las filas de origen de los 7 planes **siguen A MEDIAS**: ver «A medias»)

# Reporte — dec4 cierres: planes chicos abiertos

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-cierres-20261209` (desde `origin/dev` 91187c954)
- Peldaño de evidencia alcanzado: **VERIFIED** para el rechazo de la pausa (servicios reales sobre Postgres real, base descartable); **TESTED contra doble** para el tablero de sistemas y el contract de subastas. Ninguna fila de origen llega a `REGRESSION_VERIFIED`: no se cierra ninguna con «listo».
- Sin código de producto tocado: solo `docs/trabajo/**` (planes, evidencia y andamiaje Python de base descartable).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pausa del piloto contra servicios VIVOS: alta → 422 `AP-CU01-14` {maximo:0}, grupo nuevo → 422 `AP-CU20-09` {maximo:0}; pago en marcha 201 y reintento con la misma clave 200 con el mismo `pagoId`; mayor cuadrado | `python3 evidencia/h1s1m1_pausa_viva.py` | PASS · `evidencia/H1S1M1-parteA-alta-y-pago.txt`, `…parteB-grupo.txt` |
| H1.S1.M2 | Tablero de sistemas (`GET /indicadores/operacion/endpoints`) de `auditoria` real contra doble de Prometheus en tres niveles + autorización negativa | `python3 evidencia/h1s1m2_sistemas.py` | PASS contra DOBLE · `evidencia/H1S1M2-sistemas-doble-prometheus.txt` |
| H1.S1.M3 | `CesionRepositorio` y las 4 tablas ya no tienen referencias Java; contract `contract_l2s1m2_subastas.sql` simulado en tres niveles | `grep -rn CesionRepositorio servicios` (vacío) + psql | PASS contra DOBLE · `evidencia/H1S1M3-contraer-simulacro.txt` |
| H1.S1.M4 | Búsqueda de trace nuevo del intermitente de `invitacion.e2e` | `gh api …/actions/runs?branch=dev&status=failure` + jobs | PASS (sin trace nuevo; los 2 últimos fallos son otros jobs) |
| H1.S1.M5 | Re-triage escrito de las filas que exigen a Pablo | lectura de los planes | PASS · tabla en PLAN.md |

### Salida literal recortada (H1.S1.M1)
```text
alta nueva  POST /usuarios      -> (422, ('AP-CU01-14', {'maximo': 0}))
grupo nuevo POST /grupos        -> 422 ('AP-CU20-09', {'maximo': 0})
pago en marcha (1.a vez)        -> (201, {'pagoId': 'a8a18e06-…'})
pago, MISMA clave (idempotencia)-> (200, {'pagoId': 'a8a18e06-…'})
ANTES   obligaciones_PAGADO|17  pagos|11  mayor_SUM_debe|17000.00  mayor_SUM_haber|17000.00  asientos_descuadrados|0
FINAL   obligaciones_PAGADO|18  pagos|12  asientos|26  mayor_SUM_debe|17500.00  mayor_SUM_haber|17500.00  asientos_descuadrados|0
CONTROL (topes por defecto) alta -> (422, ('AP-CU01-11', {}))   ← ya no es AP-CU01-14
```
Asiento 26 = «Aporte cobrado, pago a8a18e06-…» (PAGO, CONFIRMADO), 500.00 al debe y al haber. Grupos 3 y cupos 12 no cambiaron en toda la corrida.

## A medias
### produccion-beta H2.S1.M3 (D31, regla 91)
- Qué anda: el rechazo vivo de altas de persona y de grupo con tope 0, y que un pago en marcha se acredita una vez y cuadra durante la pausa (evidencia arriba).
- Qué no anda: nada de lo probado. Sin decidir: si la pausa debe frenar la **activación** de un grupo ya conformado (CU-69); hoy el tope solo mira altas.
- Qué falta exactamente: decisión de Pablo sobre CU-69 (`DECISION_REQUIRED`; D31 no la nombra). Si frena, implementar y repetir esta corrida.
- Dónde quedó: solo docs; compila (no se tocó código).

### recorridos H2.S1.M2 (sistemas, H6.S3.M4)
- Qué anda: la API real de `auditoria` contra el doble de Prometheus en tres niveles y la autorización negativa (403/401).
- Qué no anda: no se ejercitó Prometheus ni el Collector reales ni la pantalla.
- Qué falta exactamente: levantar Prometheus + Collector, un operador con `TABLERO_SISTEMAS_VER`, y capturas 3 viewports × 2 temas comparadas contra la fuente.
- Dónde quedó: solo evidencia en `docs/trabajo/2026-12-09-dec4-cierres/evidencia/`.

### impl3-producto H3.S1.M5
- Qué anda: código retirado en `dev`; el contract aborta con filas y borra sin ellas (doble).
- Qué no anda: las 4 tablas siguen en TEST.
- Qué falta exactamente: Pablo cuenta filas en TEST con respaldo restaurado y aplica el contract (destructivo sobre algo compartido).
- Dónde quedó: sin cambios de esquema.

### Siguen A MEDIAS sin cambio (dependen de Pablo o de un insumo que no existe)
kong H1.S3.M5 (ticket GitHub y reclonado, D20) · kong H6.S1.M10 (trace de CI nuevo) · deep-link H3.S1.M2 (iPhone con TestFlight) · dec3-cierres H1.S1.M6–M8 y dec3-cierres-2 H1.S1.M3–M4 (reflejan las anteriores) · recorridos H2.S4.M1 (60 filas de otros planes, no revisadas una por una). Detalle y qué las destraba: PLAN.md «Re-triage».

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| 2026-09-28-testflight-ios | fuera de alcance (pedido) | iPhone de Pablo |

## Evidencia
Índice en `docs/trabajo/2026-12-09-dec4-cierres/evidencia/`: `H1S1M1-parteA-alta-y-pago.txt`, `H1S1M1-parteB-grupo.txt`, `H1S1M2-sistemas-doble-prometheus.txt`, `H1S1M3-contraer-simulacro.txt`, scripts `h1s1m1_pausa_viva.py`, `h1s1m2_sistemas.py`, `prometheus_doble.py`, `cuenta_servicio_grupos.py`. Stack: `ensayo/levantar.sh` (8 servicios) + `transparencia` y `tarifas` lanzados con `lanzar.py` (las necesita grupos para etapa y tarifario). Secretos de la cuenta de servicio sintética solo en `/tmp/ensayo-ejec4` (enmascarados en las salidas pegadas).

## No cubierto
- Reversa del pago hecho durante la pausa (regla 91.6.4) y redondeo: no aplican al cambio, pero el pago real sí generó asiento; la reversa no se ejercitó.
- Control de grupos con tope por defecto (crearía un grupo en la base local).
- Pantalla de sistemas y Prometheus/Collector reales; salud de servicios (`consultarSaludDeServicios`).
- Todo contra servicios locales y Postgres local, no contra TEST. El simulacro del contract usó tablas-doble mínimas (id/FK), no el DDL viejo.
- Gates de código (`testBarrido`, `spotlessApply`): no corridos, porque no se tocó código Java/Dart (solo docs y scripts Python bajo `docs/`).

## Desvíos del plan
- La corrida de H1.S1.M1 salió en dos partes (A: alta y pago; B: grupo) porque la obligación PENDIENTE se consume en la primera y el grupo exigía `transparencia` y `tarifas` levantados; B omite el pago a propósito.
- Se levantaron `transparencia` y `tarifas` además de los 8 servicios del ensayo.

## Riesgos residuales
- CI de `dev` rojo observado (no es de este trabajo, no se arregló, regla 00 §3): job `14 · integrationTest`, `CU10ConsultaConcurrenciaTest > concurrencia: dos réplicas del trabajo ven la misma recarga pagada` (nucleo-financiero, run 48327057659, 703 tests, 1 falla). Toca dinero (idempotencia/asiento único): conviene triage del dueño de `nucleo-financiero`.
- «DESPUÉS» de la parte A leyó 25 asientos con el mayor ya en 17500.00; el asiento 26 se asienta con retraso (consistencia eventual, regla 98.4) y quedó visible en el estado final.

## Decisiones y ambigüedades
- Doble de Prometheus y tablas-doble del contract: declarados como dobles (regla 65); no sustituyen la verificación real.
- Ambigüedad: ¿la pausa debe frenar CU-69? Supuesto: no (solo altas, como D31 y el código). Confirmar con Pablo.
- Cita de decisiones: D31 (topes del piloto, 2026-12-09), D20 (reclonado), D27 (conteo 0 para contraer subastas), D28 (cobro por cuerpo retirado).
