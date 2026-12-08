# Reporte — Auditoría de los HECHO que cerraron las sesiones de la nube

> **AVANCE: 5 / 6 — 83,3 %.** Falta H1.S1.M5: la regresión completa del PR #765 (`dev` → `test`) todavía corre.

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/auditoria-cierres-nube`
- Peldaño de evidencia alcanzado: `TESTED` (re-ejecución dirigida en la Mac con Docker); `REGRESSION_VERIFIED` queda pendiente de M5.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las 127 filas que pasaron a HECHO o DESCARTADO desde `efe586a58` quedaron auditadas | `python3 auditoria.py efe586a58` | `evidencia/auditoria-filas.txt` |
| H1.S1.M2 | El único cambio de dinero (#757, alias compartido) pasa contra PostgreSQL real | `integrationTest --tests *AliasDeTransferenciaRepositorioTest` | 4/0 — `evidencia/reejecucion-757-alias.txt` |
| H1.S1.M3 | El verificador de estados del front que agregó #760 funciona | `python3 -I scripts/test_verificar_estados_frontend.py` | 4 OK — `evidencia/reejecucion-760-estados-front.txt` |
| H1.S1.M4 | Una muestra de afirmaciones de integración de la nube, re-ejecutada | gradle dirigido (6 clases) | 34 tests, 0 fallos; los conteos coinciden — `evidencia/reejecucion-muestra-nube.txt` |
| H1.S1.M6 | plan-correcciones H1.S4.M2 pasa de A MEDIAS a HECHO con la corrida de M2 | `grep H1.S4.M2` | fila con la evidencia |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | Que termine la corrida 48082739625 (#765) con «Los cinco corredores» y «Frontend — Flutter y Angular». |

## Evidencia

```text
Solo 2 de los 14 PR de la nube tocaron código: #757 (grupos, ConsultasRepositorio + test) y #760 (ci.yml + scripts de verificación).
El resto son docs y evidencia.

auditoría: 127 filas → 93 con archivo de evidencia en disco · 7 con la salida citada en la fila · 4 que apuntan a PR o commit ·
           6 con la ruta abreviada («2026-10-18-…/evidencia/») cuyo archivo sí existe · 17 sin referencia
grupos  integrationTest AliasDeTransferenciaRepositorioTest   tests=4 failures=0
aportes integrationTest CU21P16AperturaRepetidaTest           tests=6 failures=0   (la nube declaró 6)
aportes integrationTest CU21CuotaDelPeriodoTest               tests=5 failures=0   (la nube declaró 5)
grupos  integrationTest TurnosAsignadosRepositorioTest        tests=3 failures=0   (la nube declaró 3/0)
grupos  test            TurnoAsignadoTest                     tests=5 failures=0   (la nube declaró 5/0)
identidad integrationTest UsuariosInternosRepositorioTest     tests=3 failures=0   (la nube declaró 3/3)
garantia webTest        RespaldoRetiradoWebTest               tests=12 failures=0  (la nube declaró 6×410 + 6×401)
```

## No cubierto

- Las 17 filas «sin referencia» se revisaron a mano. Hay tres grupos:
  - 3 de alta-atlas ya estaban en HECHO antes: es un falso positivo del script, que se confunde con IDs repetidos en tablas distintas.
  - 2 de arreglos-ci citan un REPORTE de octubre escrito desde la Mac.
  - Las demás son filas de triage de los planes `cierre-*`, cuya prueba son las filas que actualizan.
  No se re-ejecutó cada una.
- «322/322 goldens PASS en Linux» (resolver-conflictos H4.S1.M1): no se re-ejecutó localmente porque la imagen `pasanaku-flutter-linux:3.44.8` ya no está en la Mac. Lo cubre el job Flutter de M5.
- Cinco filas de campania-cu-principales quedaron DESCARTADO con «confirmar con Pablo». No inflan el avance (DESCARTADO no suma), pero necesitan su confirmación.

## Desvíos del plan

- Se agregó H1.S1.M6: cerrar plan-correcciones H1.S4.M2, porque la re-ejecución de M2 era exactamente su DoD pendiente.

## Riesgos residuales

- El CI por push a `dev` saltea casi todo cuando el commit es de docs. La regresión real es la del PR `dev` → `test`, y un merge a `dev` mientras corre la cancela.

## Decisiones y ambigüedades

- DESCARTADO «superada» en campania-cu-principales H3.S2.M1, H3.S3.M1, H3.S3.M2, H3.S4.M1 y H3.S12.M1: confirmar con Pablo.
