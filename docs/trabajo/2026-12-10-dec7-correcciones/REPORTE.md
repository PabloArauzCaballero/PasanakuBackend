> **AVANCE: 1 / 1 — 100,0 %.** (plan propio de esta sesión; las filas de los cinco planes de origen quedan como se detalla abajo: ninguna otra se pudo cerrar sin una decisión fuera del alcance de una sesión autónoma)

# Reporte — dec7: filas abiertas de correcciones

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-correcciones-20261210` (desde `origin/pablo/tren2-20261210`)
- Peldaño de evidencia alcanzado: **RUNS** para el área tocada (script Python y docs generados); el self-test del script pasa. No hay código de servicio cambiado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 13 operaciones de back-office por permiso declaradas como excepción en la matriz negativa; huecos 67→54 | `python3 scripts/verificar_matriz_negativa.py` | `TOTAL con=231 huecos=54`, rc=0 (`evidencia/h1s1m3-matriz.txt`) |

## A medias
### Matriz negativa (dec3-a H1.S2.M3 · dec4 H1.S1.M3/M4 · dec6 H2.S1.M4)
- Qué anda: 54 huecos (antes 67), tope bajado; self-test 6 PASS.
- Qué no anda: `publicidad` 21, `identidad` 13, `conversaciones` 8, `grupos` 7, `organizador` 2, `auditoria` 2 (`ejecutarReporte`, `descargarExportacion`), `cumplimiento` 1 (`consultarCribado`). Son controles por objeto de persona: una excepción declarada sería falsa.
- Qué falta exactamente: leer cada caso de uso y escribir la prueba con actor ajeno contra la base real. Las de `grupos` ya tienen controles (`admision.esAdministrador`) probados con `ErrorDeNegocio` genérico, que el escáner no reconoce: hay que afirmar el código de denegación específico.
- Dónde quedó: rama de arriba, gates en verde.

### Filas que no se tocaron (con la razón)
- **H1.S1.M2 (dec4) BOLA garantia, `levantarRestriccion`:** ya está resuelto en la rama (`@Permiso("COBRANZA_GESTIONAR")` + `CobranzaControllerWebTest.levantarRestriccionAjenaRechazado`); falta solo (1) probar con el token real de un administrador y (2) apagar `grupos` y trazar `correlationId` (98.8.4–5), que exigen el stack de 17 servicios.
- **H0.S1.M2 / H1.S1.M4 stack local:** `quay.io/minio/minio` da 401 por el proxy; ENVIRONMENT, no se maquilla.
- **H1.S4.M1 `CampoMonto`:** prueba en iPhone de Pablo.
- **H1.S2.M2 lecturas de dueño, H2.S1.M3/M8/M9 cuenta 9.x:** dependen de definir la cuenta del fondo en el plan de cuentas (97.5.4, parámetro financiero sin fuente).
- **H2.S1.M5 `DROP COLUMN`, `CONTRAER_*` (H5.S1.M3):** acción destructiva sobre TEST/producción; la aplica Pablo con respaldo restaurado (97.3.6).
- **H2.S1.M6 / H2.S1.M2 / H1.S1.M5 retiro de CU-90/91/92:** la decisión recomendada está registrada por dec6 (conservar CU-93; `publicidad` pregunta por el creador con KYC aprobado). Quedan 46 clases y 37 pruebas más contrato `organizador` v2: no cabe en esta sesión sin romper `verificar_boveda.py`.
- **H6.S1.M10 kong `invitacion.e2e`:** causa sin demostrar; un arreglo especulativo está prohibido (regla 10 fase 5).
- **H2.S1.M7 `es_manual`:** `grep` de `es_manual` y `REPORTADO_POR_USUARIO` sobre `.py/.sql/.java/.dart/.ts` fuera de `docs/` no encuentra nada: probablemente cerrada por una sesión anterior; no se verificó el runtime, queda para quien la cierre en el plan maestro.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 (dec4) restos de matriz | TODO | pruebas por objeto en `grupos`, `identidad`, `conversaciones`, `publicidad` |
| H3.S8.M7 | BLOQUEADO | Cumplimiento (fuera de código) |

## Evidencia
```text
evidencia/h1s1m3-matriz.txt       verificar_matriz_negativa.py -> TOTAL con=231 huecos=54 rc=0
evidencia/gates-criterios.txt     verificar_criterios.py -> Sin divergencias entre la boveda y el codigo. rc=0
evidencia/gates-catalogo.txt      catalogo_de_datos.py --escribir -> 436 tablas, rc=0, sin diff
evidencia/gates-spotless.txt      spotlessApply rc=0, sin diff
evidencia/gates-barrido.txt       testBarrido rc=0
```

## No cubierto
- `verificar_matriz_negativa.py` es estático: no ejecuta nada. Que cada permiso de las 13 excepciones rechace con 403 no se ejercitó aquí.
- `verificar_matriz_negativa.py` no se corrió en CI de GitHub; sí `scripts/verificar_criterios.py` local.
- No se regeneraron DDL/clientes (no se tocó el modelo).

## Desvíos del plan
- La tarea pedía cerrar todas las filas; solo H1.S1.M1 estaba al alcance sin decisión externa, acción destructiva o iPhone (ver «Filas que no se tocaron»).

## Riesgos residuales
- Una excepción declarada oculta el endpoint del escáner: si luego cambia a datos por persona, nadie lo avisará. Mitigación: cada motivo nombra el permiso que lo acota.

## Decisiones y ambigüedades
- **Supuesto a confirmar con Pablo:** las 13 operaciones (ERP, catálogo de datos, tarifario, incidentes, requerimientos UIF, cola de cribados) son de la empresa, sin titular persona; el control es por permiso (BFLA), no por objeto (BOLA).
