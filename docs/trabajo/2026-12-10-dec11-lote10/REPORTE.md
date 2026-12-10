> **AVANCE: 5 / 5 — 100,0 %.** (filas de este lote cerradas HECHO: tanda2-l3l5 H1.S1.M17 · cierre-tanda2 H1.S1.M4 · dec3-atlas-campania H3.S3.M1 · dec5-atlas H1.S1.M6 · dec2-recorridos H2.S4.M1)

# Reporte — dec11 lote10

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote10-20261210` · PR #921 a `dev`
- Peldaño de evidencia alcanzado: TEMA A `TESTED` (aplicación real del DDL sobre base vieja sembrada, dos corridas, y `integrationTest` de 7 servicios con PostgreSQL real; la aplicación en TEST la hace el orquestador); TEMA B `VERIFIED` en stack local (recorrido real de punta a punta, sin Kong); TEMA C documental (`plan_status.py` contra HOY).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| tanda2-l3l5 H1.S1.M17 | `grupos.periodo.monto_recaudado` fuera del modelo, bóveda, catálogo, seeders, repositorio, 13 fixtures y `mundo.py`; CONTRACT encendido (`CONTRAER_L3M08`) que cuenta las filas con valor ≠ 0 y suelta CHECK y columna | `psql -f sql/aplicar.sql` ×2 sobre base vieja sembrada; `integrationTest` | PASS · `evidencia/M17-aplicar-1.txt`, `M17-aplicar-2.txt`, `M17-integrationTest.txt` |
| cierre-tanda2 H1.S1.M4 | L3L5 queda 34/34 | `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-tanda2-l3l5/PLAN.md` | PASS · 34/34 |
| dec3-atlas-campania H3.S3.M1 | Las filas de campaña que exigen `kyc` y el almacén, re-ejecutadas con identidad, kyc, MinIO, Postgres y Kafka vivos | `h7_flujo_aprobada.py`, `h7_flujo_aprobada.py --dejar-pendiente`, ejecutor de la campaña | PASS · `evidencia/h7s1m3-salida.txt`, `h7s2m1-salida.txt`, `H3S3M1-campania-completa.txt`, `H3S3M1-clasificacion.md` |
| dec5-atlas H1.S1.M6 | Espejo de H3.S3.M1 | ídem | HECHO citando la fila de origen |
| dec2-recorridos H2.S4.M1 | Triage de las «60 filas» contra hoy; lo único abierto es hardware físico, con fila dueña citada | `python3 .claude/hooks/plan_status.py --json` | PASS · nota en la fila |

## A medias
Ninguna de este lote. (Siguen abiertas, en sus planes, las filas de teléfono real que cita H2.S4.M1: alta-atlas-sesion-premium H6.S2.M3, H6.S3.M8, H10.S2.M2, H10.S2.M4 y sus espejos de dec3-alta-atlas; no son de este lote.)

## Pendiente
Ninguno.

## Evidencia
```text
$ psql -f sql/aplicar.sql   (base vieja sembrada: 9 periodos, 2 con monto_recaudado ≠ 0)
NOTICE:  F1.L3.M08 contract grupos.periodo: 9 filas, 2 con monto_recaudado distinto de cero (se borra el valor)
NOTICE:  F1.L3.M08 contract: monto_recaudado y ck_periodo_monto_recaudado quitados de grupos.periodo
$ psql -f sql/aplicar.sql   (segunda corrida): exit 0, 0 líneas del contract (sin cambios)
integrationTest: grupos 411 · garantia 209 · nucleo-financiero 727 · aportes 332 · entregas 264 · transparencia 204 · tarifas 203 — 0 fallos, 0 errores
H7.S1.M3: aprobación 200 → usuario ACTIVO/BASICO (0,1 s, evento kyc.verificacion_resuelta) → login 200 → GET cuenta propia 200 ACTIVA → credencial mala 422 AP-CU04-01
Campaña: 0 respuestas 5xx — 22×200, 2×201, 4×400, 4×401, 7×404, 7×410, 18×422
gates: testBarrido + spotlessApply exit 0 · verificar_criterios OK · verificar_matriz_negativa OK · verificar_boveda TODO OK · generar_catalogo_operaciones / generar_postman / generar_gateway --verificar / catalogo_de_datos --escribir sin diff extra
```

## No cubierto
- Aplicación en TEST/producción: la hace el orquestador con el respaldo restaurado previo (regla 97.3.6).
- Kong real; capturas del backoffice (se mantienen las de dec3); los guiones `h2_*`/`h3_*` de la campaña siguen sin reescribirse al contrato vigente (sus 4xx son TEST_BUG ya clasificados).
- Teléfono, cámara, Android de gama media y biometría (filas dueñas citadas en H2.S4.M1).

## Desvíos del plan
- Se corrigió en `2026-09-30-portar-comportamiento-atlas/PLAN.md` H1.S1.M4 una palabra suelta de la nota («todo el ancho») que hacía que el contador leyera la fila HECHO como pendiente; el estado real ya era HECHO desde dec3.

## Riesgos residuales y deuda
- DROP de columna en TEST: reversa = restaurar la columna del pg_dump y apagar `CONTRAER_L3M08`.
- Hallazgo (no corregido, fuera de alcance): en `grupos`, la falta de credencial de servicio hace que `POST /grupos/{id}/invitaciones` responda 500 `AP-INT-01` (falla cerrado, pero como 500 genérico) en vez de un error del contrato; con la cuenta de servicio sembrada responde 201.

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: delegó «lo más recomendado» el 2026-12-10 para la baja física de `monto_recaudado`; se aplicó la contracción declarada.
- Supuesto: la cuenta de servicio sintética de `grupos` del ensayo (`cuenta_servicio_grupos.py`) es copia de la de `kyc` con el rol `SERVICIO_GRUPOS`; solo para base local descartable.
