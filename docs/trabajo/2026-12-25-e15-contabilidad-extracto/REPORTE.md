> **AVANCE: 37 / 42 — 88,1 %.**

# Reporte — Contabilidad automática completa y extracto bancario (E15)

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Matriz: [MATRIZ.md](./MATRIZ.md) · Rama: `claude/f1-cierre-contabilidad-20261227`
- Peldaño de evidencia: `TESTED`. Sin teléfono real ni servicios corriendo juntos.

## Completado
Las 37 filas en HECHO del plan, cada una con su prueba en la columna Estado. Salidas y detalle del cierre:
[reporte del cierre](../2026-12-27-cierre-contabilidad/REPORTE.md).

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M7 | BLOQUEADO (`DECISION_REQUIRED`) | El dueño: a dónde vuelve la plata de una cuota pagada por QR |
| H2.S1.M8 | BLOQUEADO (`DECISION_REQUIRED`) | El dueño: basta con lo hecho o se trae `-h19` |
| H3.S1.M6 | BLOQUEADO | E12: constancia del aviso; el dueño: a quiénes se avisa |
| H3.S1.M9 | BLOQUEADO | E14: publicar el evento de nota de crédito con fecha |
| H4.S1.M9 | BLOQUEADO | La sesión coordinadora: la lista de P3 de R1 y R2 |

## Evidencia
La del cierre está en el reporte enlazado arriba. La de la primera tanda, en `evidencia/`.

## No cubierto
Android, iOS y teléfono real; servicios reales juntos; CI.

## Desvíos del plan
Las ramas `-h*` entraron por otras uniones; el cierre verificó el resultado en la punta.

## Riesgos residuales
`probar_con_el_rol.py` marca ALR-06 en una base local sin semillas.

## Decisiones y ambigüedades
Las alarmas ALR-47 y ALR-48 del plan quedaron como ALR-73 y ALR-74.

## Historia: reporte de la primera tanda (2026-12-25, superado por lo de arriba)

### Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #976, #991, #1006, #1007 y el libro de E11 compilan juntos | `testClasses` | PASS |
| H1.S1.M2 | 15 asientos que proponen otros servicios, contra el plan real: 8 no entraban | `*CU24MatrizContableTest` | Ejecutado · `evidencia/matriz.txt` |
| H1.S1.M3 | Matriz con huecos y dudas, entregada a la orquestadora y a R1 | mensajes | Entregada |
| H2.S1.M2 y M3 | La entrega y la cobertura mueven la billetera del grupo, también las viejas | en dev, #1043 | PASS |
| H2.S1.M4 y M5 | Cada asiento tiene su mes y un mes no se cierra con huecos; unido al cierre en tres pasos de E14 | suites de erp y núcleo: 1.476 pruebas | PASS · #1075 |
| H4.S1.M1 | Extracto con saldo corrido: mes vacío, 23:59/00:00 y 5000 movimientos | `integrationTest --tests '*CU15*'` | PASS · `evidencia/extracto.txt` |
| H4.S1.M2 | PDF y CSV; un concepto con fórmula sale neutralizado | mismo comando | PASS |
| H4.S1.M3 | Código y comprobación pública sin datos de la persona | mismo comando y `webTest` | PASS |
| H4.S1.M4 | Ajeno rechazado; con permiso y motivo, rastro | mismo comando, con el rol real | PASS |
| H4.S1.M5 | Constancia inmutable y completa (R-CTB-21) | `rechaza por R-CTB-21` | PASS |
| H4.S1.M6 | El extracto lleva el nombre del titular; sin él no sale | pruebas y recorrido real | PASS · `evidencia/recorrido-extracto.txt` |
| H4.S1.M7 | Dice cuándo incluye días sin cerrar | `*CU15ComprobarExtractoTest` | PASS |
| H4.S1.M8 | Una persona carga, paga su cuota, transfiere, retira y baja su extracto; el saldo es el de la app y el del libro, y la página pública lo comprueba | recorrido real con los 17 servicios | PASS · `evidencia/recorrido-17-servicios.txt` |
| H3.S1.M4 | El saldo contable avanza por línea; un control diario lo compara y una diferencia frena el cierre (`-h13`) | suites de erp y núcleo: 1.510 | PASS · `evidencia/condicion-68.txt` · en revisión |
| H2b.S1.M4 | Facturas, pagos, ventas y cobros del ERP llegan al libro una vez, o esperan a la vista (`-h14`) | suites de erp y núcleo: 1.535 | PASS · `evidencia/condicion-121.txt` · en revisión |
| H2b.S1.M6 | Una factura aprobada en el ERP termina enlazada a su asiento, con Kafka real | recorrido de E14 | PASS · `evidencia/condicion-121.txt`, punto 8 |
| H3.S1.M5 | Una entrega adelantada no impide leer su cobertura (`-h15`) | `*EntregaAdelantada*`, broker real | PASS · `evidencia/entrega-adelantada.txt` · en revisión |
| H4.S1.M11 | La constancia no guarda el nombre; el código se lee con cualquier guion | `*CU15*` y unitarias | PASS · en revisión |
| H4.S1.M10 | El extracto de una cuenta suspendida, detrás de un interruptor apagado (`-h12-union`, 78135a7f4) | `*ExtractosController*` y `*ExtractoDeCuentaSuspendida*` | PASS en los dos estados · `evidencia/cuenta-suspendida.txt` · en revisión |
| H4.S2.M3 | Descarga desde el backoffice, con motivo | `yarn test:front` 1.828 · `test:a11y` 107 | PASS |
| H4.S2.M2 | Página web que comprueba un extracto | `yarn test:front` · `test:a11y` | PASS |

