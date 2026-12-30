> **AVANCE: 26 / 27 — 96,3 %.** El modelo A sigue APAGADO y con esto NO se puede encender: `GuardiaDelModeloA` lo sigue frenando.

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
| H1.S3.M4 | El aporte al fondo se pide, se crea como concepto aparte, entra a la billetera del fondo y se anota a nombre de quien paga (nivel de puntualidad: DOBLE) | `CUReintegroAlFondoTest`, `CU21CoberturaDelFondoTest` |
| H1.S3.M7 | El moroso repone en `aportes` lo cubierto; vuelve a la billetera del fondo de ese grupo | las mismas |
| H1.S3.M13 | La cuota cubierta no se paga dos veces; repetido y carrera (8 vueltas) | `CU21CoberturaDelFondoTest` |
| H1.S3.M14 | El cierre frenado se anota, se reintenta y cierra cuando cuadra | `CUCierreDelModeloATest.frenadoYReintentado` |
| H1.S4.M2 | La reversa del pago resta la reposición o el aporte, una vez, aun si llega antes | `CUReintegroAlFondoTest` |
| H1.S3.M2 | Orden del residuo por identificador, el mismo de `SobranteDeRecargos` (provisorio) | `CriterioDeResiduoPorIdentificadorTest` |
| H1.S3.M11 / M12 | Aviso al grupo una vez, sin datos del moroso (`grupos` es un DOBLE); Tesorería por ALR-86 | `CU80AvisoDelFondoDelGrupoTest`, `contractTest` |
| H1.S5.M1 | Apagado, `APORTE_FONDO_GARANTIA` y `REPOSICION_COBERTURA` van al pozo, como antes | `DestinoDelCobroTest.apagadoComoAntes` |
| H1.S5.M2 | La prueba del guardia mira la anotación de verdad: un `@Scheduled(` en un comentario no cuenta | `ModeloACompletoContratoTest.comentarioNoCuenta` |
| H1.S5.M3 | El guardia nombra a `FirmasDelReparto` como motivo para no encender (no se reconectó al cierre nuevo: ese no reparte recargos) | `ModeloACompletoContratoTest.cierreViejo`, `GuardiaDelModeloATest` |
| H1.S5.M4 | Pago de más o sin deuda: partida a aclarar, visible en ALR-86; la reversa la anula | `CUReintegroAlFondoTest.excedente` / `sinDondeImputar` |
| H1.S5.M5 | Aporte que llega tras el cierre: queda como partida a aclarar y se avisa | `CUReintegroAlFondoTest` |
| H1.S5.M6 | Fondo sin aportes ni deudas: cierra en cero, una vez | `CUCierreEnCeroTest` |

**Qué cambia aunque el interruptor esté apagado:** la corrección de H1.S1.M19 (la cobertura solo paga expedientes abiertos); `garantia.deuda_abonada` lleva `grupoId`/`deudaId` (hoy ningún código de producción lo emite); núcleo suma la ruta de saldo del fondo (solo lectura) y el tema `cobertura_reintegrada`; `aportes` arranca oyentes nuevos (aportes al fondo, coberturas, reposiciones, compensadas) y deja cobrar una `REPOSICION_COBERTURA` con el periodo cerrado; `notificaciones` suma el oyente de avisos del fondo con su evento y plantilla en el catálogo; y hay una alarma nueva (ALR-86) con su entrada en ALR-11. El destino de la plata cobrada ya NO cambia apagado.

## A medias
ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M6 (recargo de garantía) | DESCARTADO (provisorio) | El dueño confirma que el recargo es solo el de `aportes` |

Enganches que faltan para encender:
1. `FirmasDelReparto` todavía llama a `CierreDelCicloDelFondo` (reemplazado por `CierreDelFondoDelModeloA`): con el interruptor encendido no debe quedar así.
2. Lectura del nivel de puntualidad (`transparencia`) y de destinatarios de avisos (`grupos`).

## Provisorio — el dueño confirma antes de encender
1. Recargo por mora: solo el de `aportes`.
2. El moroso paga como `REPOSICION_COBERTURA` en `aportes`.
3. Si lo incobrable supera lo aportado por los cumplidores, el cierre sigue frenado.
4. Solo se revierte por reversa del pago.
5. Se avisa a Tesorería y al grupo, sin datos del moroso.
6. Cuenta contable, plazos y porcentajes: configuración sin valor.
7. Residuo: por identificador del participante (el ADR habla de nivel y sorteo).
8. Grupos ya iniciados al encender: no reciben fondo.

Asientos nuevos, según el código (NO pegados de una corrida): aporte al fondo cobrado → haber `FONDO_DEL_GRUPO`; reposición cobrada → haber `CUENTA_POR_COBRAR_AL_MOROSO`; sobrante cuando el moroso pagó antes → debe `POZO_DEL_GRUPO` / haber `CUENTA_POR_COBRAR_AL_MOROSO`.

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
- `evidencia/pruebas-por-fila.txt` (salida literal de JUnit por fila), `evidencia/suites-de-servicios.txt`, `evidencia/pruebas-dirigidas.txt` y `evidencia/verificadores.txt`.
- Sobre `origin/dev` unido: compilación, `testBarrido`, `:plataforma:comun-pruebas:test` y el `contractTest` de `garantia` en verde. El `contractTest` de `comun-pruebas` queda ROJO en 2 pruebas por la alarma `falta_cotizacion` que llegó con `origin/dev` (ver abajo).
- **Rojo heredado de `origin/dev`, fuera de este lote y sin tocar:** `AlarmasContratoTest` (a `ALR-85-falta-cotizacion.md` le faltan las seis secciones) y `AlarmasEsperadasContratoTest` (`falta_cotizacion` no está en la lista esperada). La alarma de este lote pasó a `ALR-86` porque `ALR-85` ya estaba tomada.

## No cubierto
- Kafka real, el ciclo entre servicios y la caída de un dependido.
- Reposición en vuelo mientras el cierre compensa la deuda: queda como partida a aclarar para Tesorería.
- La tarea de solvencia no se dispara en una prueba: se prueba su caso de uso y que el método tenga `@Scheduled` y candado.
- Reembolso (CU-19) de una reposición o de un aporte al fondo.
- El aporte al fondo impago no tiene mora ni se anula si la persona se retira.
- La suite de integración entera de núcleo no se repitió tras corregir sus 5 fallas (se repitieron las clases que fallaron). Sobre el último `origin/dev` unido solo se corrió compilación, `testBarrido` y contratos; lo demás queda para la CI.
- `grupos` real para los avisos (su ruta no existe). De ALR-86 con datos solo se ejercitó el motivo de la partida a aclarar.

## Desvíos del plan
- `ModeloACompletoContratoTest` da por llamado por Spring solo lo que tiene la anotación `@KafkaListener` o `@Scheduled` de verdad (los comentarios se descartan) y, como excepción, a los adaptadores `SaldoDelFondoEnElMayor` y `CriterioDeResiduo`.
- El oyente de `grupo_iniciado` dejó de leer «desde ahora»; descarta los grupos cuyo primer periodo ya venció.

## Riesgos residuales
- Encender sin los enganches de arriba. El guardia frena el arranque por los que conoce, incluido `FirmasDelReparto`.
- Las partidas a aclarar no tienen operación que las resuelva: ALR-86 queda encendida y el cierre del fondo las cuenta aparte hasta que exista.
