# Diseño — Ejecutar el borrado de datos en cada servicio (condición 248)

- Fecha: 2026-12-26 · Versión 3 · R3 la aprobó el 2026-12-26; R4, conforme con dos aclaraciones ya escritas · Estado: **propuesto, sin código**
- Destino: PRODUCCIÓN, después de TEST, junto con la 247 · Revisan: R4 y R3, **antes de escribir código**
- Parte de CU-07 (247): dos personas ya aprobaron el borrado y la solicitud está en proceso.

## Condiciones para empezar (orquestadora, 2026-12-26)
1. R4 y R3 aprueban este diseño antes de la primera línea de código.
2. Se prueba sobre una **copia** con datos sintéticos, nunca sobre un servidor.
3. La primera corrida **solo cuenta**.
4. No se toca el libro ni lo que la ley obliga a conservar.
5. La 247 no se habilita hasta que esto esté adentro y probado.

## Qué se logra
Aprobado un borrado, cada servicio borra o seudonimiza lo suyo y deja una constancia. La solicitud se puede dar por cumplida recién con
**todas** las constancias. La contabilidad y la bitácora no cambian.

**Kill-test:** con un servicio apagado, o que dice «no se puede», nadie borró nada y la persona no lee «eliminado».

## Principio: se corta la identidad, no se tocan los hechos
Los servicios se refieren a una persona por `usuario_id`, un UUID que no dice quién es.

1. **Lo que identifica** se reemplaza o se borra donde vive.
2. **Los hechos** (movimientos, asientos, aportes, sanciones) quedan como están, con el mismo `usuario_id`.
3. **Lo que la ley obliga a conservar** con nombre y documento queda aparte, cifrado, y solo lo abre Cumplimiento con motivo y rastro.

## Flujo: consultar, preparar y, recién después, ejecutar
| # | Fase | Quién | Qué hace |
|---|---|---|---|
| 1 | — | `auditoria` | Con la segunda firma, congela el plan y **la lista de servicios que tienen que contestar** |
| 2 | Consultar | Cada servicio | Contesta `PUEDE`, `TODAVIA_NO` o `NO_SE_PUEDE`. **No congela nada**: la persona sigue operando, aunque un servicio tarde días |
| 3 | Preparar | Cada servicio | Con todos en `PUEDE`: vuelve a comprobar, guarda **su propio congelado** y contesta `LISTO`, en una sola transacción |
| 4 | Decidir | `auditoria` | Compara la lista con el catálogo. Con todos `LISTO`, una sola escritura condicional pasa a `DECIDIDO`. Desde ahí no hay vuelta |
| 5 | Decidir | `auditoria` | Anota a la persona en la lista de afuera de los respaldos. Con eso confirmado, pasa a `EJECUTANDO` y emite `EJECUTAR` en la misma transacción |
| 6 | Ejecutar | Cada servicio | Borra sus filas, anota los archivos que faltan y pone la marca de persona borrada, en una transacción |
| 7 | Ejecutar | Cada servicio | Borra los archivos, comprueba que no quede ninguna versión, y recién ahí deja la constancia `HECHO` o `SIN_DATOS` |
| 8 | Ejecutar | `notificaciones` e `identidad` | **Últimos**, en ese orden, y solo después de volver a comparar la lista con el catálogo. Antes sale el último aviso |
| 9 | Cerrar | `auditoria` | Compara por última vez; si no falta nadie, pasa a `EJECUTADO` |
| 10 | Cerrar | Cumplimiento | Cierra la solicitud. La base no lo permite sin el paso 9 (R-SEG-23) |

**El último aviso no dice que ya se cumplió**, porque todavía falta: «Estamos terminando de borrar tus datos. Es el último mensaje que vas a
recibir de nosotros.» Es el mismo para toda persona.

### `LISTO` es una promesa
Congelar solo en `identidad` no alcanza: no frena un token ya emitido, la transferencia de otra persona, un aviso de la pasarela ni una saga en marcha.

