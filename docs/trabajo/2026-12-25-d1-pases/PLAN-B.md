# Plan B: TEST en dos pasos

Propuesta del 26/12, 02:05 UTC, para que la elija el usuario. El plan principal no cambia mientras tanto. Sale de leer el código de `test` (a1cea2507), #1189 (2f73f64ad) y la última unión (88e35be31, que todavía va a cambiar). No se probó en ejecución.

**Recomendación:** hacerlo, con el paso 1 = **#1189, la última unión y una corrida mínima con la 285 y la 296**. #1189 solo, no. El paso 2 lleva la corrida chica, la cuota con código, lo que espera permiso (E2, E7, E8, E9, E10) y la tanda visual.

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

**Frenan el paso 1 (10):**

| Condición | Por qué | Qué falta |
|---|---|---|
| 275 | Evita perder un arreglo ya hecho. Ya se sabe de uno: a 88e35be31 le falta la primera invitación tras un reinicio, que TEST ya tiene | El SHA definitivo; la corro yo |
| 204 | Sin los pasos previos los servicios no arrancan bien | Repetir los frenos en el ensayo final |
| 270 | Plata: el asiento de una transferencia | Vistos |
| 261 | Plata y sanciones: qué pasa al aceptar un descargo | CI y vistos |
| 238 | El cierre diario y los extractos. Hoy ya fallan; frena porque el pase cambia ese mismo cálculo | Vistos |
| 276 | Seguridad: quitar un acceso rige enseguida | Pasar el cambio, con su prueba |
| 258, con la 239 | Seguridad: el cambio de contraseña. Van juntas | Vistos |
| 280 | Sin ella, SUPER_ADMIN pierde un permiso | Vistos |
| 285 | Los adjuntos de soporte son nuevos: el pase los estrenaría sin esto | Vistos |

**Dos de estas diez hoy quedan fuera de la última unión**, según F1 (02:06 UTC): la 285 y la 276. Para no frenar el paso 1:

- **285:** la última unión ya está cerrada y no la suma. Va después, en una corrida mínima junto con la 296, del mismo servicio. F1 la arma cuando las dos tengan los vistos de R4 y R5. El commit de la 285 es 453031e1c; el de la 296 está en curso.
- **276:** F1 ya le preguntó a R5. Entra solo si R5 la aprueba antes del cierre. Si no, R5 y R4 tienen que decir si TEST ya se comporta así hoy. Si es así, pasa a «solo faltan»; si el paso 1 lo empeora, sigue frenando.

**Decisión aparte, la 205.** El paso 1 trae el rechazo de un segundo retiro igual (mismo importe y misma cuenta) mientras el primero está en camino, o si se pagó hace menos de 10 minutos. No tiene interruptor, y la app no ofrece «es otro retiro». No se pierde plata: la persona espera o cambia el importe. **Propongo aceptarlo en el paso 1**, pero hoy la condición dice que no pasa: lo tienen que levantar la orquestadora y R7.

**Solo faltan; TEST queda como hoy (28):**

- Esperan permiso (16): 65, 208, 181, 245, 284, 225, 116, 216, 218, 120, 277, 63, 215, 224, 111, 127. Las rutas de estas funciones ya están en `test`: el paso 1 no las estrena.
- Van al paso 2 (2): 286 y 202.
- Entran al paso 1 si llegan, y no lo frenan (10): 209, 262, 269, 234, 279, 296, 299, 228, 243, 7. La 209, si se puede, adentro: el pase cambia el borde.

Que no empeoren sale de comparar rutas y código, no de probarlas. En particular, falta que R4 confirme 116, 120, 216 y 218.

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
