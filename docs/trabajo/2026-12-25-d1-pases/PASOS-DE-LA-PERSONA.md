# TEST, paso 1: lo que hace la persona del servidor

**Sábado 26: preparar, con TEST andando. Domingo 27: el pase, de 08:00 a 14:00 de Bolivia.** En el servidor, desde `/opt/aportaya`, en una sola terminal. Cada comando está en la [guía](./GUIA-DEL-PASE.md), en el paso que dice cada fila. **Si algo no da lo que dice «Tiene que salir», parar y avisar a la orquestadora.** No pegar claves en ningún chat.

**Desde hoy, en TEST:** no fusionar nada en `test`, no redesplegar desde Coolify, no suspender cuentas, no cerrar días, y no aprobar reembolsos de cuotas pagadas por QR.

## Sábado, con TEST andando (reservar 2 horas; sin medir)

**El PR del pase es el #1203**: las filas con ★ ya se pueden hacer el sábado. Los comandos de la guía ya llevan ese número. No fusionarlo.

| # | Qué hace | Paso de la guía | Tiene que salir |
|---|---|---|---|
| 1 | Abrir la terminal, mirar versión y memoria, y correr `guardadas` | «Antes de empezar», y `guardadas` en el paso 6 | `1`, versión `2cb096d08` y `SEGUIR` en las dos |
| 1-bis | **Leer cuánto tardó en construir este servidor**, y mandarlo a la orquestadora. Se puede hacer ya | 1-E | `SEGUIR` |
| 2 | Cargar en Coolify las claves y direcciones nuevas. **Los interruptores no: van el domingo** | 1 | — |
| 3 ★ | Crear las cuentas de servicio y cargarlas en Coolify | 1 y 1-B | `SEGUIR` |
| 4 | Mandar el correo de prueba, y ver que nadie del personal quede afuera | 1-C | `MANDADO`, recibido, y ninguna fila `FRENA` |
| 5 | Anotar los valores de hoy y ver que lo apagado siga apagado | 1-D | `SEGUIR` en todas |
| 6 | Mirar la base y los datos. **`impuestos` tiene que correrse el sábado** | 2-B y 3 | Ninguna fila `PARAR` |
| 7 ★ | Ensayar el cambio de base en una copia. **Con `PARAR` no hay corte**; si dice `R-TAR-32`, decide Contabilidad | 3-B | `SEGUIR` |
| 7-bis ★ | Crear los canales de mensajes nuevos | 3-C | `SEGUIR`, y Kafka sin reinicios |

## Domingo

| Hora | # | Qué hace | Paso de la guía | Tiene que salir |
|---|---|---|---|---|
| 07:00 | 8 | Confirmar con la orquestadora que se hace. Repetir las filas 1, 5, 6 y 7, hacer la 7-bis si faltó, y las comprobaciones de la corrida completa y de «piezas» | «Antes de empezar», 1-D, 3 y 3-B | `SEGUIR` en todas |
| 07:30 | 9 | Pausar lo automático, y recién después cargar los interruptores: transferir y comprar en `true`, vencimiento de compras en `-` | 2 y 1 | El despliegue automático dice `inactive` |
| 08:00 | 10 | **Cerrar TEST**, respaldar y **probar** el respaldo | 4 | `RESTAURA BIEN` y dos líneas iguales |
| | 11 | Proteger la base e instalar los guiones | 4-B y 4-C | `MISMA BASE`, y seis `igual` |
| 08:30 | 12 | Avisar a la orquestadora: **fusiona ella, nadie más**. Mientras se arma la app, confirmar los canales | 5 y 5-B | Dos `SEGUIR`, con la dirección de la app. **Sin la app lista para bajar no se sigue** |
| 09:00 | 13 | Ver que las imágenes viejas estén guardadas. Detener los servicios viejos, construir y desplegar. **Al terminar, abre la entrada solo** | 6 | `SEGUIR`, `17` y `listo en <código>` |
| 11:10 | 14 | Comprobar todo, con las otras personas | 7, hasta 7-I | `SEGUIR` en todos los frenos |
| 12:40 | 15 | Mandar el aviso de que TEST volvió | [AVISO](./AVISO-A-QUIENES-PRUEBAN.md) | — |
| | 16 | Volver a prender lo automático | 8 | Los dos temporizadores en la lista |

De 12:40 a 14:00 es margen. Las horas son estimadas; la de construir se corrige con lo que dé la fila 1-bis.

- **Si a las 14:00 no dice `listo en`:** avisar a la orquestadora. Volver atrás tiene que terminar antes de las 20:00.
- **No se cierra TEST después de las 12:00.** La guía frena recién a las 16:00, pero ya no alcanza para las 6 horas y volver atrás.
- **Volver atrás:** «Si algo sale mal», en la guía. Se pierde lo que se cargó en TEST después del respaldo de la fila 10.

## Personas que hacen falta el domingo

Una misma persona puede cubrir dos filas, salvo donde dice «distintas».

| Quién | Cuántas | Cuándo | Para qué |
|---|---|---|---|
| Quien opera el servidor, con acceso a Coolify | 1 | 07:00 a 14:00 | Toda esta hoja |
| Quien decide volver atrás | 1 | 08:00 a 14:00, por teléfono | Si algo falla |
| Dos personas de prueba, con teléfono y la app nueva | 2 distintas | 11:10 a 12:40 | Transferir, comprar, retirar, pagar una cuota e invitarse por número |
| Superusuario o administrador, con autenticador activo | 2 distintas | 11:10 a 12:40 | Entrar al backoffice, y dar un rol que aprueba la otra |
| Sistemas | 1 | 11:10 a 12:40 | Ver la alarma de prueba en su campana |
| Cumplimiento (`OFICIAL_CUMPLIMIENTO`) | 2 distintas | 11:10 a 12:40 | Aprobar un cliente nuevo, y probar una apelación: quien rechazó no la resuelve |
| Quienes proponen y aprueban parámetros financieros | 2 distintas | 11:10 a 12:40 | La espera de un día para retirar a una cuenta nueva (7-B). Sin eso no se avisa que TEST volvió |
| Tesorería y Contabilidad | 1 y 1, distintas | Avisadas el sábado; disponibles desde las 11:10 | Contabilidad pasa a conciliar la custodia, y ve lo atrasado que se asienta |

**Las dos operadoras de publicidad que pedí antes no hacen falta en el paso 1:** eran para el alta de negocios nueva, que va en el paso 2.