- Cada servicio que se puede negar guarda su congelado en **la misma transacción** en que contesta `LISTO`. Vale hasta que le digan ejecutar o
  cancelar. **Nunca se descongela por su cuenta**, tampoco si pasa el plazo: vuelve a mandar su respuesta y espera.
- Todas sus entradas, pedidos y consumidores, miran el congelado de **cada persona que participa**, también la que recibe. Antes toman el turno de esa
  persona: compartido para operar, exclusivo para congelar. Hace falta un turno y no una fila, porque quien no está congelado no tiene fila que
  bloquear. El turno de la persona va primero, en el orden ya acordado con dinero (persona, clave, iguales, billeteras).
- A quien le transfiere se le contesta lo mismo que cuando una cuenta no puede recibir por cualquier otra causa.

### Plata que llega con la cuenta congelada
Una recarga ya pagada en el banco no se rechaza ni se pierde. `nucleo-financiero` la registra **por aplicar**, con su operación de origen, y manda
`TODAVIA_NO`, que retira su `LISTO`.

| Cuándo llega el retiro del `LISTO` | Qué pasa |
|---|---|
| Antes de `DECIDIDO` | Se cancela. Al descongelar se aplica la recarga y queda en el saldo de la persona |
| Después de `DECIDIDO` | Ya no se puede parar. Va a la cuenta de Tesorería de partidas sin identificar, **con la operación de la que vino** |

Lo mismo vale para lo que llegue más tarde. Quien ya no tiene cuenta lo reclama por Soporte con el comprobante del pago: Tesorería lo cruza con la
operación de origen y lo devuelve al medio desde el que se pagó, con dos personas. No hace falta conservar su nombre para eso.

### Algo que abre otro contra la persona
Una deuda, una sanción o una disputa las inicia alguien más, y no se rechazan. Se tratan igual que esa plata: el servicio las registra y, en la
misma transacción, retira su `LISTO`. Antes de `DECIDIDO` eso cancela. Después ya no se puede parar: queda como hecho, con el `usuario_id`.

Al ejecutar, cada servicio **vuelve a comprobar** dentro de su transacción. Lo que haya aparecido no frena el borrado de lo que identifica, pero
sí decide qué se conserva: lo que hace falta para seguir ese caso queda aparte y cifrado, y Cumplimiento lo ve.

### La decisión es una sola
Ejecutar, cancelar y «se acabó el plazo» compiten. Los tres son la misma escritura en `auditoria`: pasar de `PREPARANDO` a **un** destino, con la
condición en el propio `UPDATE`, y el mensaje sale en esa transacción. Quien llega segundo no cambia ninguna fila y no emite nada.

Todas las órdenes van por **un solo tema**, con `usuarioId` como clave, para que lleguen en orden. Aun así, un reintento puede adelantarse: cada
servicio guarda la última orden de cada intento, y si `CANCELAR` llegó primero, un `PREPARAR` posterior del mismo intento no congela.

### Cómo cancela la persona
Hasta `DECIDIDO`, puede. Con la cuenta congelada el ingreso sigue abierto, solo para ver cómo va su pedido y cancelarlo. Si no puede entrar, Soporte
comprueba quién es, como en cualquier recuperación de acceso, y lo pide en su nombre. Después de `DECIDIDO` la pantalla dice que ya no se puede.

## Estados y salida
| Estado del proceso | Desde | Hacia |
|---|---|---|
| `PLANIFICADO` | la segunda firma | `CONSULTANDO` |
| `CONSULTANDO` | paso 2, nada congelado | `PREPARANDO`, `EN_ESPERA` o `NO_PROCEDE` |
| `PREPARANDO` | paso 3, congelado, **24 horas como máximo** | `DECIDIDO`, `EN_ESPERA` o `NO_PROCEDE` |
| `EN_ESPERA` | algún `TODAVIA_NO`, o se acabó el plazo | `CONSULTANDO`, con otro intento, o `NO_PROCEDE` |
| `NO_PROCEDE` | algún `NO_SE_PUEDE`, la persona cancela o Cumplimiento lo decide | fin, sin haber borrado |
| `DECIDIDO` | paso 4 | `EJECUTANDO`, cuando la lista de afuera confirmó |
| `EJECUTANDO` | paso 5 | `EJECUTADO` |
| `EJECUTADO` | paso 9 | fin |

