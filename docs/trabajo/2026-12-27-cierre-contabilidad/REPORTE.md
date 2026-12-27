> **AVANCE: 7 / 9 — 77,8 %.** Filas de `PENDIENTES.txt` de contabilidad: 26 de 30 hechas, 4 bloqueadas.

# Reporte — Cierre de contabilidad, extracto y libro de asientos

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-contabilidad-20261227` (desde `deeb430c9`, con `dev` `84c61c883` unido)
- Peldaño de evidencia: `TESTED`. No hubo servicios reales corriendo juntos ni teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Control diario del libro (CU-230), con su caso y las alarmas ALR-73 y ALR-74 | `integrationTest`, `webTest`, `probar_con_el_rol.py` | PASS |
| H1.S1.M3 | El preaviso de tarifas puede correr desde que consta (apagado por defecto) | suites de `tarifas` | PASS |
| H1.S1.M5 | Diario, mayor y sumas y saldos descargables (CU-193); cada línea de una transferencia dice su billetera | `integrationTest`, pruebas del backoffice, Playwright | PASS |
| H1.S1.M6 | Revisión del extracto (ver abajo) | pruebas de app, web, backoffice, documentos, gateway y núcleo | PASS |
| H1.S1.M9 | Un mes cerrado no cambia: los reportes usan el período contable y muestran la fecha del hecho (`8c149e3ae`) | `CU193MesCerradoTest` | PASS |
| H1.S1.M7 | Regresión, verificadores y frontend | ver Evidencia | PASS |
| H1.S1.M8 | Cada fila de la lista tiene su veredicto en su PLAN de origen | lectura | hecho |

También: ALR-19 probada (suena a las 25 horas y no a las 2).

## Revisión del extracto

La lista original de P3 no está en ninguna rama; la reemplaza la revisión sobre `e5610c4fd`, por sus números.

| N.º | Veredicto |
|---|---|
| 1, 2, 7 | HECHO (`bc2dd25b6`): textos de los rechazos, tope de 366 días en el selector, hora de Bolivia |
| 3 | HECHO el aviso: un período que no se cargó ya no dice «no hubo movimientos». Pedir los movimientos por período queda sin hacer: cambia el contrato de CU-13 |
| 4, 6, 14, 15 | HECHO (`cbd35ac83`): el backoffice no arrastra el motivo, cuenta suspendida manda a Soporte (interruptor apagado), la fila de escritorio se abre, el comprobador suelta el archivo |
| 5 | La hace la sesión de movimientos legibles |
| 8, 9 | HECHO (`d753086fa`): miles en el PDF, sin «?» por un emoji |
| 10 | HECHO (`056025b77`): el borde espera 75 s en `/extractos`; probado contra Kong 3.9.1 |
| 11, 12, 13 | HECHO (`6dfc3d300`): dice que incluye lo retenido, ya no se llama certificado, el archivo se borra al salir |
| 16 | HECHO (`a2483fc56`): salir durante la descarga no pierde el archivo |
| 17 | HECHO (`e977ecc64`): `emitir` declara el tope de tiempo; la prueba mira la declaración, no corta una consulta real |
| 18 | HECHO la misma fecha de apertura (`525a911d1`). «No contar hoy» no se hizo: `CU15Test` y la prueba HTTP exigen que el día de hoy avise que falta el cierre |
| 19 | No se hizo: no es de una línea (la consulta no trae la moneda) y es del certificado, no del extracto |
| 20 | HECHO (`33a9a873c`): la página dice que el código no vence; qué configurar quedó en `docs/operacion/extracto-comprobacion.md` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 · e15 H2.S1.M8 | BLOQUEADO | El dueño: si alcanza con reembolsar solo lo pagado con saldo, o se trae `-h19` |
| e15 H2.S1.M7 | BLOQUEADO | El dueño: a dónde vuelve la plata de una cuota pagada por QR |
| H1.S1.M4 · e15 H3.S1.M9 | BLOQUEADO | E14 (publicidad): publicar el evento de nota de crédito con fecha obligatoria |
| e15 H3.S1.M6 | BLOQUEADO | E12 (notificaciones): emitir la constancia del aviso; el dueño: a quiénes se avisa |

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
Después de la revisión del extracto (punta `a2483fc56`):
```text
flutter analyze                                        No issues found!
flutter test --dart-define=PAGOS_DE_PRUEBA=true        +3295 ~4: All tests passed!
yarn lint 12/12 · yarn typecheck 17/17
ng test backoffice (billetera) 28/28 · web (comprobador) 12/12
python3 -I scripts/test_generar_gateway.py             Ran 43 tests, OK
nucleo-financiero test+webTest+integrationTest · comun-documentos test   0 fallas
comun-pruebas contractTest   2 fallas: AlarmasContrato y AlarmasEsperadas (ALR-73/74); ya corregidas en la rama de la unión
scripts/verificar_*.py       0 fallan (con los dos nombres de prueba corregidos)
```

## No cubierto
- Android, iOS y teléfono real: la app se probó solo con `flutter test`; no se tomaron capturas de la app.
- Servicios reales corriendo juntos y caída de un dependido (regla 98.8).
- El CI no corrió sobre los commits intermedios (llevan `[skip ci]`); su resultado sobre el último no está leído.
- Las suites completas del backoffice y la web no se repitieron después de la revisión del extracto: solo las pruebas de lo tocado, lint y typecheck.

## Desvíos del plan
- La parte de «cada línea dice su billetera» de `1d0483716` se portó a mano: unir el commit entero chocaba con la base.
- ALR-75 y ALR-76 quedan sin usar.
- Dos aserciones de `PdfDeDocumentoTest` cambiaron de `-1250,00` a `-1.250,00` porque la observación 8 pide separar los miles.
- Los instantes de `movimientos_del_periodo_test` pasaron a hora de La Paz, con las mismas aserciones, y se regeneraron cuatro imágenes de referencia donde solo cambia la hora.

## Riesgos residuales
- `probar_con_el_rol.py` marca ALR-06 en la base local sin semillas; sale igual en `deeb430c9`. Falta correrlo sobre una base sembrada.
- `dev` tomó la versión 3.50.0 del contrato de `nucleo-financiero`; los cambios de esta rama quedaron en 3.51.0 y 3.52.0. Otra rama en cola puede haberlas usado.

## Variables, SQL y orden de despliegue

| Variable | Servicio | Valor en TEST |
|---|---|---|
| `TARIFAS_PREAVISO_DESDE_CONSTANCIA` | `tarifas` | `false`, hasta que `notificaciones` emita la constancia |

SQL, todo dentro de `sql/aplicar.sql` (no hay pasos manuales):
- Función nueva `fn_ctb_inicios_de_periodo` (tiene que estar antes de desplegar `nucleo-financiero`); permisos nuevos `CONTABILIDAD_CASOS_EXPLICAR` y `CONTABILIDAD_CASOS_RESOLVER` en la semilla de roles.
- Tablas nuevas: `nucleo_financiero.control_contable`, `resultado_control_contable`, `caso_contable`, `paso_caso_contable`.
- Columna nueva: `nucleo_financiero.movimiento_contable.auxiliar_id` (opcional, con índice; en `COLUMNAS_AGREGADAS`).
- Restricciones y tablas de solo agregar de esas cuatro, permisos y funciones de alarma.

Orden:
1. Base: `aplicar.sql`. Probado sobre una base armada con el `sql/` de `dev` (`84c61c883`), dos veces.
2. `nucleo-financiero` (contrato 3.51.0 y 3.52.0) y `tarifas` (el evento del preaviso suma `tarifarioId`).
3. Borde (Kong regenerado), backoffice, web y app.

El CSV del mayor suma la columna de la fecha del hecho.
4. Reglas de alarmas (ALR-73 y ALR-74).

Lo bloqueado no deja nada a medias en la rama: no hay código de notas de crédito ni de los P3, y `-h19` no entró.

## Decisiones y ambigüedades
- Choque entre la regla 65 y la 00 en H1.S1.M4: no existe evento ni pacto de nota de crédito que simular, e inventarlo está prohibido por la regla 00, que manda. Queda BLOQUEADO.
- El candado de la regla 65 da por declarado todo el plan si encuentra una decisión de negocio en cualquier fila. H1.S1.M2 la tiene, así que el candado ya no señala H1.S1.M4: eso no significa que esté simulada.
- Las alarmas que E15 llamaba ALR-47 y ALR-48 quedaron como ALR-73 y ALR-74 (rango asignado a este trabajo).
- `notificaciones.aviso_de_tarifario_guardado` quedó declarado como hecho sin emisor, con dueño.
