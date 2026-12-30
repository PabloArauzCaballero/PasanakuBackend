> **AVANCE: 12 / 19 — 63,2 %.** El modelo A sigue APAGADO y con esto NO se puede encender: `GuardiaDelModeloA` lo sigue frenando.

# Reporte — Fondo de garantía separado (modelo A), programado y apagado

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-decima-fondo-separado-20261230`
- Peldaño: `TESTED` (pruebas dirigidas con PostgreSQL real; Kafka y el E2E entre servicios vivos quedan para la CI o sin ejercitar).

## Completado

| ID | Qué se logró | Prueba |
|---|---|---|
| H1.S1.M19 | La cobertura solo paga expedientes abiertos, con el candado del expediente (b64c2471c reaplicado; vale también apagado) | `CUCoberturaYAnulacionTest` |
| H1.S2.M1 | Reparto ADR-056 A5: el moroso compensa primero, el resto solo entre cumplidores, residuo asignado | `RepartoDelCierreA5Test`, `CUCierreDelModeloATest` |
| H1.S2.M2 | El cierre cuadra después de una cobertura (libro neto = billetera = devuelto) | `CUCierreDelModeloATest` |
| H1.S2.M3 | El pago de la deuda mueve la billetera del fondo con su asiento, una vez | `CU24RecuperacionEnBilleteraTest` |
| H1.S2.M4 | Cierre y CU-29 no devuelven dos veces, en los dos órdenes | `CUCierreDelModeloATest` |
| H1.S3.M1 | Saldo del fondo desde el mayor: ruta de núcleo, pacto y adaptador que falla cerrado | `SaldoDelFondoPorHttpTest`, `SaldoDelFondoPactoWebTest`, `CU24RecuperacionEnBilleteraTest` |
| H1.S3.M3 | El fondo nace al iniciar el grupo; sin cuenta contable configurada no arranca | `CUFondoDelGrupoTest` |
| H1.S3.M5 | Tarea que cubre las vencidas con el fondo de su grupo | `CUCoberturaDeLasVencidasTest` |
| H1.S3.M8 | Tarea de solvencia con candado | `ModeloACompletoContratoTest` (la tarea en sí no se ejecuta en una prueba) |
| H1.S3.M9 | `grupos.ciclo_cerrado` cierra el fondo una sola vez | `CUCierreDelModeloATest.porElAviso` |
| H1.S3.M10 | La devolución sale por `garantia.fondo_devuelto`, con la lista por persona que núcleo ya abona | `CUCierreDelModeloATest` (forma); el abono, `CU24FondoDevuelto*` existente |
| H1.S4.M1 | Apagado: no nace ninguna pieza nueva y las pruebas existentes de garantía siguen en verde | `ModeloAApagadoTest`, `:servicios:garantia:test` |

Comandos: `pesado-db.sh 1219 ./gradlew :servicios:garantia:test|integrationTest :servicios:nucleo-financiero:integrationTest --tests …` (conteos en `evidencia/`).

Con el interruptor apagado hay dos cambios que NO dependen de él: la corrección de H1.S1.M19 y que `garantia.deuda_abonada` lleva `grupoId`/`deudaId` (hoy nadie lo emite). La ruta de saldo de núcleo es de solo lectura y nadie la llama apagado.

## A medias

### H1.S4.M2 — Reversa con contra-asiento
- Qué anda: la anulación del recargo, con el asiento al revés y sin repetirse (`CURecargoPorMoraTest`).
- Qué no anda: no existe reversa de una cobertura, de una recuperación ni de un cierre.
- Qué falta: que el dueño diga cuándo se revierte cada una; después, el caso de uso con su contra-asiento y dos personas.
- Dónde quedó: sin código nuevo.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M2 (orden del residuo) | TODO | `grupos` (orden del sorteo) y `transparencia` (nivel) no exponen la lectura a `SERVICIO_GARANTIA`. Sin ella el cierre no se arma encendido |
| H1.S3.M4 (cobrar el aporte al fondo) | TODO | `aportes` tiene que crear la obligación `APORTE_FONDO_GARANTIA` y `garantia` distinguirla de un recargo (hoy anota todo como `RECARGO_MORA`) |
| H1.S3.M6 (recargo de garantía) | TODO | Decisión: `aportes` ya cobra un recargo que entra al fondo; llamar a esta regla cobraría dos |
| H1.S3.M7 (pago del moroso) | TODO | No hay canal: nadie crea la obligación `REPOSICION_COBERTURA` |
| H1.S3.M11 / M12 (oyentes) | TODO | Decidir a quién se avisa |

Enganches para quien une (archivos que edita la otra sesión, no tocados):
1. Borrar `CierreDelCicloDelFondo`, `CierreDelCiclo.calcular`, su prueba y `garantia.devolucion_calculada`: los reemplaza `CierreDelFondoDelModeloA` (se sigue usando `CierreDelCiclo.asientoDel*`).
2. Si el fondo tiene recargos, el cierre automático se frena (`AP-CU31-06`): el reparto con `FirmasDelReparto` tiene que ocurrir antes, y hoy nada vuelve a intentar el cierre después.

## Asientos (regla 91.6, datos sintéticos, fondo de 300.00 con tres aportes de 100.00)

| Caso | Evento | Debe | Haber | Importe |
|---|---|---|---|---|
| Cubre 50 | `cobertura_aplicada` | FONDO_DEL_GRUPO | POZO_DEL_GRUPO | 50.00 |
| | | CUENTA_POR_COBRAR_AL_MOROSO | FONDO_DEL_GRUPO | 50.00 |
| Cierre | `fondo_devuelto` | FONDO_DE_GARANTIA | SALDO_USUARIOS | 250.00 (50 + 100 + 100) |
| | `fondo_cerrado` | FONDO_DEL_GRUPO | CUENTA_POR_COBRAR_AL_MOROSO | 50.00 |
| Cubre 150 | `cobertura_aplicada` | FONDO_DEL_GRUPO | POZO_DEL_GRUPO | 150.00 |
| | | CUENTA_POR_COBRAR_AL_MOROSO | FONDO_DEL_GRUPO | 150.00 |
| Cierre | `fondo_devuelto` | FONDO_DE_GARANTIA | SALDO_USUARIOS | 150.00 (0 + 75 + 75) |
| | `fondo_cerrado` | FONDO_DEL_GRUPO | CUENTA_POR_COBRAR_AL_MOROSO | 100.00 compensado + 50.00 repartido |

- Cuadre: neto de FONDO y CxC del grupo = 250.00 (o 150.00) antes del cierre = lo devuelto; saldo del fondo queda en 0.00.
- Idempotencia: el segundo cierre responde `YA_CERRADO` sin filas nuevas; cuatro a la vez, una devolución. El segundo abono de una deuda responde `DUPLICADO`.
- Redondeo: cubierto 100.01 → devuelve 0.00 / 99.99 / 100.00. El centavo se asigna.
- La deuda no se borra: con 150 cubiertos quedan 50.00 debidos.

## Seguridad
- Amenaza: leer o usar el fondo de otro grupo; una identidad que no es `garantia` lee saldos.
- Control: la ruta nueva exige `SERVICIO_GARANTIA` (`ConsultarSaldoDelFondo`); el adaptador rechaza otro grupo u otra moneda; cobertura y cierre filtran por grupo.
- Prueba: `CU24RecuperacionEnBilleteraTest.otraIdentidad` y `cadaGrupoLoSuyo`.
- Riesgo residual: no hay reversa de los movimientos del modelo A. El organizador no custodia: no se agregó ninguna ruta que mueva plata a mano.

## Evidencia
- `evidencia/pruebas-dirigidas.txt` (conteos por clase) y `evidencia/verificadores.txt` (`scripts/verificar_*.py`, todos con salida 0).
- `./gradlew testBarrido` y `:servicios:garantia:test`: BUILD SUCCESSFUL.

## No cubierto
- Kafka real, el ciclo completo entre servicios y la caída de un dependido.
- La suite completa de núcleo, aportes y los demás servicios: queda para la CI.
- El oyente de `grupo_iniciado` leyendo un mensaje.
- La integración completa de garantía corrió una vez antes de los últimos cambios de pruebas (solo falló el arranque por una base que el guion no crea sin `RECORRIDO=1`; repetido con ella, verde).

## Desvíos del plan
- `SaldoDelFondoDelGrupoTest` se fundió en `CU24RecuperacionEnBilleteraTest`.
- Se agregó la fila H1.S4.M2.

## Riesgos residuales
- `aportes` no consume `cobertura_aplicada`: encendido a medias, el moroso podría pagar la cuota y además deber al fondo. El guardia lo nombra y frena.

## Decisiones y ambigüedades (preguntas al dueño, con recomendación)
1. Recargo por mora: ¿el de `aportes` o el de `garantia`? Recomiendo el de `aportes` (ya cobra y ya entra al fondo).
2. ¿Cómo paga el moroso su deuda? Recomiendo que `aportes` cree la obligación `REPOSICION_COBERTURA` al recibir `cobertura_aplicada`.
3. Si lo incobrable supera lo que pusieron los cumplidores, ¿quién lo absorbe? Hoy se frena; recomiendo que siga así hasta que Cumplimiento opine.
4. ¿Cuándo se revierte una cobertura o una recuperación? Recomiendo solo por reversa del pago, con dos personas.
5. ¿A quién se avisa que el fondo no alcanzó o está en alerta? Recomiendo Tesorería y el grupo, sin datos del moroso.
6. Cuenta contable del fondo (Contabilidad) y plazos de exigibilidad y prescripción (Cumplimiento): sin valor.