Al salir de `PREPARANDO` hacia `EN_ESPERA` o `NO_PROCEDE` se emite `CANCELAR`. Las 24 horas las cuenta solo `auditoria`.

Cambios a lo que hoy rige en la base, todos por el generador:
- `uq_proceso_anonimizacion_usuario_id` pasa a ser único **solo entre los procesos abiertos** de una persona. Así entran el segundo intento y el
  plan que se arma cuando vence lo conservado.
- R-SEG-23 admite cerrar como rechazada una solicitud confirmada **solo** si su proceso está en `NO_PROCEDE`.
- La constancia es única por proceso, **intento**, fase, modo y servicio.

## La corrida que solo cuenta
Es el modo por defecto. Ejecutar de verdad se habilita servicio por servicio.

- El **modo** (`SIMULACION` o `REAL`) va en el proceso, en cada mensaje, en la constancia y en la clave que evita repetir. Una corrida
  simulada no puede hacer que la real se saltee. La base no acepta `EJECUTADO` con una constancia simulada.
- Devuelve cuántas filas y archivos tocaría cada servicio, por tabla. **`cumplimiento` no informa ninguna cantidad, para nadie:** si solo
  callara lo reservado, el hueco lo delataría.
- La corrida real cuenta y borra en la misma transacción, y compara **eso**. Compararla con una simulación de otro día trabaría el borrado por
  un aviso de más.

## La reserva de Cumplimiento
Nadie, tampoco quien atiende el pedido, puede deducir que hay un caso, una alerta o un reporte.

1. En la consulta y al preparar, `cumplimiento` contesta igual y no congela nada propio.
2. **Para toda persona se conserva lo mismo**, en `identidad` y `kyc`, por el mismo plazo general. El plan no depende de si hay un caso.
3. Al vencer ese plazo, `cumplimiento` contesta `LISTO` o `TODAVIA_NO`. Nunca dice por qué, y el texto es el mismo que el de cualquier plazo que
   todavía corre. La pantalla no dice qué servicio contestó: dice «todavía hay datos que la ley obliga a guardar».
4. En el pedido de la persona, antes de que venza ese plazo, `cumplimiento` contesta siempre `LISTO`: lo suyo se conserva aparte, y un «no» delataría.
5. Contesta en el mismo tiempo para todos: guarda la respuesta y la manda con una tarea fija, no al terminar.

## La persona borrada no vuelve sola
Un evento atrasado, uno reprocesado o la reconstrucción de una copia pueden volver a escribir un nombre. Cada servicio guarda una marca
`persona_borrada` (solo `usuario_id`, proceso y fecha) y sus consumidores la miran **en la misma transacción** en que escriben: si está, guardan
el hecho sin lo que identifica.

## Archivos
El almacén tiene versiones: borrar un objeto deja la anterior, y hoy dar de baja solo pone una etiqueta. Hace falta una operación nueva que borre
**todas** las versiones y compruebe que no quede ninguna. Las claves de los archivos se anotan en `archivo_por_borrar`, en la misma transacción
que borra las filas; una tarea las borra y reintenta. Sin ellas borradas no hay constancia.

## Respaldos
- La lista de borrados ejecutados (solo identificadores) se guarda **fuera** de los respaldos de las bases, en un lugar de solo agregado. Si
  viviera adentro, un respaldo viejo perdería justo lo que hay que repetir. Se escribe en el paso 5, **antes** de ordenar ejecutar: un respaldo
  tomado a mitad de la ejecución también la encuentra.
- Un entorno restaurado no atiende a nadie hasta reaplicarla. La reaplicación se puede forzar aunque el servicio crea que ya lo hizo.
- El dato sigue en los respaldos hasta que vencen. Cuánto viven tiene que estar escrito, y es parte de lo que se le dice a la persona.

## Contratos
Todos llevan `procesoId`, `intento` y `modo`. Ninguno lleva nombre, documento, motivo ni lo que se conserva.

