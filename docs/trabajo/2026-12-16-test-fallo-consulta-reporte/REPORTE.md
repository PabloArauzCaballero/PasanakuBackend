# Reporte — `FalloDeLaConsultaDelReporteTest` en rojo por timeout en el CI de #960

> **AVANCE: 4 / 4 — 100,0 %.** El test de auditoría ya pasa en CI; el job «Los cinco corredores» de #960 **sigue en rojo** por otro fallo, en `contractTest` (ver Riesgos).

- Fecha: 2026-12-16 · Plan: [PLAN.md](./PLAN.md) · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960) · Commit: `e19ecc1f9`
- Peldaño de evidencia alcanzado: `TESTED` (test dirigido y suite del módulo en verde en local, y paso «13 · test» en verde en el CI). Sin superficie de runtime: el cambio es solo de test.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa medida: `mock(DSLContext.class)` cuesta ~1,6 s en frío; es el grueso de los 2,3 s del primer `armar()` | test de medición temporal (borrado) | PASS — `evidencia/M1-medicion.txt` |
| H1.S1.M2 | `armar()` usa un `DSL.using(SQLDialect.POSTGRES)` real sin conexión; aserciones intactas | `./gradlew :servicios:auditoria:test --tests '*FalloDeLaConsultaDelReporteTest'` | PASS 2/2, primer método 2,344 s → 1,015 s — `evidencia/M2-test-dirigido.txt` |
| H1.S1.M3 | Formato y suite unitaria de `auditoria` | `./gradlew :servicios:auditoria:spotlessCheck :servicios:auditoria:test` | PASS, 92/92 — `evidencia/M3-regresion-modulo.txt` |
| H1.S1.M4 | En el CI de #960 el paso «13 · test» (donde fallaba) pasa, y también «13b · webTest» y «14 · integrationTest» | `gh api …/actions/jobs/153710300264` | PASS para este test — `evidencia/M4-ci.txt` |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
```text
$ ./gradlew -q :servicios:auditoria:test --tests "*FalloDeLaConsultaDelReporteTest"
exit=0
tests="2" skipped="0" failures="0" errors="0"
soloLaCancelacionPorTiempoEsElAvisoDeAcotarElRango()          time="1.015"   (antes 2.344)
sinPermisoSobreLaTablaNoSeInformaComoDemoraYQuedaElSqlstate() time="0.006"

$ ./gradlew -q :servicios:auditoria:spotlessCheck :servicios:auditoria:test
exit=0 · clases=20 tests=92 skipped=0 failures=0 errors=0
```
- Artifact de capturas: ninguno: sin cambio visual.
- Entorno local: PostgreSQL 16 en `127.0.0.1:5433` con `sql/aplicar.sql` aplicado (lo exige `generateJooq`), base descartable.

## No cubierto
- `16 · sagaTest` y la cobertura del CI no corrieron: el job se cortó antes, en `15 · contractTest`.
- En local solo se corrió el corredor `test` de `auditoria`; `webTest` e `integrationTest` se ejercitaron únicamente en el CI (en verde). No se corrieron otros módulos en local.

## Desvíos del plan
ninguno

## Riesgos residuales
- `ArquitecturaTest.elDominioEsPuro` (`servicios/auditoria`) tardó 4,857 s en local, al borde del límite de 5 s del corredor `test`. Con CPU compartida en CI puede ser el próximo rojo por timeout. Fuera de alcance: no se tocó.
- **El job «Los cinco corredores» de #960 sigue en rojo** en `15 · contractTest` (`MatrizDeAutorizacionContratoTest`, 3 fallos). Antes no se veía porque el job cortaba en `13 · test`. El más serio: `auditoria POST /plataforma/despliegues/registros` y `POST /plataforma/respaldos/registros` (carril L6) son rutas **sin sesión que escriben sin control compensatorio declarado** en `PoliticaDeAcceso`: el test lo marca como posible IDOR. `dev` ya tenía un rojo previo en esa misma clase. Fuera de alcance: no se tocó.
- OSV-Scanner también salió en rojo en este commit (no lo estaba en el commit anterior de #960). El cambio no toca dependencias; queda sin investigar.

## Decisiones y ambigüedades
- Se reemplazó el doble en lugar de subir el timeout, por la política escrita en `buildSrc/src/main/kotlin/aportaya.base.gradle.kts:104` («el límite se pone acá y no subiendo los timeouts»).
- Se eligió `DSL.using(SQLDialect.POSTGRES)` y no `null` porque ya es el patrón del repo (`servicios/grupos/.../AperturaDePeriodosDiariaTest.java:39`).
- Se empujó a la rama de #960 (de Codex) porque Pablo pidió arreglarlo ahí; es un commit nuevo, sin reescribir historia.
