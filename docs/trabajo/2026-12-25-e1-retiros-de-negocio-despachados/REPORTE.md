> **AVANCE: 10 / 10 — 100,0 %.**

# Reporte — El retiro de un negocio se despacha solo y Tesorería ve lo que espera

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h27` (sobre la condición 84, `…-h26`)
- Peldaño: `TESTED` con PostgreSQL y rol reales; la lista y las firmas, por HTTP dentro del servicio. El banco es el proveedor de prueba y publicidad, un doble.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El despacho toma los retiros de negocio si están habilitados. Frenado o en enfriamiento espera, y sale en la corrida siguiente cuando se puede | `*CU149Despacho*` | PASS |
| H1.S1.M2 | `GET /contabilidad/retiros-pendientes`: del que más espera al más nuevo, con sus horas, de a páginas. Una persona recibe 403 | `*RetirosPendientes*` | PASS |
| H1.S1.M3 | En pruebas, el ADMIN del negocio termina su retiro; VENTAS 403 y otro negocio 404. Pagado dos veces, sale una sola vez del libro | `*CU149Despacho*` | PASS |
| H1.S1.M4 | Lo pedido antes de encender el despacho espera dos firmas de Tesorería: con una, o dos de la misma persona, no sale; el lote es todo o nada; repetir la firma no cambia nada; frenado, ni liberado sale | `*CU149Despacho*`, `*RetirosPendientes*` | PASS |
| H1.S1.M6 | Quien pidió el retiro no puede ser ninguna de las dos firmas, tampoco escribiendo en la base. La regla se mira otra vez al poner la orden en camino, así que no sale por ningún otro lado | `*CU149Despacho*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M7 | Al arrancar el servicio escribe cuántos retiros de negocio esperan firmas y cuántos salen solos; la guía de producción dice que la fecha es la del encendido | `*CU149Despacho*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M8 | Quien es o fue parte del negocio en los últimos doce meses no firma (AP-CU11-24). Si no se puede comprobar, 503 AP-CU11-26. Si quien propuso se sumó después, su propuesta se retira y se hace de nuevo. Quien firma declara que no tiene parte, y cada firma queda en `evento_dominio` con su persona | `*CU149FirmaConVinculo*`, `*VinculosPorHttp*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M9 | El freno se mira antes de cada envío al banco, también al reintentar | `*CU149NegocioFrenado*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M10 | Si publicidad contesta que todavía no puede confirmar un negocio, ese no sale y los demás sí: no cuenta como caída | `*FrenoPorHttp*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M5 | Regresión de `nucleo-financiero` y `auditoria`, y barrido del repo | cinco corredores, `testBarrido` | PASS ([salida](./evidencia/pruebas.txt)) |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la pantalla de Tesorería (E6) y el texto «en proceso» del portal (E9).

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | Los de siempre: el pago usa el mismo camino que ya estaba probado para el negocio |
| Idempotencia | La referencia es la orden: dos despachos no pagan dos veces |
| Cuadre | 1.000,00 de ventas menos un retiro de 300,00: el libro dice 700,00 |
| Reversa | No cambia (CU-14) |
| Redondeo | No hay divisiones |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que alguien termine el retiro de otro negocio, o que la lista muestre de quién es cada retiro |
| Control | `RetiroDeUnNegocio` exige el rol ADMIN en `publicidad`; la lista no trae nombres, cuentas ni destino |
| Prueba | Los rechazos de M2 y M3 |
| Amenaza | Que una sola persona libere plata acumulada |
| Control | `LiberarRetiros` exige TESORERIA_OPERAR y dos personas, ninguna la que lo pidió; `ck_orden_retiro_liberacion` lo repite en la base |
| Prueba | AP-CU11-24, el 403 sin permiso y el rechazo de la base |
| Riesgo residual | La lectura de la lista no deja rastro por persona, porque no trae datos de ninguna |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Con los servicios reales y en TEST.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- `publicidad` contesta por un doble: `consultarVinculoConElNegocio` la escribe E3 y todavía no existe. Hasta que esté desplegada, nadie puede firmar.
- Esa consulta no conoce a los beneficiarios finales ni a quien fue representante legal y ya fue reemplazado: es la condición 190, de otra sesión. Mientras tanto lo cubre la declaración, y sin la 190 los retiros de negocio no se encienden en producción.
- Sin `SOCIOS_RETIROS_DESPACHO_DESDE` no sale solo ningún retiro de negocio: hay que cargar la fecha al encender. Una fecha vieja mandaría lo acumulado; la carga quien despliega.
- En pruebas, terminar un retiro de negocio a mano también respeta la regla: sin la fecha, o pedido antes, hacen falta las firmas.
- Las firmas quedan en la orden, con persona y hora, y en `evento_dominio`. Hoy nadie escucha ese aviso: es rastro.
- En producción sigue haciendo falta un proveedor de pagos: sin él no se despacha ninguno, de personas ni de negocios.

## Decisiones y ambigüedades
- Mandar o no los de negocio depende de `SOCIOS_RETIROS_HABILITADOS`, la bandera que ya decide si se pueden pedir. Apagarla frena los que no salieron; al que ya está en el banco se le sigue leyendo la respuesta.
- Ambigüedades: ninguna.
