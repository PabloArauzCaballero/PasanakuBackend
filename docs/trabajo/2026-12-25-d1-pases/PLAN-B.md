# TEST en dos pasos (plan reemplazado el 26/12)

> **Ya no vale.** El dueño pidió todo en TEST el domingo 27/12, en **un solo pase**. Manda la [HOJA-CORTA.md](./HOJA-CORTA.md) y, para el detalle, la [guía](./GUIA-DEL-PASE.md). Esto queda como registro de por qué se había partido en dos y de las condiciones de cada parte.
>
> **Si las dos tandas nuevas no llegan a tiempo,** se puede pasar solo lo del paso 1, con el PR #1203 y el código `2dbb9fbc1`: esa guía está en el historial, en el commit `8dc8f2a4f`. Lo decide la orquestadora.

**El usuario eligió dos pasos el 26/12**, en el chat de la orquestadora. Este archivo nació como «plan B». Actualizado: 26/12, 16:25 UTC. Sale de leer código y de ensayos con datos sintéticos.

- **Paso 1:** #1189, la última unión y la corrida chica. Objetivo: domingo 27, de 08:00 a 14:00 de Bolivia.
- **Paso 2:** visuales, cuota con código, 286, 224, anuncios, alta de negocios, webs y enlaces.

## Para quien retome

| Qué | Estado |
|---|---|
| Guía, `piezas` y variables, adaptadas al paso 1 | Hecho. `piezas` probada contra 26e19ad9f: solo pide lo que trae la corrida chica |
| [Hoja de la persona del servidor](./PASOS-DE-LA-PERSONA.md), con cargos, y [avisos](./AVISO-A-QUIENES-PRUEBAN.md) | Hecho. Falta que los vea el usuario |
| **Commit que se prueba y se fusiona: `dev` 2dbb9fbc1**, en el PR #1203 (punta 6c73a4266) | El código es idéntico al de `dev`. Contra 7db59ce4c solo cambian cinco archivos de prueba y una nota de pantalla del backoffice: valen la comparación, el ensayo de datos y el de T1 |
| Comparación (275) y ensayo de datos | **Bien** sobre 7db59ce4c, desde `test` 2cb096d08 y desde `dev` 0f9d66ea4 ([evidencia](./evidencia/paso-1-7db59ce4c.txt)). `piezas`: `SEGUIR` |
| Ensayo de T1 | **Bien** (04:52 UTC): 18 servicios nuevos arriba, canales creados antes del corte, cuentas de servicio (13), frenos de cola y de interruptores, `guardadas` y vuelta atrás. Fue sobre 7db59ce4c, partiendo de una base con datos; ahí también anduvo invitar por número y entrar con el enlace (302), según F1 |
| Tiempo de construcción en el servidor | **Falta leerlo.** Está en el registro del servidor: paso 1-E, fila 1-bis del sábado |
| CI | #1196 pasó completa y `dev` también, con «Release iOS» (corrida 51914842242, 16:47 UTC). La completa del PR: corrida 51973210685 |
| Versión de contrato de la app, de «2» a «3» (E4) | Adentro del commit final. T1 lo comprueba en vivo; es condición del paso 1 |
| PR a `test` | **Abierto en borrador: #1203**, rama `claude/d1-pase-test-20261227`. Chocaron los 18 archivos previstos, resueltos con la versión de `dev`; de `test` se suman solo 22 documentos. «Piezas»: `SEGUIR` |
| Quedan para el paso 2, a propósito (F1) | bfa6ea46b, 7eaded9d1, 46a6a3f38 y a440deb6b |
| Catálogo de impuestos (303, E13 en la corrida chica; revisa R7) | Los controles están en la guía (paso 3) y en `RIESGOS-MAIN.md` (30). Arreglo en 4d2f017f0, con el conforme de R7; falta que entre en la corrida chica |
| Guía del paso 2 | **Sin empezar** |
| Cómo recibe la app nueva quien prueba en iPhone | **Sin averiguar.** El aviso solo explica Android |

