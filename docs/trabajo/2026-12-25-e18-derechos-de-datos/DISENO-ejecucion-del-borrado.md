# Diseño — Ejecutar el borrado de datos en cada servicio (condición 248)

- Fecha: 2026-12-26 · Estado: **propuesto, sin código** · Destino: PRODUCCIÓN, después de TEST, junto con la 247 · Revisan: R4 y R3, **antes de escribir código**
- Parte de CU-07 (condición 247): un borrado ya aprobado por dos personas deja un plan en `proceso_anonimizacion` y la solicitud en proceso.

## Condiciones para empezar (orquestadora, 2026-12-26)
1. R4 y R3 aprueban este diseño antes de la primera línea de código.
2. Se prueba sobre una **copia** con datos sintéticos, nunca sobre un servidor.
3. La primera corrida **solo cuenta**: qué se borraría y qué se conservaría, por servicio y tabla, sin escribir nada.
4. No se toca el libro ni lo que la ley obliga a conservar.
5. La 247 no se habilita hasta que esto esté adentro y probado.

## Qué se logra
Cuando dos personas aprueban un borrado, cada servicio borra o seudonimiza lo suyo y deja una constancia. La solicitud se puede dar
por cumplida recién cuando están **todas** las constancias. La contabilidad y la bitácora no cambian.

**Kill-test:** con un servicio apagado, la solicitud sigue en proceso y la persona no lee «eliminado». Al volver, se completa sola.

## Principio: se corta la identidad, no se tocan los hechos
Los servicios se refieren a una persona por `usuario_id`, un UUID que no dice quién es. Quién es lo saben pocos: `identidad` y `kyc`,
más algunas copias de nombre, documento o cuenta en otros servicios. Entonces:

1. **Lo que identifica** se reemplaza o se borra donde vive.
2. **Los hechos** (movimientos, asientos, aportes, sanciones) se quedan como están, con el mismo `usuario_id`. Ninguna fila de un mayor
   ni de una tabla de solo agregado se edita (regla 91.1.3).
3. **Lo que la ley obliga a conservar** con nombre y documento no se borra: queda guardado aparte, cifrado, y solo lo abre
   Cumplimiento con motivo y rastro, hasta que venza.

## Flujo
| # | Quién | Qué hace | Si falla |
|---|---|---|---|
| 1 | `auditoria` | Al confirmar la segunda persona, congela el plan: estrategia, qué se borra, qué se conserva y **qué servicios tienen que contestar** | No se confirma |
| 2 | `auditoria` | Emite `auditoria.anonimizacion_planificada` por outbox, en la misma transacción | Lo reintenta el outbox |
| 3 | Cada servicio | Lo consume una vez, vuelve a mirar si puede, ejecuta y guarda su constancia, todo en una transacción | Se deshace entero y se reintenta |
| 4 | Cada servicio | Emite `<servicio>.borrado_ejecutado` por outbox | Lo reintenta el outbox |
| 5 | `auditoria` | Guarda la constancia, única por proceso y servicio | Repetida, no hace nada |
| 6 | `auditoria` | Con todas, pasa el proceso a `EJECUTADO` | Sigue en proceso |
| 7 | Cumplimiento | Contesta y cierra la solicitud. La base ya no lo permite sin el paso 6 (R-SEG-23) | — |

Es una saga sin compensación: borrar no se deshace. Por eso las dos firmas y todas las comprobaciones van **antes** del paso 2.

## Contratos
**`auditoria.anonimizacion_planificada`** hoy lleva `usuarioId` y `derecho`. Se agregan, sin quitar nada: `procesoId`, `estrategia` y
`entidades` (los nombres del catálogo de retención que ya se pueden borrar). Nunca nombre, documento ni motivo.

**`<servicio>.borrado_ejecutado`** (nuevo, uno por servicio): `procesoId`, `servicio`, `resultado`, `ejecutadoEn`.

| `resultado` | Significa |
|---|---|
| `HECHO` | Se borró o seudonimizó lo que correspondía |
| `SIN_DATOS` | No tenía nada que identifique a esa persona |
| `NO_SE_PUEDE` | Algo cambió desde la aprobación (volvió a tener saldo, un grupo, una deuda). Vuelve a Cumplimiento |

**La constancia no cuenta de más.** Que una persona tenga un reporte, una alerta o un caso en Cumplimiento es reservado. `cumplimiento`
contesta siempre `HECHO`, tenga o no algo reservado, y en el mismo tiempo. Lo que conserva se explica igual a todos: «otros registros
que nos exigen las normas». Hay que probarlo con dos personas, una con y otra sin, y comparar constancia, respuesta y pantalla.

## Datos nuevos
| Tabla | Dueño | Para qué |
|---|---|---|
| `constancia_de_borrado` (única por proceso y servicio, solo agregado) | `auditoria` | Quién contestó, qué y cuándo |
| `servicios_esperados` en `proceso_anonimizacion` | `auditoria` | La lista congelada. Un servicio que se agrega después no cambia un proceso viejo |
| `borrado_ejecutado` (única por proceso, solo agregado) | cada servicio | Que repetir el mensaje no haga nada, y volver a mandar la constancia |

Restricciones nuevas a pedir a F1: no hay `EJECUTADO` si falta una constancia de las esperadas; una constancia no se edita.

## Qué hace cada servicio
Sale del catálogo de datos (`docs/catalogo-de-datos.md`, columna de sensibilidad). Cada dueño confirma sus tablas antes de empezar.