### A medias
Todas están subidas y ninguna está en dev. Las que dicen `TESTED` tienen sus pruebas dirigidas en verde; las que dicen `WRITTEN`, no.

#### H2.S1.M1 — Comisión devengada (`-h2`, punta de la rama)
- Qué anda: el evento real entra al mayor, una vez, y devuelto deja cero.
- Qué no anda: nada conocido.
- Qué falta exactamente: aprobación de R1 sobre la punta y turno de PR.
- Dónde quedó: subida; peldaño `TESTED`.

#### H2.S1.M6 — Asientos de negocios (`-h6`, dcad30394)
- Qué anda: compose, guardia de arranque y controles del módulo.
- Qué no anda: no completa las compras que ya quedaron sin asiento.
- Qué falta exactamente: revisión, y el valor real en TEST.
- Dónde quedó: subida; peldaño `TESTED`.

#### H2.S1.M8 — «Aprobado» no es «devuelto» (`-h19`, sobre #1159)
- Qué anda: la alarma ALR-49 se evalúa contra una base real y los controles de la bóveda pasan.
- Qué no anda: no se sabe todavía; el código no se compiló.
- Qué falta exactamente: compilar, correr `CU19PorDevolverTest`, la suite de `aportes` y las pruebas de la pantalla, capturas, y la revisión de R7.
- Dónde quedó: 3a5045249, subida; peldaño `WRITTEN`.

#### H2.S1.M10 — Condiciones 28 y 30 (`-h18`, #1156, 91049fa22)
- Qué anda: unida al tramo 2B, leída por R7 sin hallazgos que frenen.
- Qué no anda: nada conocido.
- Qué falta exactamente: compilar y correr núcleo y tarifas en esa punta.
- Dónde quedó: subida; peldaño `WRITTEN` en la unión.

#### H3.S1.M1, M2, M3, M7 y M8 — Control diario del libro (`-h17`, 65a8076e6)
- Qué anda: el código del servidor compiló antes del último cambio.
- Qué no anda: no se sabe; ninguna prueba se corrió, tampoco la pantalla.
- Qué falta exactamente: subir el contrato a 3.13.0 (3.11.0 ya está usado), unir con el extracto, correr las cuatro clases de prueba y la pantalla, y la revisión de E6 y R1.
- Dónde quedó: subida; peldaño `WRITTEN`.

#### H4.S1.M12 — Extracto de días anteriores a la cuenta (`-h20`, 93a84006d; app en `-h11-union`, 054419fcd)
- Qué anda: la app dice qué día se abrió la cuenta (11 pruebas de sus dos pantallas).
- Qué no anda: no se sabe del servidor; no se compiló.
- Qué falta exactamente: compilar, correr `CU15CuentaNuevaTest`, las demás de CU-15 y la suite de núcleo; revisión de R4 y R2.
- Dónde quedó: subida; servidor en `WRITTEN`, app en `TESTED`.

#### H2.S1.M9 — Transferencia (`-h5`, 4175783d8)
- Qué anda: entre personas y a un grupo, sostenido por la base (R-CTB-19). Cumplimiento y núcleo: 1.888 pruebas, 0 fallas.
- Qué no anda: nada conocido.
- Qué falta exactamente: revisión de R1. El caso en dólares no se ejecutó.
- Dónde quedó: subida; peldaño `TESTED`.

#### H4.S2.M1 — Descargar desde la app (`-h11`, b597a1046)
- Qué anda: elegir mes o fechas y descargar, con cada rechazo explicado; unida a dev, 2.217 pruebas de la app (`evidencia/union-dev-extracto.txt`) y la compilación web en verde.
- Qué no anda: nada conocido.
- Qué falta exactamente: compilar Android e iOS (el código nativo no se compiló acá) y probar en un teléfono.
- Dónde quedó: subida, apilada sobre `-h8` y `-h10`.

#### H3.S1.M6 — El aviso de precio nuevo (`-h16`, 31273f079)
- Qué anda: el preaviso corre desde que consta el aviso; sin él, el precio no rige. 437 pruebas.
- Qué no anda: nadie manda todavía ese aviso; con `tarifas` sola, ningún aumento entra en vigencia.
- Qué falta exactamente: la mitad de E12, correr los dos servicios juntos, y la suite de R1.
- Dónde quedó: subida; peldaño `TESTED`. Salida en `evidencia/preaviso-de-precios.txt`.

### Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M7 | BLOQUEADO (`DECISION_REQUIRED`) | El usuario: a dónde vuelve la plata de una cuota pagada por QR. `-h7` queda descartada: escribía una segunda transacción que R-BIL-51 rechaza |
| H2b.S1 | TODO | Nada para el motor. Las cuentas, D1 a D10 de la matriz: Contabilidad |
| H3.S1.M9 | TODO | La versión 3 del pacto de E14, con la fecha obligatoria |
| H4.S1.M9 | TODO | Nada: los P3 de R1 y R2 van después del pase |
| H5.S1 | TODO | El PR del libro de E11 |
| H6.S1 | TODO | Lo anterior |

### Evidencia
Salidas en `evidencia/matriz.txt` y `evidencia/primer-pase.txt`.
```text
dev hoy: cuota 500, entrega 500, reembolso 200 -> la billetera del grupo quedo en 300.00 (esperado 0.00)
```
- Regla 91.6: asientos y sumas, en `primer-pase.txt`. Idempotencia: mismo evento, y otro evento por el mismo hecho, un solo asiento. Reversa de la comisión: cada cuenta en cero. Redondeo: estos arreglos no dividen importes.
- Capturas del backoffice, tres anchos y dos temas: miradas, sin publicar todavía; van como adjunto del PR.

### No cubierto
- El guion del recorrido del extracto no se corrió todavía.
- La cola muerta. Con los servicios juntos se recorrió el extracto, no los demás arreglos.
- Android e iOS: el código que guarda el archivo no se compiló.
- El extracto abierto en Excel.
- `-h12-union`: la suite entera de núcleo no se corrió en esa punta; tampoco se miró en la app qué pantallas alcanza una cuenta suspendida.
- TEST: nadie corrió ahí las consultas ni confirmó `CONSUMO_DE_SOCIOS_HABILITADO`.
- Las filas marcadas «L» en la matriz están leídas, no ejecutadas.

### Desvíos del plan
- La orquestadora partió el trabajo en dos pases y pidió un PR por hecho.
- La transferencia iba a salir de E11. Su versión rechazaría toda transferencia a un grupo abierto por la app, porque esas billeteras no declaran cuenta. Va una propia, con su regla en la base; su auxiliar por línea queda para el segundo pase.
- Dije que faltaba un auxiliar por persona. Ya existe: es `movimiento_billetera`. Lo que falta es comprobar cada día que su suma sea la del mayor.
- La prueba de humo impedía sembrar la política de avisos (vino con #999). Apareció en el CI de la #1075; se corrigió ahí (18581895b), porque frenaba el tramo.

### Riesgos residuales
- Un asiento con fecha de un mes sellado y sin ningún mes abierto después se sumaría en ese mes. Hoy no puede pasar; es condición para encender el consumidor de hechos del ERP.
- El nombre impreso queda en una tabla que no se edita ni se borra. R4 pidió sacarlo; está hecho en `-h8-siguiente` (1eb6af4d8), en revisión.
- `docs/Seguridad.md` dice 233 restricciones y con el extracto son 234: `verificar_seguridad.py` falla en `-h8-union` hasta que se una con dev.
- E1 agrega en su rama un interruptor dentro de `@PermitidoEnRestriccion`. Al juntarse, el del extracto puede pasar a ese mecanismo solo si conserva el mensaje que manda a Soporte.
- Antes de desplegar `-h13` hay que correr `saldos_contables_distintos_del_mayor.sql`: con una diferencia el esquema no se aplica.
- Los pagos a proveedores y los cobros no se asientan hasta confirmar el banco propio de la empresa. Quedan en espera.
- Un grupo que ya volvió a gastar plata entregada no se puede completar solo. La consulta lo lista; la alarma falta (H3).
- La cuenta por cobrar de comisiones no baja al cobrarlas.

### Decisiones y ambigüedades
| Tema | Supuesto tomado | Confirma |
|---|---|---|
| A dónde vuelve una cuota pagada por QR | Al saldo de la persona, apagado y para después de TEST. La orquestadora se lo recomendó al dueño y él contestó en general que daba permiso para lo recomendado; no nombró este punto | El dueño, antes de encenderlo |
| Quién paga el costo del proveedor de pagos; operar en dólares | La empresa; no | El usuario |
| Quién revisa la consulta y enciende `COMPLETAR_BILLETERAS_HABILITADO` | Una persona de Contabilidad | Contabilidad |
| Cuentas de compras y publicidad, y 1.1.04 «Bancos — recursos propios» | Provisorias; el banco propio, apagado | Contabilidad |
| Hecho de un mes ya cerrado | Va al primer período abierto | Contabilidad |
| Extracto con días sin cerrar: se emite con una leyenda | Sí, provisorio | El usuario |
| Una persona con la cuenta suspendida baja su extracto | No: se le dice que lo pida a Soporte. Encenderlo es un interruptor; se recomienda que sí | El usuario |
| D1 a D5, D7 y D8 de la matriz | Sin implementar | Contabilidad |