A `test` fusiona solo la orquestadora. Qué falta fusionar en `dev`: [RETOMAR.md, de F1](https://github.com/pabloarauzcaballero/pasanakubackend/blob/claude/f1-retomar-20261226/docs/operacion/fusion/RETOMAR.md).

**Dueña de cada condición que frena:** 275, D1 · 204, T1 (ensayo final) · 270, E15 (visto de R1; R7 ya dio conforme a 61372503e) · 261, E6 · 238, E15 · 258 y 239, E17 y E4 · 280, E11 · 285, E5 (vistos de R4 y R5) · 205, E4 (visto de R1).

**Cuatro condiciones de R7**, y dónde están en la guía: orden `identidad` y `notificaciones`, `grupos`, `aportes`, `nucleo-financiero` (paso 6) · vencimiento de compras en `-` hasta resolver las entregas sin pagar (pasos 1 y 7) · `libro -agregar` después de subir y antes de cerrar días (7-I) · `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` sin cargar (queda en `false`).

**Recomendación:** hacerlo, con el paso 1 = **#1189, la última unión y una corrida mínima con la 285, la 296 y el motivo de la 205 en la app**. #1189 solo, no. El paso 2 lleva la corrida chica, la cuota con código, lo que espera permiso (E2, E7, E8, E9, E10) y la tanda visual.

**Lo que cuesta:** dos cierres de TEST de 6 horas en vez de uno, y dos corridas completas de comprobaciones. **Lo que tiene que aceptar el usuario:** TEST recibe antes el paso 1 sin la tanda visual, que él había pedido antes de TEST.

## 1. Interruptores

La app del paso 1 sale del mismo commit que el servidor. **La app instalada hoy no sirve para comprar** en el servidor nuevo: hay que actualizarla antes de entrar.

| Qué | Paso 1 |
|---|---|
| Código para pagar la cuota | No existe en el paso 1: se paga como hoy. No cargar `CUOTA_EXIGIR_SEGUNDO_FACTOR` |
| Transferencia igual a una reciente (286) | Dejar afuera **también el servidor**: sin su app, la persona no podría confirmarla |
| `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` | `true`, a mano. La app de hoy ya manda el código |
| `COMPRA_EXIGIR_SEGUNDO_FACTOR` | `true`. La app del paso 1 manda el código |
| `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` | `true`, como hoy. Registrar la cuenta de cobro desde la app sigue sin poder hacerse, igual que hoy |
| `CONSUMO_DE_SOCIOS_HABILITADO` | `true`, con la última unión |
| `APORTAYA_RETENCION_VENCIMIENTO_CRON` | `-` al desplegar; se enciende en el paso 7 de la guía |
| Inversiones (las dos), retiros de negocios, reembolsos por otros canales, reversos con QR, reemplazo y traspaso de cupo | Apagados |

## 2. Las 39 condiciones sin aprobar

**Frenan el paso 1 (9):**

| Condición | Por qué | Qué falta |
|---|---|---|
| 275 | Evita perder un arreglo ya hecho | Hecha sobre 26e19ad9f, bien. Se repite sobre la corrida mínima |
| 204 | Sin los pasos previos los servicios no arrancan bien | Repetir los frenos en el ensayo final |
| 270 | Plata: el asiento de una transferencia | Vistos |
| 261 | Plata y sanciones: qué pasa al aceptar un descargo | CI y vistos |
| 238 | El cierre diario y los extractos. Hoy ya fallan; frena porque el pase cambia ese mismo cálculo | Vistos |
| 258, con la 239 | Seguridad: el cambio de contraseña. Van juntas | Vistos |
| 280 | Sin ella, SUPER_ADMIN pierde un permiso | Vistos |
| 285 | Los adjuntos de soporte son nuevos: el pase los estrenaría sin esto | Vistos |

**La última unión ya está cerrada: 26e19ad9f** (02:17 UTC). Mi comparación y el ensayo de datos dieron bien. Trae la 276: R5 la aprobó, y dijo que TEST ya se comporta así hoy, así que no frenaba.

**La 285 no está adentro.** Va después, en una corrida mínima junto con la 296, del mismo servicio. F1 la arma cuando las dos tengan los vistos de R4 y R5. El commit de la 285 es 453031e1c; el de la 296 está en curso.

**Aparte, la 205: con observaciones, no cumplida.** El paso 1 trae el rechazo de un segundo retiro igual, con el mismo importe y la misma cuenta. Pasa mientras el primero siga en camino, sin importar cuánto tarde, o si ya se pagó y se pidió hace menos de 10 minutos. No tiene interruptor, y la app no ofrece «es otro retiro». No se pierde plata: no se aparta nada.

La orquestadora la acepta para el paso 1, hasta el paso 2, si se cumplen tres cosas:

- [x] R7 lo confirma, por mensaje, sobre 26e19ad9f: sí, con observaciones. Se rechaza antes de apartar saldo, y dos pedidos a la vez tampoco se escapan. Sus observaciones:
  - Un retiro trabado en camino bloquea otro igual sin límite. En TEST, alguien tiene que contestar por el proveedor de prueba.
  - Si el primero fue rechazado, se puede volver a pedir enseguida.
  - Cambiar el importe sirve, aunque sea un centavo, y pide un código nuevo.
  - No sirve para producción sin la app nueva.
- [ ] La app muestra un motivo entendible. **Hoy no se cumple** (leído en 26e19ad9f): el servidor contesta 422 `AP-CU11-25`, la app no conoce ese código y muestra «Algo salió mal de nuestro lado. Probá de nuevo en un momento». Además ofrece «Reintentar el retiro» diciendo que no sabe si llegó, y ese reintento se vuelve a rechazar mientras el primero siga en camino. Hace falta un cambio chico en la app: sumar el código a `errores_del_dinero.dart` con su texto, y a `rechazos_definitivos.dart`, con su prueba. La orquestadora se lo asignó a E4, con visto de R1, para la corrida mínima.
- [ ] Mandar el aviso a quienes prueban, con este texto, aprobado por la orquestadora: «Si pedís dos retiros iguales, el segundo se rechaza. Esperá a que el primero termine y a que pasen 10 minutos desde que lo pediste, o cambiá el importe».

**Solo faltan; TEST queda como hoy (29):**

- Esperan permiso (16): 65, 208, 181, 245, 284, 225, 116, 216, 218, 120, 277, 63, 215, 224, 111, 127. Las rutas de estas funciones ya están en `test`: el paso 1 no las estrena.
- Van al paso 2 (2): 286 y 202.
- Ya está en la última unión (1): 276.
- Entran al paso 1 si llegan, y no lo frenan (10): 209, 262, 269, 234, 279, 296, 299, 228, 243, 7. La 209, si se puede, adentro: el pase cambia el borde.

Que no empeoren sale de comparar rutas y código, no de probarlas. R4 lo confirmó para 116, 120, 216 y 218, leyendo 61372503e contra a1cea2507: ninguna empeora, y las cuatro siguen abiertas para el paso 2.

**Además de las 39**, frenan las ya aprobadas que todavía no están en `dev`: 250, 28, 38 y 217 vienen en la última unión.

## 3. ¿Con #1189 solo?

**No.** Trae cambios sin la otra mitad, y eso puede dejar a TEST peor que hoy:

- Trae el marketplace nuevo (#1178) sin la 250: R1 puso que ningún pase sale sin ella.
- Trae los permisos nuevos (#1175) sin #1177 ni la 217: la guía dice «van juntos, o ninguno».
- No trae la comisión al mayor (28), ni la 38: una devolución de cuota pagada por QR podría figurar hecha sin mover la plata.
- El extracto de un día seguiría fallando para quien operó entre las 20 y las 24.

Se ganaría poco: F1 cierra la última unión en menos de una hora. Lo que sigue llevando tiempo es su CI y los vistos.

## 4. Qué hace una persona en el servidor

Los 20 pasos de [PASOS-DE-LA-PERSONA.md](./PASOS-DE-LA-PERSONA.md), sin cambios.

| Tramo | Reservar |
|---|---|
| Antes, con TEST andando: variables, cuentas de servicio, mirar los datos (pasos 1 a 7) | 2 horas, sin medir. Se puede hacer el día anterior |
| Con TEST cerrado (pasos 8 a 19) | 6 horas. La construcción en el servidor nadie la midió |

Hacen falta también dos personas de prueba, alguien de Sistemas, Contabilidad avisada, dos oficiales de Cumplimiento y dos operadoras de publicidad. Es fin de semana: conviene confirmarlas ya.

## 5. Primer horario posible

- **Sábado 26, de 08:00 a 14:00 de Bolivia:** solo si antes de las 08:00 están la última unión y la corrida mínima en `dev` en verde, los vistos del punto 2, mi comparación y el ensayo de datos, y el ensayo de T1 sobre ese mismo commit. Es poco probable: son muchas cosas en 10 horas.
- **Domingo 27, de 08:00 a 14:00:** el primero que me parece realista. La corrida mínima suma una CI más: tiene que estar fusionada el sábado, con tiempo para repetir los ensayos sobre el commit final.
- Con todo listo a media mañana, se puede empezar a cerrar hasta las 12:00: 6 horas terminan a las 18:00, y la vuelta atrás tiene que terminar antes de las 20:00.

## Si se elige

1. Dejo una variante de la comprobación `piezas`. La de hoy dice `PARAR` en el paso 1, porque exige la app de E2 y la cuota.
2. Reviso la guía para el paso 1 y, después, para el paso 2: su punto de partida y sus cambios de base son otros.
3. Ensayo los datos dos veces: de a1cea2507 al paso 1, y del paso 1 al paso 2.
