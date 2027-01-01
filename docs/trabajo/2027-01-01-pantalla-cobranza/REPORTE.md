# Reporte — pantalla para levantar una restricción de cobranza y cierre de filas

> **AVANCE: 12 / 12 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pantalla-cobranza-20270101` (desde `dev` 54e1d62333) · PR 1292 (borrador)
- Peldaño: `VERIFIED` en la pila de GitHub Actions (servicios reales y base desechable; banco, correo y almacén son dobles). No es TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Listado paginado y levantamiento acotado (garantia 7.6.0); otro cargo 403, sin sesión 401; rastro de lectura | `webTest`, `integrationTest` (`CU27CobranzaTest`), `curl` sin sesión | en verde; `listado=401 levantamiento=401` |
| H1.S1.M4 | Generados y gates | `scripts/verificar_*.py`, CI | en verde |
| H1.S2.M1–M2 | Pantalla «Restricciones de cobranza» con motivo obligatorio, confirmación, sin doble envío y sus estados; axe sin violaciones | `restricciones-de-cobranza.spec.ts` | 9 en verde |
| H1.S3.M1–M2 | COLLECTIONS_AGENT y COLLECTIONS_MANAGER levantan una restricción desde la pantalla; capturas miradas | `guiones/g7_cobranza.cjs`, corrida 53157913842 | `evidencia/g7-cobranza.txt` |
| H2.S1.M1 | MERCHANT_OPERATIONS: menú solo con Tablero | `g6_consulta.cjs` | `evidencia/g6-comercios.txt` |
| H2.S1.M2 | QA_ENGINEER ve cifras de tráfico por ruta en el tablero de sistemas, con OpenTelemetry | `guiones/g8_sistemas.cjs` | `evidencia/g8-sistemas.txt` |
| H2.S1.M3 | Suite completa de la app en Linux | `yarn workspace @aportaya/movil test:suite` | `evidencia/suite-app.txt` |
| H2.S1.M4 | Filas de los 37 cargos cerradas (e13, cierre-roles, recorridos2, final-recorridos) | diff | cada plan |

## A medias
ninguna

## Pendiente
ninguna fila de este plan. `2026-12-27-tanda-seis` H1.S2.M4 no se tocó: pide un visto sobre un SHA que no quedó registrado.

## Evidencia
```text
g7      TAREA HECHA COLLECTIONS_AGENT · TAREA HECHA COLLECTIONS_MANAGER (2 -> 1 -> 0 vigentes, con retirado_por y motivo_retiro)
g8      8 rutas con solicitudes, errores y p95 · TAREA HECHA QA_ENGINEER
g6      menu: /tablero · TAREA HECHA MERCHANT_OPERATIONS
sesión  listado=401 levantamiento=401
app     3532 tests passed, 4 skipped
```
CI del PR en `58f99f6489`: corrida 53157919248 en verde (incluye `:servicios:garantia:integrationTest`). Recorrido y suite: corrida 53157913842.
Las capturas quedan en el artefacto `recorrido-cargos` de la corrida; el repositorio no las versiona.

## No cubierto
- TEST, teléfono real, lector de pantalla. La pantalla se vio a 1280×900 en tema claro.
- En el recorrido, la restricción con deuda viva (el aviso «todavía tiene deuda» se probó en el spec).
- Las tarjetas de tráfico y latencia de **períodos cerrados** del tablero de sistemas: se calculan al cerrar el día y la pila nace en el día.
  Siguen diciendo «fuente no disponible»; las cifras vistas son las de «Endpoints de hoy».

## Desvíos del plan
- Las restricciones del recorrido se escribieron por SQL en la base desechable (`guiones/preparar_restricciones.sql`).
- Se agregó un flujo de Actions (`recorrido-cargos.yml`) que corre al empujar a ramas `claude/f1-pantalla-cobranza-**`.
- Mirando las capturas, el identificador de la persona tapaba la columna del motivo y luego se encimaba con el nivel: se corrigió el ajuste de línea.

## Riesgos residuales
- La persona se muestra por identificador: es difícil de reconocer, a cambio de no mostrar nombre ni documento.
- La búsqueda es solo sobre la página cargada: el servidor no busca.

## Decisiones y ambigüedades
- Qué cuenta como «de cobranza» se decidió con el criterio más cerrado (atraso o falta de pago y sus derivados). A confirmar con el dueño.
- Nadie ve ni levanta su propia restricción. A confirmar con el dueño.
- En el menú, Reclamos pasó a un grupo «Reclamos y cobranza» para no pasar de ocho pestañas.
- La tarea de cada cargo se eligió por sus permisos; falta que Operaciones la confirme.