| Evento | Emite | Agrega |
|---|---|---|
| `auditoria.borrado_ordenado` | `auditoria` | `orden` (`CONSULTAR`, `PREPARAR`, `EJECUTAR`, `CANCELAR`), `usuarioId`, `servicios`, `entidades` que ya se pueden borrar |
| `<servicio>.borrado_respondido` | cada servicio | `orden` que contesta y `resultado`; también retira un `LISTO` |
| `<servicio>.borrado_ejecutado` | cada servicio | `resultado`, `ejecutadoEn`, y conteos solo si es `SIMULACION` |

`auditoria.anonimizacion_planificada`, que hoy no escucha nadie, se retira al entrar estos. `auditoria` comprueba que la constancia venga del tema
del servicio que dice ser, que ese servicio esté en la lista y que el proceso, el intento y el modo existan.

A quien no contestó se le **vuelve a emitir** cada hora: Kafka no guarda para siempre, y un mensaje que falla puede terminar en la cola de descarte.
A las 24 horas, alarma reservada a Cumplimiento con el servicio que falta, sin la persona.

## Qué hace cada servicio
Sale del catálogo de datos. Cada dueño confirma sus tablas antes de empezar.

| Servicio | Puede negarse porque | Se borra o reemplaza | Se conserva |
|---|---|---|---|
| `nucleo-financiero` | Hay saldo, retención o algo en viaje | Alias y datos de la cuenta bancaria | Movimientos, asientos y saldos |
| `grupos` | Está en un grupo que no terminó | El nombre que ven los demás: «Participante que se fue» | Que el cupo existió, turnos y resultado |
| `garantia` | Hay deuda o un expediente abierto | Copias de nombre | Deudas, expedientes y sanciones |
| `aportes`, `entregas` | Hay un pago o una entrega en curso | Copias de nombre, documento o cuenta | Pagos, entregas y comprobantes |
| `tarifas`, `erp`, `inversiones` | Hay un cobro, una factura o una posición abierta | Copias de nombre o documento | Comprobantes, facturas y asientos |
| `publicidad` | Hay una compra o un reparto en curso | Datos de contacto | Cobros y repartos |
| `kyc` | — | Imágenes y datos del documento, vencidos | Mientras no vencen, aparte y cifrados |
| `cumplimiento` | Nunca, en el pedido de la persona | Lo vencido del expediente | Lo demás, por su plazo |
| `transparencia`, `organizador` | — | El nombre visible | Reputación e historial, por `usuario_id` |
| `conversaciones` | Hay un reclamo o una disputa abiertos | El texto de sus mensajes privados | Lo que es prueba |
| `auditoria` | — | Por decidir: ver abajo | Bitácora y registro de accesos |
| `notificaciones` | — | Dirección, preferencias y contenido | Que se avisó, cuándo y por qué canal |
| `identidad` | — | Nombre, contactos, credenciales, dispositivos y sesiones | La fila, sin datos que identifiquen |

### Copias que no están a la vista
Cada una se borra, vence sola en un plazo escrito, o Legal acepta que quede. Ninguna se da por limpia sin buscar.

| Dónde | Qué puede tener | Propuesta |
|---|---|---|
| `respuesta_idempotente` y caché del gateway | Respuestas completas | Vencen solas; se borran las de la persona |
| `evento_dominio`, temas de Kafka y cola de descarte | Lo que lleve cada evento | Identificadores; el que lleve otra cosa se corrige antes. La cola de descarte se vacía por persona |
| Redis | Sesiones y contadores | Vence solo |
| Registros y trazas de servicios y gateway | IP y rutas | Vencen solos; los plazos, escritos |
| `bitacora_evento`, `registro_acceso_datos` | IP, navegador, motivo libre, valor anterior y nuevo | **Decisión de Legal.** No se editan. Si algo tiene que irse, se cifra desde el origen con una llave por persona y se destruye la llave |
| `intento_autenticacion` y otras de solo agregado con contacto | Teléfono o correo intentado | Lo mismo |
| Glosas y motivos libres en tablas que no se editan | Lo que alguien escribió | Se buscan; decide Legal |
| Proveedores de avisos y de identidad | Lo que ya recibieron | Se les pide la baja por su canal, con constancia |

