> **AVANCE: 52 / 62 — 83,9 %.**

Corregido en la unión (2026-12-30): dos filas que figuraban `HECHO` pasan a `A MEDIAS`.

# Reporte — lote plata-hecha

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-plata-hecha-20261230`
- Código probado: `origin/dev` `737e740c3f`, más una prueba nueva y una línea en el inventario de capturas (`f801cf4d87`).
- Peldaño: `TESTED`. Suites, E2E con API simulada y esquema sobre PostgreSQL real. No se levantó la pila completa ni se tocó TEST.
- **Ojo:** `dev` avanzó durante la corrida. En `fbd3761cfa` la CI tiene en rojo «El esquema se aplica sobre una base existente con datos, dos veces»:
  al actualizar queda el índice `erp.uq_resolucion_de_rendicion`, que una base nueva no tiene. No es de este lote (ERP); hay que retirarlo con
  `DROP INDEX IF EXISTS` en el despliegue antes de desplegar ese `dev`.

## Completado
| Plan | Filas | Cuántas | Comando, resultado y archivo:línea |
|---|---|---|---|
| `2026-12-25-e11-cerrar-una-restitucion` | H1.S1.M1, H1.S1.M2, H1.S1.M3, H1.S1.M4, H1.S2.M1, H1.S2.M2, H1.S2.M3, H1.S2.M4, H1.S2.M5, H1.S3.M1, H1.S3.M2, H2.S1.M1, H2.S1.M2, H2.S1.M3, H3.S1.M1 | 15 | `../../2026-12-25-e11-cerrar-una-restitucion/PLAN.md` y su `evidencia/` |
| `2026-12-25-e11-libro-asientos` | H3.S1.M3 | 1 | `../../2026-12-25-e11-libro-asientos/PLAN.md` y su `evidencia/` |
| `2026-12-25-e11-reparto-del-cierre` | H1.S4.M4 | 1 | `../../2026-12-25-e11-reparto-del-cierre/PLAN.md` y su `evidencia/` |
| `2026-12-25-e11-retencion-en-reclamo` | H1.S2.M2 | 1 | `../../2026-12-25-e11-retencion-en-reclamo/PLAN.md` y su `evidencia/` |
| `2026-12-25-e11-retiro-con-cuota-vencida` | H1.S1.M6 | 1 | `../../2026-12-25-e11-retiro-con-cuota-vencida/PLAN.md` y su `evidencia/` |
| `2026-12-25-e11-turno-devuelto` | H1.S2.M2 | 1 | `../../2026-12-25-e11-turno-devuelto/PLAN.md` y su `evidencia/` |
| `2026-12-25-e15-contabilidad-extracto` | H2.S1.M7, H3.S1.M6 | 2 | `../../2026-12-25-e15-contabilidad-extracto/PLAN.md` y su `evidencia/` |
| `2026-12-25-e1-dinero-servidor` | H4.S2.M9, H4.S2.M10, H4.S2.M11, H6.S1.M2, H6.S1.M3 | 5 | `../../2026-12-25-e1-dinero-servidor/PLAN.md` y su `evidencia/` |
| `2026-12-25-e1-corrida-4-dinero` | H1.S1.M4, H1.S1.M5, H1.S1.M6 | 3 | `../../2026-12-25-e1-corrida-4-dinero/PLAN.md` y su `evidencia/` |
| `2026-12-25-e4-corrida-5` | H1.S1.M3, H1.S1.M6 | 2 | `../../2026-12-25-e4-corrida-5/PLAN.md` y su `evidencia/` |
| `2026-12-25-e12x-corrida-6` | H1.S2.M4, H1.S2.M6 | 2 | `../../2026-12-25-e12x-corrida-6/PLAN.md` y su `evidencia/` |
| `2026-12-26-e1-saldo-convive-con-1191` | H1.S1.M4 | 1 | `../../2026-12-26-e1-saldo-convive-con-1191/PLAN.md` y su `evidencia/` |
| `2026-12-26-e1-transferencia-igual-avisa` | H1.S1.M5 | 1 | `../../2026-12-26-e1-transferencia-igual-avisa/PLAN.md` y su `evidencia/` |
| `2026-12-26-e13-ultima-union-para-test` | H1.S1.M6 | 1 | `../../2026-12-26-e13-ultima-union-para-test/PLAN.md` y su `evidencia/` |
| `2026-12-27-cierre-dinero` | H1.S1.M13 | 1 | `../../2026-12-27-cierre-dinero/PLAN.md` y su `evidencia/` |
| `2026-12-27-arreglos-dinero-2` | H1.S1.M6, H1.S1.M8 | 2 | `../../2026-12-27-arreglos-dinero-2/PLAN.md` y su `evidencia/` |
| `2026-12-27-tanda-seis` | H1.S2.M2, H1.S2.M3 | 2 | `../../2026-12-27-tanda-seis/PLAN.md` y su `evidencia/` |
| `2026-12-28-reversos-octava` | H2.S1.M4, H3.S1.M3, H4.S1.M1, H4.S1.M2, H4.S1.M4 | 5 | `../../2026-12-28-reversos-octava/PLAN.md` y su `evidencia/` |
| `2026-12-28-cribado-apagado` | H1.S2.M2 | 1 | `../../2026-12-28-cribado-apagado/PLAN.md` y su `evidencia/` |
| `2026-12-28-s1-octava-derechos` | H1.S1.M15 | 1 | `../../2026-12-28-s1-octava-derechos/PLAN.md` y su `evidencia/` |
| `2026-12-10-dec7-corr-h3` | H1.S1.M1, H1.S1.M3, H1.S1.M5 | 3 | `../../2026-12-10-dec7-corr-h3/PLAN.md` y su `evidencia/` |

No se encontró ningún error de plata en las pruebas: no hubo nada que anotar para `garantia` ni `aportes`.

## A medias
### `tanda-seis` H1.S2.M4 — visto sobre el SHA
- Qué anda: PR #1213 fusionado en `dev` (`cbc1d724d4`) con la CI en verde.
- Qué no anda: el visto de revisión sobre el SHA no quedó registrado.
- Qué falta exactamente: que quien revisó lo deje anotado, o una revisión nueva sobre ese SHA.
- Dónde quedó: `../../2026-12-27-tanda-seis/PLAN.md`.

### `arreglos-dinero-2` H1.S1.M7 — `flutter test` completo
- Qué anda: 2933 pruebas en verde y 4 salteadas en la Mac; la captura de la cuota en duda.
- Qué no anda: 538 comparaciones de imagen fallan en la Mac (los maestros son de Linux).
- Qué falta exactamente: correr la suite completa en Linux sobre el commit de la unión.
- Dónde quedó: `../../2026-12-27-arreglos-dinero-2/evidencia/cien-plata-hecha-20261230.txt`.

### Hitos sin fila propia que también quedan a medias
- `e11-cerrar-una-restitucion` H1: faltan las mutaciones. La fila H1.S1.M4 se cumplió en la unión (tres bases, 0 diferencias).
- `e15-contabilidad-extracto` H6: falta el veredicto de revisión.
- `e1-dinero-servidor` H4 y H4.S2: por la fila H4.S2.M6.

### `e1-dinero-servidor` H4.S2.M6 — transferir sin código en TEST por omisión
- Qué anda: comprar a un negocio exige el código; la app manda la confirmación al transferir.
- Qué no anda: `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` sigue en `false` por omisión (`scripts/generar_compose.py:804`), contra la decisión de que transferir pide código.
- Qué falta exactamente: dueño o F1 pone la variable en `true` en Coolify de TEST, se prueba una transferencia desde un teléfono, y se cambia la omisión y se regenera.
- Dónde quedó: sin tocar (este lote no enciende interruptores). En producción el servicio no arranca con `false`.

### `a1-auditoria` H4.S4.M8c — seis escenarios por HTTP
- Qué anda: las pruebas por servicio de esos flujos están en verde.
- Qué no anda: no se corrieron por HTTP con la pila completa.
- Qué falta exactamente: levantar la pila, resolver la confirmación por código del escenario 1 y el fondeo del escenario 3, correr los seis.
- Dónde quedó: sin cambios. `plan_status.py` no la cuenta: lee `M8a`, `M8b` y `M8c` como la misma `M8`.

## Pendiente
| Fila | Estado | Qué lo destraba |
|---|---|---|
| `e15-contabilidad-extracto` H2b.S1.M1, M2, M3, M5 | TODO | Contabilidad decide D1 a D10 de `MATRIZ.md` (cuentas y fecha de los hechos tardíos); después se construye el motor de reglas |
| `dec6-corr-h3b` H3.S3.M8 | BLOQUEADO | Opinión escrita de Cumplimiento; la guía la deja para después del piloto |
| `e1-dinero-servidor` H4.S2.M12 | DESCARTADO | Decisión del dueño (2026-12-30): sin segunda confirmación al pagar una cuota con saldo |

`plan_status.py` ignora las seis filas `H2b.*` de `e15` (su identificador no calza con `H<n>.S<n>.M<n>`): muestra 42/42 y hay 4 abiertas.

## Evidencia
- `evidencia/corrida-backend-por-modulo.txt`: `./gradlew check integrationTest contractTest testBarrido --continue`, 14.773 pruebas, 1 falla, 0 salteadas, 51 min.
- `evidencia/web-app-y-generados.txt`: lint, typecheck, pruebas, accesibilidad y build de web y app; E2E; `regenerar.sh`.
- `evidencia/esquema-y-alarmas.txt`: esquema y semillas dos veces, humo 203/203, 86 consultas de alarmas con su rol.
- `evidencia/verificadores.txt`: los 19 `scripts/verificar_*.py` salen 0.

La única falla (`identidad`, `RetiroDeConfirmarReclamoTest`, corría sin contenedor y vencía a los 5 s) ya está corregida en `dev` `c1e707b194`,
donde se corrió hoy con su nombre nuevo: 1/1.

## No cubierto
- Los E2E usan la API simulada. No hubo pila completa, teléfono ni servidor de TEST.
- 4 pruebas de la app se saltean porque piden un servidor local real.
- Los asientos, la idempotencia y las reversas están afirmados por las pruebas; no se pegaron asientos ni consultas de cuadre aparte (regla 91.6).
- Del backoffice solo se corrió el E2E de Restituciones, no la suite E2E completa.
- El código que entró a `dev` después de `737e740c3f` (desde #1252) no se probó acá.

## Desvíos del plan
- Se agregó una prueba del borde de las 24 horas (`EsperaDeCuentaNuevaTest`) y la ruta `/identidad/perfil/nivel-completo` al inventario de capturas: la CI no corre esa prueba y fallaba en `dev`.
- La revisión M15 de derechos sobre datos la hizo esta sesión, que no escribió esos cambios.

## Riesgos residuales
- TEST mueve transferencias sin código mientras no se ponga la variable.
- `CU83TopeDeCorreoTest` falló una vez en el pasado sin causa hallada; hoy pasó.
- Varios PR antiguos se fusionaron con la CI en rojo (#1206, #1232); sus filas se cerraron con las pruebas de hoy, no con esa CI.
- Con `BORRADO_DE_DATOS_HABILITADO` apagado y una propuesta firmada, el mensaje dice «se puede contestar o rechazar», pero primero otra persona tiene que descartarla.

## Decisiones y ambigüedades
Preguntas, con recomendación:
1. **Transferir (dueño):** ¿se enciende el código en TEST? Recomendado: sí.
2. **Contabilidad:** D1 a D10 de la matriz. Recomendado para D10: asentar en el período abierto guardando la fecha original.
3. **Dueño:** ¿a quiénes se avisa un precio nuevo? El código está y apagado. Recomendado: a toda persona con cuenta activa.
