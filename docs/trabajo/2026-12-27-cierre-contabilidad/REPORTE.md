> **AVANCE: 5 / 8 — 62,5 %.** Filas de `PENDIENTES.txt` de contabilidad: 25 de 30 hechas, 5 bloqueadas.

# Reporte — Cierre de contabilidad, extracto y libro de asientos

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-contabilidad-20261227` (desde `deeb430c9`, con `dev` `84c61c883` unido)
- Peldaño de evidencia: `TESTED`. No hubo servicios reales corriendo juntos ni teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Control diario del libro (CU-230), con su caso y las alarmas ALR-73 y ALR-74 | `integrationTest`, `webTest`, `probar_con_el_rol.py` | PASS |
| H1.S1.M3 | El preaviso de tarifas puede correr desde que consta (apagado por defecto) | suites de `tarifas` | PASS |
| H1.S1.M5 | Diario, mayor y sumas y saldos descargables (CU-193); cada línea de una transferencia dice su billetera | `integrationTest`, pruebas del backoffice, Playwright | PASS |
| H1.S1.M7 | Regresión, verificadores y frontend | ver Evidencia | PASS |
| H1.S1.M8 | Cada fila de la lista tiene su veredicto en su PLAN de origen | lectura | hecho |

También: ALR-19 probada (suena a las 25 horas y no a las 2).

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 · e15 H2.S1.M8 | BLOQUEADO | El dueño: si alcanza con reembolsar solo lo pagado con saldo, o se trae `-h19` |
| e15 H2.S1.M7 | BLOQUEADO | El dueño: a dónde vuelve la plata de una cuota pagada por QR |
| H1.S1.M4 · e15 H3.S1.M9 | BLOQUEADO | E14 (publicidad): publicar el evento de nota de crédito con fecha obligatoria |
| e15 H3.S1.M6 | BLOQUEADO | E12 (notificaciones): emitir la constancia del aviso; el dueño: a quiénes se avisa |
| H1.S1.M6 · e15 H4.S1.M9 | BLOQUEADO | La sesión que coordina: pasar la lista de P3 del revisor R2 |

## Evidencia
```text
./gradlew test webTest integrationTest --continue      (todo el repositorio)
  215 tareas; 1 fallo: CU24MatrizContableTest (dependía del orden de las clases)
  arreglo reproducido: con la cuenta huérfana sembrada falla; con el arreglo, exit 0
./gradlew :servicios:nucleo-financiero:{test,webTest,integrationTest} --rerun   (con el arreglo)
  BUILD SUCCESSFUL in 13m 11s · BUILD SUCCESSFUL in 33s
yarn lint        12 de 12 tareas
yarn typecheck   17 de 17 tareas
yarn test:front  17 de 17 tareas
yarn test:a11y   17 de 17 tareas
flutter test     3256 pasan, 29 fallan sin la bandera de pagos de prueba
flutter test --dart-define=PAGOS_DE_PRUEBA=true <los archivos que fallaron>   All tests passed
scripts/verificar_*.py   18 verificadores, 0 fallan
scripts/regenerar.sh     exit 0 (nada viejo)
aplicar.sql sobre una base armada con el sql/ de deeb430c9, dos veces   exit 0; la columna nueva queda
probar_con_el_rol.py     68 consultas con rol_alarmas, 1 falla (ALR-06, ver Riesgos) antes de sumar ALR-19
```
- Capturas: miradas en tres anchos y dos temas (diferencias y libro de asientos); no se versionan y no se publicaron como artifact.

Sobre la punta con `dev` unido (`d475571e3`):
```text
./gradlew test webTest integrationTest --continue   BUILD SUCCESSFUL in 46m 32s, 0 fallas
scripts/verificar_*.py                              18 verificadores, 0 fallan
backoffice: lint 6/6 · typecheck 9/9 · test:front 9/9 · test:a11y 9/9 tareas
aplicar.sql sobre una base armada con el sql/ de dev, dos veces   exit 0
```
La app no se volvió a probar sobre esta unión: la rama no cambia la app respecto de `dev`.

## No cubierto
- Android, iOS y teléfono real: la app se probó solo con `flutter test`; no se tomaron capturas de la app.
- Servicios reales corriendo juntos y caída de un dependido (regla 98.8).
- El CI no corrió: los commits intermedios llevan `[skip ci]`.

## Desvíos del plan
- La parte de «cada línea dice su billetera» de `1d0483716` se portó a mano: unir el commit entero chocaba con la base.
- ALR-75 y ALR-76 quedan sin usar.

## Riesgos residuales
- `probar_con_el_rol.py` marca ALR-06 en la base local sin semillas; sale igual en `deeb430c9`. Falta correrlo sobre una base sembrada.
- `dev` tomó la versión 3.50.0 del contrato de `nucleo-financiero`; los cambios de esta rama quedaron en 3.51.0 y 3.52.0. Otra rama en cola puede haberlas usado.

## Variables, SQL y orden de despliegue

| Variable | Servicio | Valor en TEST |
|---|---|---|
| `TARIFAS_PREAVISO_DESDE_CONSTANCIA` | `tarifas` | `false`, hasta que `notificaciones` emita la constancia |

SQL, todo dentro de `sql/aplicar.sql` (no hay pasos manuales):
- Tablas nuevas: `nucleo_financiero.control_contable`, `resultado_control_contable`, `caso_contable`, `paso_caso_contable`.
- Columna nueva: `nucleo_financiero.movimiento_contable.auxiliar_id` (opcional, con índice; en `COLUMNAS_AGREGADAS`).
- Restricciones y tablas de solo agregar de esas cuatro, permisos y funciones de alarma.

Orden:
1. Base: `aplicar.sql`. Probado sobre una base armada con el `sql/` de `dev` (`84c61c883`), dos veces.
2. `nucleo-financiero` (contrato 3.51.0 y 3.52.0) y `tarifas` (el evento del preaviso suma `tarifarioId`).
3. Backoffice.
4. Reglas de alarmas (ALR-73 y ALR-74).

Lo bloqueado no deja nada a medias en la rama: no hay código de notas de crédito ni de los P3, y `-h19` no entró.

## Decisiones y ambigüedades
- Choque entre la regla 65 y la 00 en H1.S1.M4 y H1.S1.M6: no hay contrato que simular. No existe evento ni pacto de nota de crédito, y la lista de P3 son hallazgos que no están escritos en ninguna rama. Inventarlos está prohibido por la regla 00, que manda. Quedan BLOQUEADO.
- El candado de la regla 65 da por declarado todo el plan si encuentra una decisión de negocio en cualquier fila. H1.S1.M2 la tiene, así que el candado ya no señala H1.S1.M6 ni H1.S1.M4: eso no significa que estén simuladas.
- Las alarmas que E15 llamaba ALR-47 y ALR-48 quedaron como ALR-73 y ALR-74 (rango asignado a este trabajo).
- `notificaciones.aviso_de_tarifario_guardado` quedó declarado como hecho sin emisor, con dueño.