### La llave por persona
La llave resuelve el choque entre «no se edita» y «se borra»: la fila queda igual y deja de poder leerse. Vale solo para lo que se
escriba después de tenerla; lo anterior necesita la decisión de Legal.

- **No puede volver con un respaldo.** Su destrucción se anota en la lista de afuera y se repite al restaurar.
- **Perder la de alguien que no se fue deja su bitácora ilegible.** Las llaves tienen copia propia, separada de las bases, con vencimiento corto y
  escrito. El borrado termina de ser cierto cuando vence esa copia, y ese plazo se le dice a la persona.
- **El resumen encadenado de la bitácora se calcula sobre lo cifrado**, así la cadena se sigue verificando con la llave destruida.

## Qué se conserva por ley y por qué
Lo dice `politica_retencion`, con su base y sus meses; el plan lo copia al aprobarse. Este diseño no agrega ni interpreta plazos. Cuando uno vence, una
tarea diaria arma un proceso nuevo para lo que quedó.

## Fallas
| Situación | Qué pasa |
|---|---|
| Un servicio está caído al consultar | Nada se congeló ni se borró; se le vuelve a preguntar |
| Un servicio está caído al preparar | Nada se borró; a las 24 horas `auditoria` cancela, todos descongelan y el proceso pasa a `EN_ESPERA` |
| Al ejecutar hay una deuda, una sanción o una disputa que no estaba | Se borra lo que identifica, se conserva aparte lo que ese caso necesita y se avisa a Cumplimiento |
| Un servicio congelado no recibe la decisión | Sigue congelado y vuelve a mandar su respuesta; `auditoria` le repite la orden que corresponde |
| La lista de afuera no contesta | El proceso queda en `DECIDIDO`, sin borrar, y reintenta; si pasa el plazo, alarma |
| Un servicio está caído al ejecutar | Los demás terminan; la solicitud sigue en proceso y se le vuelve a emitir |
| El servicio muere entre las filas y los archivos | Las claves quedaron anotadas: la tarea sigue |
| Muere entre los archivos y la constancia | Repite la comprobación y la deja |
| El mensaje llega dos veces, o de un intento viejo | No hace nada y vuelve a mandar la constancia que ya tiene |
| Entra un servicio nuevo con un proceso abierto | Los pasos 4, 8 y 9 comparan con el catálogo. En el 4 no se decide hasta que conteste; en el 8, `identidad` espera |

## Cómo se prueba
Sobre una copia con datos sintéticos, el rol de cada servicio, Kafka, Redis y almacén reales. Antes y después:

1. Debe igual a haber en cada asiento; totales por cuenta y saldos desde el libro, iguales.
2. Cantidad de filas y resumen criptográfico de cada tabla de solo agregado, iguales. Cadena de la bitácora, verificada.
3. La base rechaza, con el rol del servicio, editar o borrar un movimiento.
4. Se buscan nombre, documento, teléfono, correo y cuenta de la persona sintética en: todas las bases, el almacén **con todas sus versiones**, los temas
   y la cola de descarte, Redis, los registros y las trazas. Aparecen solo en lo conservado por ley.
5. Con un servicio que dice `NO_SE_PUEDE` y los demás listos: nadie borró nada, la cuenta vuelve a operar y la solicitud se puede cerrar.
6. Con la cuenta congelada no entra una recarga, y termina bien un retiro que estaba en viaje.
7. Se mata el servicio entre cada par de pasos, y al volver termina solo.
8. Un evento viejo con el nombre, después de borrar: no vuelve a escribirlo.
9. El mismo mensaje dos veces: una sola ejecución. Una corrida simulada no escribe nada ni saltea la real.
10. Una constancia de otro servicio, de otro intento o simulada: rechazada.
11. Se restaura un respaldo de verdad y se reaplica la lista: la persona no vuelve.
12. **Dos personas, una con un caso reservado y otra sin:** plan, mensajes, constancias, tiempos, simulación, pantalla y respuesta, iguales.

