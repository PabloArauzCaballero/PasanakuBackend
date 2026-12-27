# TEST, un solo pase: detalle para la persona del servidor

La hoja para trabajar es [HOJA-CORTA.md](./HOJA-CORTA.md). Acá está qué hace cada comando, qué mirar y qué hacer si dice `PARAR`. Cada comprobación está explicada en la [guía](./GUIA-DEL-PASE.md); el resumen dice en qué línea.

**Hasta que termine el pase, en TEST:** no fusionar nada en `test`, no redesplegar desde Coolify salvo donde se pide, no suspender cuentas, no cerrar días, y no aprobar reembolsos de cuotas pagadas por QR.

## Antes de cerrar (el día del pase, de 08:00 a 10:00)

| Comando | Qué hace | Si dice `PARAR` |
|---|---|---|
| `cuentas` | Pausa el despliegue automático. Crea once cuentas de servicio y prepara las de `alarmas` y `notificaciones`. Los valores quedan en `/opt/aportaya/secretos/`, un archivo por servicio | `ERROR` con el nombre de un servicio: avisar, no repetir |
| Coolify | Cargar «[Qué cargar](./VARIABLES.md#qué-cargar-para-este-pase)». Son 39 variables de las cuentas, más las otras de la lista | — |
| `correo` | Pide una dirección y manda un correo | Revisar las `GMAIL_*` en Coolify. Sin correo, el personal no puede activar su autenticador |
| `preparar` | Más de 70 comprobaciones, y el ensayo del cambio en una copia de la base. No cambia nada. **Se puede repetir** | Resolver lo que nombra y repetir. Si es un dato y no una variable, avisar: decide la orquestadora |
| `canales` | Crea en Kafka los canales que faltan, vacíos. Solo corre si `preparar` no tuvo otro `PARAR` que el del CI | Kafka sin memoria: avisar. Si se corta, repetir |

`AVISAR` no frena: se manda igual a la orquestadora. Lo que dice «tiene importes» se mira solo en el servidor.

## Con TEST cerrado (el día del pase, desde las 10:00)

| Comando | Qué hace | Si dice `PARAR` |
|---|---|---|
| `cerrar` | Pide escribir `CERRAR`. Cierra la entrada, espera que termine lo pendiente, guarda el respaldo, **lo restaura en otra base para probarlo**, protege PostgreSQL e instala los guiones del pase | Todavía no cambió nada importante. `bash pase/pase.sh reabrir` deja TEST como estaba |
| Fusión | La hace la orquestadora | Si `test` no queda igual al código del pase, `desplegar` no sigue |
| `desplegar` | Espera la fusión y la app nueva, confirma los canales, detiene los servicios viejos, cambia la base, construye e instala | Antes de detener los servicios: avisar, y `reabrir`. Después: no se reabre, se corrige o se vuelve atrás |
| `comprobar` | Se copia de la hoja corta con la dirección de TEST adelante. Los frenos: páginas, cuentas, mensajes, funciones apagadas. Crea las cuentas de `alarmas` y `notificaciones` | Cerrar la entrada con el comando que muestra, y avisar. Con el arreglo hecho, repetir `comprobar`: abre la entrada solo |
| Coolify | Borrar `APORTAYA_RETENCION_VENCIMIENTO_CRON` y redesplegar. Solo con `comprobar` en `SEGUIR` | — |
| `confirmar` | Quince minutos después del redespliegue. Alarma de prueba, asientos, interruptores, topes y colas | Casi siempre alcanza con esperar y repetir. Si se repite, avisar |
| `abrir` | Prende lo automático | Avisar |

**Volver atrás:** `bash pase/pase.sh volver`. Muestra la hora del respaldo y cuántas personas y movimientos se perderían, y pide escribir `VOLVER`, o `BORRAR LO NUEVO` si TEST ya se abrió. Lo decide otra persona. Primero restaura aparte: si el respaldo no sirve o no entra en el disco, dice `PARAR` y la base queda como estaba. Después de `abrir` o de `reabrir` ya no se puede: borraría lo cargado desde entonces.

**Si el pase no se hace:** `bash pase/pase.sh abandonar` vuelve a prender el despliegue automático, y solo si `test` tiene lo mismo que está desplegado. Mientras tanto queda apagado, también después de un reinicio.

**Para mirar por dónde va,** desde otra terminal: `bash pase/pase.sh ver`. Si se corta la conexión, el comando sigue.

## Qué prueba cada persona, de 13:10 a 14:40

La lista completa está en el paso 7 de la guía. Una misma persona puede cubrir dos filas, salvo donde dice «distintas».

| Quién | Cuántas | Para qué |
|---|---|---|
| Personas de prueba, con teléfono Android y la app nueva | 2 distintas | Transferir, comprar, retirar, pagar una cuota, invitarse por número y anular una invitación, abrir los avisos |
| Superusuario o administrador, con autenticador activo | 2 distintos | Entrar al backoffice, y dar un rol que aprueba el otro |
| Cumplimiento (`OFICIAL_CUMPLIMIENTO`) | 2 distintas | Aprobar un cliente nuevo, y probar una apelación: quien rechazó no la resuelve |
| Publicidad (`OPERADOR_PUBLICIDAD`) | 2 distintas | Alta de un negocio inventado y una campaña de prueba: una carga y otra aprueba. **Antes no hacían falta; con este pase, sí** |
| Quienes proponen y aprueban parámetros financieros | 2 distintas | La espera de un día para retirar a una cuenta nueva (7-B). Sin eso no se avisa que TEST volvió |
| Sistemas: quien tiene el cargo «Administrador técnico de servicios» (`SYSTEMS_ADMIN`); si no hay nadie, un administrador de plataforma | 1 | Ver la alarma de prueba en su campana y marcarla como leída |
| Tesorería y Contabilidad | 1 y 1, distintas | Contabilidad pasa a conciliar la custodia, y ve lo atrasado que se asienta |
