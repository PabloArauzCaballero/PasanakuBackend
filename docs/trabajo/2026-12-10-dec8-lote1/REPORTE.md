> **AVANCE: 1 / 11 — 9,1 %.** (filas del lote en HECHO / filas del lote sin las 5 H3.*; las otras 10 siguen A MEDIAS o TODO por causas declaradas abajo.)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec8-lote1-20261210` (sobre `pablo/tren3-20261210`)
- Peldaño de evidencia alcanzado: `TESTED` (pruebas dirigidas y gates en verde; no hubo ejercicio de runtime end-to-end porque el cambio son pruebas)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M8 (dec6) | `testBarrido` ya no está bloqueado: corre con Postgres 16 en 5433; gates y merge de dev/tren3 hechos | `./gradlew testBarrido -q` + gates | rc=0, `evidencia/testBarrido.txt`, `evidencia/*.txt` |

## A medias
### H1.S2.M3 — matriz negativa por objeto ajeno
- Qué anda: huecos 67→2 (12 al inicio de la sesión sobre tren3). Pruebas nuevas que pasan: `GruposInvitacionesWebTest` 9/9, `ReportesControllerWebTest` 7/7, `ResenasAjenasWebTest` 5/5 (movidas de `ResenasYSugerenciasWebTest` por el tope de 300 líneas del barrido; esa clase 7/7), `AnaliticaDelSocioWebTest` 4/4, `DocumentoDeSocioWebTest` 6/6; `verificar_matriz_negativa.py` rc=0 (287 con prueba, 2 huecos); tope bajado.
- Qué no anda: `organizador.aprobarTarea` y `anotarEjecucion` — BOLA real: cualquier ORGANIZADOR opera sobre cualquier tarea. No corregido.
- Qué falta exactamente: atar la tarea al grupo y preguntar a `grupos` (molde `AdministradorDelGrupo`), o retirar las rutas con el rol (D25). Supuesto a confirmar con Pablo: retirarlas.
- Dónde quedó: rama de este lote, compila, pruebas verdes. No ejercitado: las pruebas son de capa web con casos de uso mockeados; la propiedad real ya la prueban los tests de integración existentes (p. ej. `AutorizacionNegativaTest`, `CU141RechazosTest`), que no se re-corrieron.

### H1.S2.M2, H2.S1.M3, H2.S1.M5, H2.S1.M6, H7.S1.M3, H1.S1.M3 (dec4)
Sin cambios de código; cada fila tiene su nota fechada. Causas: lectura real de aportes/mayor la construyen filas H3.* (sesión corr-h3); consulta de asientos 9.x en TEST, `DROP COLUMN`/`CONTRAER_*` con respaldo y credencial de TEST son de Pablo; Flutter/dispositivos no existen en este entorno.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M8 | TODO | caminos automáticos de H3.S2/H3.S3 |
| H2.S1.M9 | TODO | modelo A de H3.S3.M4 |
| H3.S1.M4, H3.S7.M3, H3.S8.M3, H3.S2.M1, H3.S5.M3 | no tocadas | la instrucción del lote manda saltar las H3.* (sesión corr-h3) |

## Evidencia
Ver `evidencia/`: `testBarrido.txt`, `verificar_criterios.txt`, `verificar_matriz_negativa.txt`, `verificar_boveda.txt`, `spotless.txt`, `catalogo.txt`, `generar_*.txt`, `gateway.txt`. Postgres 16 en Docker, 5433.

## No cubierto
Las pruebas nuevas son MockMvc con casos de uso mockeados; no se corrió integrationTest ni regresión completa de los 4 servicios. Flutter, backoffice front y TEST no se ejercitaron.

## Desvíos del plan
Ninguno de código. Ambigüedad: la lista de filas incluye 5 filas H3.* pero la misma instrucción manda saltarlas; se saltaron (a confirmar con Pablo).

## Riesgos residuales
BOLA en `organizador` (2 rutas) sigue abierto. Sin datos personales en las salidas.

## Decisiones y ambigüedades
Supuestos a confirmar con Pablo: retirar las 2 rutas de `organizador` con el rol; H3.* se saltan.
