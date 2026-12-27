# Reporte — El freno de un negocio llega al dinero

> **AVANCE: 10 / 11 — 90,9 %.**

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-erp-20261227` (como wip)
- Peldaño: `TESTED` en todo; el freno entre publicidad, cumplimiento y núcleo además `VERIFIED` con servicios reales, salvo la salida de plata (ver A medias). No es `REGRESSION_VERIFIED`: queda un rojo heredado y nadie revisó este trabajo.
- `SOCIOS_RETIROS_HABILITADOS` y el proveedor del banco siguen apagados. ALR-50 llega apagada.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tablas y reglas nuevas | `aplicar.sql` x2, actualización, `prueba_humo.sql` | PASS (evidencia 02) |
| H1.S1.M2 | Cumplimiento confirma, pide datos y libera; no libera quien confirmó | `:servicios:cumplimiento:test integrationTest` | PASS |
| H1.S1.M3 | Publicidad guarda cada control y consume resuelto, liberado y datos pedidos | `:servicios:publicidad:test integrationTest` | PASS |
| H1.S1.M4 | Bandeja, decisión, liberación y aviso de freno en el alta | `ng test`, a11y, playwright (contra doble) | PASS salvo el rojo heredado; capturas miradas |
| H1.S2.M1 | `socio_frenado` y `socio_liberado`, una vez, sin motivo | integración y recorrido | PASS |
| H1.S2.M2 | `GET /socios/interno/{socioId}/freno`; sin cumplimiento, 503 | integración y recorrido (cumplimiento apagado) | PASS |
| H1.S2.M3 | Confirmada sin control anotado frena «por aclarar» | integración y recorrido (publicidad arriba y caída) | PASS |
| H1.S2.M4 | ALR-50 declarada y apagada | pruebas de contrato de alarmas | PASS |
| H1.S3.M1 | Lectura de retiros enviados desde una hora (ya existía en núcleo) | `CU149RetirosEnviados*Test` | PASS |
| H1.S3.M2 | El caso muestra los retiros tras la confirmación, o que no hubo | `retiros-tras-confirmar.spec.ts`, capturas | PASS |

## A medias
### H1.S2.M5 — Recorrido real con la salida de plata
- Qué anda: confirmar, preguntar, liberar, por aclarar, y publicidad o cumplimiento caídos. 27 + 30 comprobaciones PASS (evidencia 01).
- Qué no anda: no se ejercitó un retiro rechazado por el freno ni la marca en la billetera del negocio.
- Qué falta: repetir con un negocio que ya vendió (la billetera nace con la primera venta) y con retiros encendidos en una base descartable. Esta vez se pidió no encenderlos.
- Dónde quedó: `recorrido/recorrido_freno.py`; compila y pasa. La regla de salida la cubren las pruebas de integración de núcleo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Proveedores M6 (vínculos) y M14 | BLOQUEADO | Cumplimiento |
| Cargo de `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE` | BLOQUEADO | El dueño (lo lleva el otro agente) |

## Evidencia
- `evidencia/01-recorridos-reales.txt` · `evidencia/02-pruebas-y-gates.txt`
- Capturas: no se versionan; `.playwright/backoffice/visual/` (coincidencias y `paso-decision-frenado`), locales del contenedor, sin artifact publicado.

## No cubierto
- La pantalla solo se probó contra un doble del servidor.
- Alarma ALR-50 encendida (llega apagada).
- Cross-browser: solo Chromium.
- `comun-archivos:spotlessJavaCheck` en rojo, en un módulo que este trabajo no toca.

## Cómo desplegar
1. SQL: `sql/aplicar.sql` (dos tablas nuevas `publicidad.cribado_de_socio` y `publicidad.coincidencia_por_aclarar`, columnas de liberación en el cribado, reglas y tópicos). Aditivo: se probó sobre el esquema anterior.
2. Tópicos de Kafka nuevos (`despliegue/host/crear-topicos.sh`).
3. `publicidad`, después `cumplimiento` y `nucleo-financiero`, y al final el backoffice. Contratos: cumplimiento 4.0.0 (mayor: cambia la resolución), publicidad 5.8.0.
4. Variables: `URL_PUBLICIDAD` en cumplimiento (ya en `docker-compose.coolify.yml`); `freno.timeout-cumplimiento` en publicidad (PT0.7S por defecto).

Publicidad y cumplimiento conviene subirlos juntos: la resolución ahora exige evidencia.

## Desvíos del plan
- Se dejó afuera la entrega 5 (homónimos), de la que la partición decía que la 6 dependía.
- El recorrido se rehízo sobre los contratos actuales (el representante va solo por correo).

## Riesgos residuales
- Con publicidad caída justo al confirmar, la marca «por aclarar» tardó 106 s en aparecer tras volver.
- En el compose local publicidad pide nivel INTERMEDIO para el representante y kyc otorga hasta BASICO: nadie puede representar (publicidad lo avisa al arrancar). `docker-compose.coolify.yml` trae el mismo valor por defecto. No se cambió; para el recorrido se bajó solo en el stack descartable.

## Decisiones y ambigüedades
- ¿La 6 necesita la 5? Se supuso que no; lo confirma quien revisa (F1).
- ¿Qué nivel de identidad exige representar a un negocio? Lo decide Cumplimiento.