13. Una transferencia de otra persona y un aviso de la pasarela, justo entre `LISTO` y la decisión: o entran antes y no hay `LISTO`, o no se aplican.
    La plata del aviso queda por aplicar y el total cuadra.
    Lo mismo con una disputa que otra persona abre entre `LISTO` y la decisión, y otra después de la decisión.
14. `CANCELAR` antes que `PREPARAR`: el servicio no queda congelado.
15. Ejecutar, cancelar y el vencimiento a la vez, muchas veces: gana uno y sale un solo mensaje.
16. Un token emitido antes de congelar: no mueve plata en ningún servicio, y sirve para cancelar.
17. Se restaura un respaldo tomado en `PREPARANDO`, en `DECIDIDO` y en `EJECUTANDO`: la persona está en la lista de afuera, así que se ejecuta
    en los tres. La lista manda sobre lo que diga la base restaurada.
18. Con la llave destruida, la bitácora no se lee y su cadena se verifica; con la copia, la de otra persona se recupera.

## Condiciones de R3 para el código
1. Anotar en la lista de afuera es repetible: si `auditoria` muere antes de pasar a `EJECUTANDO`, vuelve a anotar sin duplicar.
2. Al restaurar, la lista manda sobre el estado de la base (prueba 17).
3. Los turnos de varias personas se toman ordenados por identificador. El exclusivo se pide con espera máxima; si no lo consigue, contesta
   `TODAVIA_NO`.
4. Que ninguna entrada se saltee el turno lo comprueba una prueba que recorre el código, no una lista a mano.
5. Pasar plata a partidas sin identificar lleva su asiento, su clave y el cuadre desde el mayor. Se prueba también devolverla.
6. Las vueltas entre `EN_ESPERA` y `CONSULTANDO` tienen un tope. Al llegar, lo mira Cumplimiento.

## Reparto propuesto
| Lote | Qué | Depende de |
|---|---|---|
| 1 | `auditoria`: estados, intentos, decisión única, lista, constancias, reemisión, alarma y cierre | — |
| 2 | `plataforma`: consumir una vez, turno y congelado por persona, última orden de cada intento, marca de persona borrada, archivos por borrar, borrado con versiones | 1 |
| 3 | `identidad`: congelar y descongelar; ingreso solo para mirar y cancelar | 2 |
| 4 | Los que se pueden negar: `nucleo-financiero`, `grupos`, `garantia`, `aportes`, `entregas`, `tarifas`, `erp`, `inversiones`, `publicidad` | 2 y 3 |
| 5 | `kyc`, `cumplimiento`, `transparencia`, `organizador`, `conversaciones` | 2 |
| 6 | `notificaciones` y el borrado de `identidad`, últimos | 4 y 5 |
| 7 | Lista fuera de los respaldos (antes de cualquier ejecución real), restauración y vencimiento de lo conservado | 1 |
| 7 bis | Llave por persona, si Legal la elige | Decisión de Legal |
| 8 | Prueba de punta a punta | todos |

## Decisiones abiertas
Un lote que depende de una de estas no empieza sin ella.

| Tema | Supuesto | Quién decide |
|---|---|---|
| Conservar con nombre, aparte y cifrado, mientras corre el plazo | Sí | Legal |
| Plazos y citas del catálogo de retención | Los actuales | Legal |
| Bitácora, registro de accesos y textos libres que no se editan | Quedan hasta su plazo | Legal |
| Cuánto viven los respaldos, y decírselo a la persona | Sin definir | Legal y sistemas |
| **Alguien con una sanción firme borra todo y se registra de nuevo** | Se conserva lo mínimo para reconocerlo (documento resumido, sin nombre), igual para toda persona | Cumplimiento y Legal |
| Qué ven los demás de un grupo cuando alguien se fue | «Participante que se fue» | Producto |
| Horas con la cuenta congelada esperando a un servicio | 24 | Cumplimiento |
| Cuánto vive la copia de las llaves | Sin definir | Legal y sistemas |
| Horas sin constancia antes de avisar | 24 | Cumplimiento |
