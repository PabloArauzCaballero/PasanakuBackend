# Lo único que tiene que hacer una persona, en orden

Resumen de [GUIA-DEL-PASE.md](./GUIA-DEL-PASE.md), que manda: ahí está cada comando completo y qué hacer si no sale lo esperado. En el servidor, desde `/opt/aportaya`, en una sola terminal. **Si una comprobación no da lo que dice, parar.** No pegar claves en ningún chat.

**Desde hoy, en TEST:** no aprobar reembolsos de cuotas pagadas por QR ni cerrar días hasta que esté este pase, y no suspender cuentas.

Se corta el servicio del paso 8 al 14. El corte más largo que se midió en ensayos fue de 214 segundos con las imágenes ya construidas; construirlas en el servidor tarda mucho más y no se midió.

| # | Qué hace | Comando, o paso de la guía | Tiene que salir |
|---|---|---|---|
| 1 | Pegar los nombres que usa todo lo demás | «Abrir una terminal», antes del paso 1 | `1` |
| 2 | Frenar lo automático | `systemctl stop aportaya-autodespliegue.timer aportaya-vigia.timer; mkdir -p vigia; touch vigia/mantenimiento` | `systemctl is-active aportaya-autodespliegue.timer` dice `inactive` |
| 3 | Ver qué versión corre | «Qué versión corre hoy TEST» | Una fila de la tabla que diga «Seguir». Hoy se espera `a1cea2507`, con `true` / `true` / `false` |
| 4 | Cargar las variables en Coolify y crear las cuentas de servicio. **Borrar, si están, los topes de correo de antes:** `NOTIFICACIONES_CORREO_TOPE_DIARIO` (500) y `NOTIFICACIONES_CORREO_RESERVADO` (200); con ellos se pasa el límite diario de la casilla | Paso 1 | Paso 1-B: `SEGUIR` |
| 5 | Anotar los valores y comprobar los apagados | Paso 1-D | `SEGUIR` en todas las comprobaciones, también la de los topes de correo |
| 6 | Mirar la base y los datos | Pasos 2-B y 3 | Ninguna fila que diga «Parar», y `SEGUIR` en `fichas`, en los días cerrados y en los expedientes de medidas |
| 7 | Ensayar el esquema en una copia, con TEST andando, si el pase trae #1071 | Paso 3-B | Lo que dice el paso |
| 8 | Cerrar la entrada, respaldar y **probar** el respaldo | Paso 4, **antes de las 16:00 de Bolivia** | `RESTAURA BIEN` y dos líneas iguales |
| 9 | Proteger PostgreSQL contra reinicios | Paso 4-B | `init=true` y `MISMA BASE` |
| 10 | Instalar los guiones del pase | Paso 4-C | Seis `igual`, un `1` y `SEGUIR` |
| 11 | Avisar que se puede fusionar, y esperar la app nueva | Paso 5 | `SEGUIR`, con la dirección de la app |
| 12 | Crear los canales de mensajes | Paso 5-B | `rc=0`, y `SEGUIR` |
| 13 | Detener los servicios viejos (`17`), construir y desplegar. **Abre la entrada solo** | Paso 6, **antes de las 18:00 de Bolivia** | `listo en <código>` |
| 14 | Esperar a que el gateway encuentre a todos, y crear un grupo de prueba | Paso 7, `gateway_ve` | `SEGUIR`, y el grupo creado |
| 15 | Los seis frenos | Paso 7 | `SEGUIR` en todos. Con un `PARAR`, cerrar la entrada |
| 16 | Las cuatro confirmaciones con código, con la app nueva | Paso 7 | Sin código se rechaza, con código sale |
| 17 | Las alarmas: crear su cuenta y ver la de prueba | Paso 7 | Una persona la ve en la campana, y llega al correo |
| 18 | El resto de las comprobaciones | Paso 7, hasta 7-I | Lo que dice cada una. **No cerrar ningún día antes del 7-I** |
| 19 | Avisar que TEST volvió: actualizar la app antes de entrar. Si el pase trae la 225, avisar a quien mira los tableros que grupos y volumen comprometido suben de golpe por una corrección | Paso 7 | — |
| 20 | Prender lo automático | Paso 8 | Los dos temporizadores en la lista |

**Necesita a otras personas:** Contabilidad (avisada antes, por lo atrasado que se asienta), alguien de Sistemas que vea la alarma, dos personas de prueba para el paso 16, dos oficiales de Cumplimiento (`OFICIAL_CUMPLIMIENTO`) y dos operadoras de publicidad (`OPERADOR_PUBLICIDAD`) para probar el alta de un negocio y las apelaciones, y quien decide si hay que volver atrás.

**Volver atrás:** «Si algo sale mal», en la guía. Se pierde lo que se haya cargado en TEST después del respaldo del paso 8.