| Servicio | Se borra o reemplaza | Se conserva |
|---|---|---|
| `identidad` | Nombre, contactos, credenciales, dispositivos, sesiones | La fila del usuario, sin datos que lo identifiquen |
| `kyc` | Imágenes y datos del documento, una vez vencidos | Mientras no vencen: aparte, cifrados |
| `cumplimiento` | Lo vencido del expediente | Expediente, formularios y reportes, por su plazo |
| `nucleo-financiero` | Alias y datos de la cuenta bancaria de destino | Movimientos, asientos y saldos, sin tocar |
| `aportes`, `entregas`, `garantia`, `tarifas`, `erp` | Copias de nombre, documento o cuenta | Pagos, entregas, deudas, comprobantes y asientos |
| `grupos`, `transparencia`, `organizador` | El nombre que ven los demás pasa a «Participante que se fue» | Que el cupo existió, sus turnos y su resultado |
| `conversaciones` | El texto de sus mensajes privados | Mensajes que son prueba de un reclamo o una disputa abiertos |
| `notificaciones` | Dirección de envío, preferencias y contenido | Que se avisó, cuándo y por qué canal, mientras corre un plazo |
| `publicidad` | Datos de contacto del socio que es persona | Cobros y repartos |
| `inversiones` | Nada que identifique; contesta `SIN_DATOS` si es así | Posiciones y comprobantes |
| `auditoria` | Nada: la bitácora guarda identificadores | Bitácora y registro de accesos, completos |

Los archivos del almacén se borran **después** de confirmar la transacción, con un trabajo que reintenta. La constancia sale cuando el
archivo ya no está.

## Qué se conserva por ley y por qué
Lo dice `politica_retencion`, con su base y sus meses; el plan lo copia al aprobarse. Este diseño no agrega ni interpreta plazos.
Dos cosas las tiene que confirmar Legal antes de escribir código: los plazos y citas del catálogo, y si conservar con nombre «aparte y
cifrado» cumple mientras corre el plazo.

Una persona con la retención corriendo recibe seudonimización. Cuando el plazo vence, un trabajo diario emite un plan nuevo para lo que
quedó. Sin ese trabajo, lo conservado quedaría para siempre.

## Corrida que solo cuenta
El plan tiene un modo `SIMULACION`. Cada servicio hace el mismo recorrido con las mismas consultas, y en vez de escribir devuelve cuántas
filas y archivos tocaría por tabla. Es el modo por defecto: ejecutar de verdad se habilita por configuración, servicio por servicio, y
apagado significa que el mensaje se guarda y no se procesa. Los totales van a Cumplimiento sin nombrar a la persona; `cumplimiento` no
informa cantidades de lo reservado. La corrida real se compara con la simulada: si no coinciden, se deshace.

## Fallas
| Situación | Qué pasa |
|---|---|
| Un servicio está caído | Kafka guarda el mensaje; la solicitud sigue en proceso |
| El mensaje llega dos veces | La segunda no cambia nada y vuelve a mandar la constancia |
| Un servicio falla siempre | A las 24 horas sin constancia, aviso a Cumplimiento con el servicio que falta, sin la persona |
| La persona volvió a operar | `NO_SE_PUEDE`: el proceso se detiene en ese servicio y lo ve Cumplimiento. Por eso `nucleo-financiero`, `grupos` y `garantia` contestan primero, y el resto recién después |
| Se restaura un respaldo viejo | Vuelve lo borrado. El procedimiento de restauración tiene que repetir los procesos `EJECUTADO` posteriores al respaldo |
| Datos en mensajes ya publicados | Los eventos llevan identificadores. Se revisa con el catálogo antes de empezar; el que lleve otra cosa se corrige primero |

## Cómo se prueba que la contabilidad y la bitácora siguen íntegras
Con base real, el rol de cada servicio y Kafka real. Antes y después de ejecutar un borrado:

1. Debe igual a haber en cada asiento, y los totales por cuenta no cambian.
2. El saldo de cada billetera, calculado desde el libro, no cambia.
3. La cantidad de filas y el resumen criptográfico de cada tabla de solo agregado no cambian.
4. La cadena de la bitácora se verifica completa.
5. La base rechaza, con el rol del servicio, editar o borrar un movimiento.
6. Se busca en todas las bases el nombre, el documento, el teléfono, el correo y la cuenta de la persona sintética: aparecen solo en lo
   conservado por ley.
7. Con un servicio apagado de verdad, la solicitud no se puede cerrar.
8. El mismo mensaje dos veces: una sola ejecución.
9. La corrida que solo cuenta no escribe ninguna fila, y sus totales son los de la corrida real.
10. Las constancias de dos personas, una con un caso reservado y otra sin, son iguales.

## Reparto propuesto
| Lote | Qué | Depende de |
|---|---|---|
| 1 | `auditoria`: lista esperada, constancias, cierre por la base, aviso de lo que falta | — |
| 2 | Pieza común en `plataforma`: consumir una vez, ejecutar, constancia | 1 |
| 3 | `identidad` y `kyc`, con el almacén de archivos | 2 |
| 4 | `nucleo-financiero`, `grupos`, `garantia` (contestan primero) | 2 |
| 5 | El resto, un servicio por lote | 2 |
| 6 | Vencimiento de lo conservado y respaldo restaurado | 3 a 5 |
| 7 | Prueba de punta a punta con lo de arriba | todos |

Los lotes 3, 4 y 5 no comparten archivos: pueden ir a la vez.

## Decisiones abiertas
| Tema | Supuesto | Quién decide |
|---|---|---|
| Conservar con nombre, aparte y cifrado, mientras corre el plazo | Sí | Legal |
| Plazos y citas del catálogo de retención | Los actuales | Legal |
| Qué ven los demás de un grupo cuando alguien se fue | «Participante que se fue» | Producto |
| Mensajes que la persona mandó en un grupo | Se borra el texto y queda el lugar | Producto y Legal |
| Horas sin constancia antes de avisar | 24 | Cumplimiento |
