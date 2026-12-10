> **AVANCE: 4 / 5 — 80,0 %.** (5 filas del lote 7: H1.S1.M16 de `tanda2-l1` y sus espejos H1.S1.M3 de `dec5-tanda2`, H1.S1.M11 de `dec6-tanda2-a` y H1.S1.M6 de `dec7-tanda2-a` están HECHO; H1.S1.M6 de `dec5-tanda2` queda `A MEDIAS` porque tres de las filas que nombra no son mías ni están cerradas.)

# Reporte — dec11 lote 7 (partición mensual de `webhook_pasarela`)

- Fecha: 2026-12-10 · Rama: `claude/dec11-lote7-20261210` (desde `origin/pablo/tren8-20261210`) · Plan: [PLAN.md](./PLAN.md) (solo apunta a las filas)
- Peldaño de evidencia alcanzado: `TESTED` en el código Java y SQL contra PostgreSQL 16 real (docker local) más migración observada sobre una base con datos sintéticos. No llegó a `VERIFIED`: no se ejercitó TEST ni un servicio caído entre servicios (esta fila no cruza servicios).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| tanda2-l1 H1.S1.M16 | `webhook_pasarela` particionada por mes; idempotencia global en `webhook_clave`; migración EXPANDIR; función y trabajo mensual de purga sin DELETE | `./gradlew :servicios:aportes:test` (completo, antes de partir un archivo) · `--tests '*Webhook*Test'` · `testBarrido :servicios:aportes:webTest` · `psql -f sql/aplicar.sql` ×2 | PASS: 131/0, 14/0 dirigidas, exit 0 ×2 · `evidencia/M16-*.txt` |
| dec5-tanda2 H1.S1.M3 | Espejo de M16 | — | HECHO citando M16 |
| dec6-tanda2-a H1.S1.M11 | Espejo de M16 | — | HECHO citando M16 |
| dec7-tanda2-a H1.S1.M6 | M9, M10 y M14 verificadas HECHO en `dec6-tanda2-a`; M11 es M16 | lectura de las filas | HECHO |

## A medias
### dec5-tanda2 H1.S1.M6 — triage del «resto»
- Qué anda: cada fila que nombra fue comprobada; 10 de 13 tienen estado final HECHO (detalle en su fila).
- Qué no anda: l3l5 H1.S1.M7 (el código está, falta la prueba en iPhone), l4l6 H1.S3.M9 y l4l6 H1.S4.M4 siguen A MEDIAS en su plan.
- Qué falta exactamente: la prueba en el iPhone de Pablo y que las sesiones dueñas cierren esas dos filas de l4l6.
- Dónde quedó: solo documentación.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| DROP de `aportes.webhook_pasarela_previa` | declarado y APAGADO (`CONTRAER_WEBHOOK_M16 = False`) | respaldo restaurado y conteo en TEST (97.3.6); `TEST: python3 scripts/generar_ddl.py` con la bandera encendida; no se aplicó |

## Evidencia
Carpeta `docs/trabajo/2026-12-10-dec11-lote7/evidencia/`:
- `M16-migracion-expandir.txt`: base existente con 3 avisos sintéticos: `origen=3 copiadas=3 faltan=0`, `webhook_clave=3`; segunda corrida `copiadas=0`; en base nueva no corre nada.
- `M16-psql-permisos.txt`: como `svc_aportes`, UPDATE/DELETE del aviso y DELETE de la clave dan `permission denied`; DETACH da `must be owner`; el mismo aviso en otro mes da `aviso duplicado`; la función de mantenimiento sí corre.
- `M16-aportes-test.txt` y `M16-pruebas-dirigidas.txt`: salida por clase (131/0 el módulo; WebhookParticionadoRepositorioTest 9, WebhookPurgaRepositorioTest 5).
- Gates: `verificar_criterios.py` sin divergencias; `verificar_matriz_negativa.py` TOTAL con=310 huecos=0; `verificar_boveda.py` OK (se corrigió «375 tablas» → 376 en 7 documentos); `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py` y `generar_gateway.py --verificar` sin error.

Dinero (91.6): no se contabiliza nada; el aviso no mueve fondos. Idempotencia (91.1.4): probada (dos avisos simultáneos → uno, mismo aviso otro mes → DUPLICADO, INSERT directo duplicado → `unique_violation` de la base). Sin asientos, cuadre ni reversa que aplicar.

## No cubierto
- Aplicación sobre la base de TEST real y respaldo restaurado (97.3.4/97.3.6): no se tocó TEST.
- Planes de consulta con volumen (720.000 filas estimadas): no medido.
- `integrationTest` y regresión de otros servicios; solo `aportes` (test, webTest) y `testBarrido`.
- Caída del trabajo a mitad de un DETACH: cubierto por `lock_timeout` y reintento, no ejercitado con un bloqueo real.

## Desvíos del plan
Ninguna fila nueva. Se agregó la ficha `webhook_clave` y se regeneraron derivados (catálogo, metadata). Las particiones iniciales de todas las tablas particionadas pasan a UTC explícito (`AT TIME ZONE 'UTC'`), sin cambiar nombres.

## Riesgos residuales
- `testBarrido` tras el merge con `pablo/tren8-20261210` falla por código AJENO que viene de esa rama (no toqué esos archivos; `git diff origin/pablo/tren8-20261210` vacío sobre ellos): `RecargoDeMora.java:30` (umbral literal `TASA_MAXIMA_MENSUAL`), `ObligacionRepositorio.java` (300 líneas) y `CU21EventoDeAporteTest.java` (336 líneas). Antes del merge, `testBarrido` de mis cambios dio exit 0. Anotado, no arreglado (regla 00 §3). Tras el merge: `:servicios:aportes:test` y `webTest` exit 0.
- Al purgar, `historial_estado_webhook` (append-only) conserva filas de avisos ya soltados; no contiene payload ni firma, pero sí `error_procesamiento`.
- Avisos más viejos que la primera partición caen al desborde y no se purgan solos.
- `webhook_clave` tiene `UPDATE` concedido a `svc_aportes` por la regla general de permisos (es un índice, no un hecho de dinero).

## Decisiones y ambigüedades (supuestos a confirmar con Pablo)
- D-M16.1: Opción A de la propuesta M08 (recomendada). Confirmar con Pablo.
- D-M16.2: se QUITA la FK `historial_estado_webhook → webhook_pasarela` y se reemplaza por trigger (la clave compuesta rompería la unicidad de una sola salida). Confirmar con Pablo.
- D-M16.3: retención de 24 meses (P-15) tomada de la política existente, sin inferir otros valores; DROP tras DETACH **apagado** por defecto (`aportaya.aportes.webhook.eliminar-particiones-sueltas=false`, ajuste del orquestador: se separan y no se borran hasta que Cumplimiento confirme cuánto hay que conservarlos). Confirmar con Pablo/Cumplimiento.
- Procesos en background al cerrar: PostgreSQL de prueba en docker (`pg`, puerto 5433) y dockerd, a bajar al terminar.

> Nota (orquestador, 2026-12-10): `WebhookParticionadoTest` y `WebhookPurgaTest` se llaman ahora `WebhookParticionadoRepositorioTest` y `WebhookPurgaRepositorioTest`, para correr en `integrationTest`. La evidencia conserva los nombres con los que se ejecutó.
