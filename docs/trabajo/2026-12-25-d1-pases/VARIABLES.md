# Variables que cambian con los pases

## Qué cargar para este pase

En Coolify → aplicación `aportaya-api` → *Environment Variables*, **después** de `pase.sh cuentas` y sin redesplegar. Lo que lleva 🔒 no se pega en ningún chat; si hay que inventarlo, `openssl rand -hex 32`. **Si una con 🔒 ya tiene valor, no cambiarla.**

| Variable | Valor |
|---|---|
| `<SERVICIO>_SERVICIO_TELEFONO`, `_CLAVE` 🔒 y `_TOTP_SEMILLA` 🔒 (39) | Las tres de cada archivo de `/opt/aportaya/secretos/`: `aportes`, `cumplimiento`, `entregas`, `erp`, `garantia`, `grupos`, `inversiones`, `kyc`, `nucleo-financiero`, `publicidad`, `transparencia`, `notificaciones` y `alarmas`. El de `organizador` no se carga. **Sin las 39, el despliegue no empieza** |
| `URL_BACKOFFICE` | `https://backoffice.aportaya.161.97.85.216.sslip.io` |
| `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` | `true` |
| `CONSUMO_DE_ASIENTOS_HABILITADO` y `CONSUMO_DE_SOCIOS_HABILITADO` | `true` |
| `APORTAYA_RETENCION_VENCIMIENTO_CRON` | `-` (un guion). Se borra después de `comprobar` |
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `false` |
| `RETIRO_DESEMBOLSO_MODO` | `prueba` |
| `SOCIOS_KYB_NIVEL_KYC_MINIMO` | `BASICO` |
| `CUENTA_LOGICA_BANCO_PROPIO_BOB` | `1.1.04` |
| `NOTIFICATION_EMAIL_PROVIDER` y `NOTIFICACIONES_CORREO_PROVEEDOR` | `gmail_api` en las dos |
| `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET` 🔒, `GMAIL_REFRESH_TOKEN` 🔒 y `GMAIL_FROM_EMAIL` | Las de la cuenta de correo de la empresa. Si ya están cargadas, no tocarlas. Si falta alguna, se le pide a quien administra esa cuenta; no se inventan. `pase.sh correo` prueba que sirvan |
| `CONTACTO_LLAVES` 🔒 y `CONTACTO_LLAVE_VIGENTE` | `1:` y al azar; `1` |
| `INVITACIONES_CLAVE` 🔒, `SOCIOS_CUENTAS_PIMIENTA` 🔒 y `PUBLICIDAD_ENTREGA_PEPPER` 🔒 | Al azar, una distinta para cada una |
| `ALARMAS_BD_CLAVE` 🔒 y `GRAFANA_ADMIN_PASSWORD` 🔒 | Al azar, una distinta para cada una |
| `CRIBADO_LISTAS_SIMULADAS` | `true`, solo en TEST. El código la trae en `false`, y sin ella ningún alta de negocio termina |
| `CRIBADO_DOBLE_DISPONIBLE` | `true`, solo en TEST. En `false`, la fuente de listas aparece caída |

**No tocar:** `SEGURIDAD_PIMIENTA`, `MFA_LLAVES`, `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` y las demás `CRIBADO_*`: solo se cargan las dos de la tabla.

**Si están cargadas, borrarlas:** `MODELO_A_HABILITADO` en `true` (con ella `garantia` no arranca), `CUOTA_EXIGIR_SEGUNDO_FACTOR`, `PUBLICIDAD_PUBLICOS_POR_COMPRAS`, `REEMPLAZO_Y_DISOLUCION_HABILITADO`, `TRASPASO_DE_CUPO_HABILITADO`, `EXIGIR_CUENTA_DE_SERVICIO`, `ALARMAS_VIGIA_HABILITADO`, `CONTACTO_EN_GRUPO_HABILITADO`, `NOTIFICACIONES_CORREO_TOPE_DIARIO`, `NOTIFICACIONES_CORREO_RESERVADO`, `NOTIFICACIONES_CORREO_ALARMAS` y las `IDENTIDAD_CORREO_*`.

`pase.sh preparar` revisa esta lista y nombra lo que falte o sobre. No comprueba que las claves sean las correctas ni su largo, salvo el de `PUBLICIDAD_ENTREGA_PEPPER`.

**Todo lo que sigue es detalle, para consultar.** Donde diga otra cosa, manda esta lista.

## Detalle

Nombres y valores **no secretos**. Lo secreto lleva 🔒 y nunca se escribe acá: se genera en una terminal propia con
`openssl rand -hex 32` y se carga en Coolify → aplicación `aportaya-api` → *Environment Variables*.

Sale de comparar `docker-compose.coolify.yml` entre `test` (5b391ffd8) y `dev` (d3d7f9ca5), más lo que suman los PR abiertos. Con `test` en e74ddb1b6 (#1001; #1132, de las 16:51 UTC, no suma variables) y `dev` en 6bbe43ddd, las nuevas son cinco: `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR`, `COMPRA_EXIGIR_SEGUNDO_FACTOR`, `RETIRO_DESEMBOLSO_MODO`, `QR_NEGOCIO_DE_PRUEBA_SOCIO` y `COMPLETAR_BILLETERAS_HABILITADO` (no tocarla). **El resto de la sección 1 hay que mirarlo igual**: que #1001 esté en `test` no prueba que alguien haya cargado las suyas.
**No se vio qué hay cargado en Coolify**: por eso hay una columna «mirar». Se repite con `python3 ensayo/variables.py <antes> <después>`.

> Lo que abajo dice «paso 1» o «paso 2» es del plan anterior, de dos pasos. Con el pase único no hay dos tandas de variables.

| Nueva en las tandas del 26/12 | Qué cargar | Si falta |
|---|---|---|
| `PUBLICIDAD_PUBLICOS_POR_COMPRAS` (#1178) | Nada | Queda en `false`: los anuncios no se eligen por las compras de la persona |

## 1. TEST, con lo que ya está en `dev`

| Variable | 🔒 | Qué cargar | Si falta |
|---|---|---|---|
| `URL_BACKOFFICE` | no | `https://backoffice.aportaya.161.97.85.216.sslip.io` | **Identidad no arranca y nadie entra.** Es la única obligatoria nueva |
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | no | **`false` desde el principio.** Si hoy está en `true`, cambiarla | Queda en `false`, que es lo correcto. Con `true` se entra con el código del correo y nadie activa su autenticador |
| `MFA_LLAVES` 🔒 y `MFA_LLAVE_VIGENTE` | sí | `1:<llave de 32 o más>` y `1`. **Si ya tienen valor, no cambiarlas** | **Identidad no arranca** |
| `INVITACIONES_CLAVE` 🔒 | sí | 32 o más. **Si ya tiene valor, no cambiarla**: anula enlaces y códigos de respaldo | Las invitaciones fallan |
| `NOTIFICATION_EMAIL_PROVIDER` y las cuatro `GMAIL_*` 🔒 | sí | `gmail_api` y su credencial, si se va a invitar al personal por correo | Con `local` no se invita a nadie |
| `IDENTIDAD_SIEMBRA_OPERADORES` | dato personal | La lista de correos, **solo en Coolify**. Formato en `docs/operacion/ingreso-al-backoffice.md` | No se invita a nadie |
| `NOTIFICACIONES_CORREO_PROVEEDOR` | no | `gmail_api`, junto con `CONTACTO_LLAVES` | Queda en `simulado`: no sale ningún aviso. Con `gmail_api` y alguna `GMAIL_*` vacía, notificaciones no arranca |
| `NOTIFICACIONES_DESPACHO_HABILITADO` | no | Nada | Queda en `true`. **Empieza a despachar la cola acumulada**: ver la guía, paso 3 |
| Las once cuentas de servicio: `<SERVICIO>_SERVICIO_TELEFONO`, `_CLAVE` 🔒, `_TOTP_SEMILLA` 🔒 | sí | Las 33, con `aprovisionar_cuentas_servicio_test.sh` (guía, paso 3) | Con #1038 ese servicio **no arranca**; con #1051 el despliegue ni empieza |
| `RETIRO_DESEMBOLSO_MODO` | no | `prueba`, para ensayar retiros en TEST. **Nunca en producción**: ahí no arranca | Queda en `proveedor`: todo retiro se rechaza antes de retener |
| `QR_NEGOCIO_DE_PRUEBA_SOCIO` | no | El id de un negocio **activo y sintético** de TEST | Sin QR de prueba; lo demás anda |
| `METRICAS_OTLP_HABILITADAS` | no | Mirar: si quedó `false`, borrarla | Pasa a `true`; con `false` no hay métricas |
| `PROMETHEUS_URL` | no | Mirar: si quedó vacía, borrarla | Pasa a `http://prometheus:9090` |

## 2. TEST, lo que se suma al entrar los PR abiertos

| Variable | 🔒 | PR | Qué cargar | Si falta |
|---|---|---|---|---|
| `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` | no | #1037 | **`true` las dos** (condiciones 1, 2 y 16); la de transferir, obligatoria | La de transferir queda en `false`: se transfiere sin segunda confirmación, y el pase no se cierra. La de comprar queda en `true` |
| `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` | no | #1073 (E1, ya en `dev`), E2 `-h7` | **`true`**, con la app nueva publicada antes de instalar (paso 5) | Queda en `true`. Con la app anterior nadie puede registrar la cuenta donde cobra. En producción `false` impide arrancar |
| `REEMPLAZO_Y_DISOLUCION_HABILITADO` | no | E12 `-h24` (condición 185) | **no cargarla**, ni en TEST ni en producción | Queda apagado, que es lo correcto. La leen `garantia` y `grupos` |
| `APORTAYA_RETENCION_VENCIMIENTO_CRON` | no | E1, condición 250 (59e8c56a6) | **`-` antes de desplegar, siempre.** Se borra en el paso 7, después de contar | Sin cargarla corre cada minuto: así queda al cerrar el pase |
| `APORTAYA_RETENCION_VENCIMIENTO_MARGEN` | no | E1, condición 250 | No cargarla | Vale `PT24H`. Con menos de `PT1H`, `nucleo-financiero` no arranca |
| `RECARGA_VENCIDAS_CADA` y `RECARGA_VENCIDAS_PLAZO` | no | #1186 (E6), condición 203 | No cargarlas | Valen `PT15M` y `PT72H`, que es lo correcto |
| `CUENTA_LOGICA_PAGOS_POR_APLICAR_BOB` | no | #1186 (E6), condición 203 | No cargarla. **Provisoria:** la confirma Contabilidad antes de producción | Vale `2.1.04`, saldos en suspenso no identificados. La lee `nucleo-financiero` |
| `CUENTA_LOGICA_PAGOS_POR_APLICAR_USD` | no | #1186 (E6), condición 203 | No cargarla en TEST. **Producción:** Contabilidad tiene que definir la cuenta en dólares | Vacía |
| `TABLEROS_POR_PERSONA` | no | Tableros propios (E16) | No cargarla | Vale 30: cuántos tableros propios guarda cada persona. La lee `auditoria` |
| `CUENTA_LOGICA_CUSTODIA_DE_PAGOS_BOB` / `_USD` | no | última unión | No cargarlas. **Provisorias:** las confirma Contabilidad antes de producción | Bolivianos `1.1.01`; dólares, vacía |
| `CUENTA_LOGICA_GASTO_DE_COMPRAS_BOB`, `CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_BOB`, `CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_BOB`, `CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_BOB` | no | ERP (#1177), última unión | No cargarlas. **Provisorias:** las confirma Contabilidad antes de producción | Valen `5.3.02`, `4.2.01`, `1.2.03` y `2.3.01` |
| `CUENTA_LOGICA_INGRESO_OTRO_BOB`, `CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_BOB`, `CUENTA_LOGICA_POR_COBRAR_OTRO_BOB`, `CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_BOB` | no | ERP (#1177), última unión | No cargarlas en TEST. **Producción:** las define Contabilidad | Vacías |
| `CUENTA_LOGICA_BANCO_PROPIO_USD`, `CUENTA_LOGICA_GASTO_DE_COMPRAS_USD`, `CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_USD`, `CUENTA_LOGICA_INGRESO_OTRO_USD`, `CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_USD`, `CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_USD`, `CUENTA_LOGICA_POR_COBRAR_OTRO_USD`, `CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_USD`, `CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_USD` | no | ERP (#1177), última unión | No cargarlas en TEST. **Producción:** Contabilidad define si hay cuentas en dólares | Vacías |
| `CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO` | no | CU-134 (E17), última unión | La orquestadora propone `true`, y lo decide el usuario | Queda apagada: no puede bajarlo, y se le dice que lo pida a Soporte |
| `TABLEROS_CARGOS_QUE_VEN_EL_LIBRO` | no | Tableros (E16), ADR-098 | No cargarla. Si Dirección tiene que estar, lo decide el usuario | Tesorería, Contabilidad y los dos cargos de auditoría |
| `TABLEROS_MARGEN_MINIMO` | no | Tableros (E16), ADR-098 | No cargarla en TEST. **Producción:** se carga otro valor en Coolify, y no se escribe en el repositorio | El de desarrollo y TEST |
| `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` | no | E5, condición 38 | **no cargarla**, ni en TEST ni en producción; encenderla lo decide el usuario | Queda en `false`, que es lo correcto. La lee `aportes` |
| `TRASPASO_DE_CUPO_HABILITADO` | no | E12 (condición 185) | **no cargarla**, ni en TEST ni en producción | Queda apagado, que es lo correcto |
| `CUOTA_EXIGIR_SEGUNDO_FACTOR` | no | E17 `-h7` y E2 `-h4`, en un mismo PR | **`true`** desde la instalación, con la app nueva publicada antes (paso 5) | Queda en `false`: se paga la cuota sin confirmar, y el pase no se da por cerrado |
| `SOCIOS_RETIRO_EXIGIR_LIGADO` | no | #1113 | `false` hasta el portal nuevo de E9; después `true` | Queda en `false` |
| `PAGO_AUTOMATICO_HABILITADO` | no | #1061 | Nada: queda en `false` (guía, «Lo que queda apagado») | Queda en `false` |
| `REVERSO_DE_PAGO_CON_QR_HABILITADO` y `REVERSO_DE_CUOTA_CON_QR_HABILITADO` | no | #1174 (E5) | Nada, en ningún ambiente (condición de R7) | Quedan en `false` |
| `CUENTA_SUSPENDIDA_PIDE_SOPORTE` | no | E5 `-h15` | Nada: lo decide el usuario | Queda apagada |
| `CONTACTO_EN_GRUPO_HABILITADO` | no | #1179, condición 210 | No se carga | Queda apagada, que es como tiene que estar |
| `CRIBADO_HUELLA_CLAVE` 🔒 | 🔒 | E18, condición 125 | Propia, de 32 caracteres o más | Arranca y revisa todo de nuevo. Con menos de 32, `cumplimiento` no arranca |
| `DOCUMENTO_HUELLA_CLAVE` 🔒 | 🔒 | E18, condición 125 (dicho por E18; el código todavía no está en GitHub) | Propia de cada ambiente, de 32 caracteres o más, y **la misma en `identidad` y en `kyc`**. Cargarla antes de desplegar | Arrancan, pero cada documento cargado mientras tanto queda sin comparar, y no se completa después. Con menos de 32, no arrancan |
| `CRIBADO_PERSONAS_HABILITADO` | no | E18 | Nada: `false` en todos los ambientes, hasta que lo diga la orquestadora | Queda en `false`; en producción suena `ALR-42` a propósito |
| `IDENTIDAD_INGRESOS_A_LA_VEZ` y `IDENTIDAD_INGRESOS_DE_SERVICIOS` | no | #1143 (incluye #1136) | Nada: 4 y 1 | Valen 4 y 1. Un valor que no entra en la memoria o en las conexiones no deja arrancar |
| `NOTIFICACIONES_CORREO_TOPE_DIARIO`, `NOTIFICACIONES_CORREO_RESERVADO` y `NOTIFICACIONES_CORREO_ALARMAS` | no | #1163, en `dev` | **No cargarlas**; borrar el 500 y el 200 de antes | Valen 180, 80 y 40. Con `identidad` suman 490 de los 500 de la casilla |
| `IDENTIDAD_CORREO_*` (13) y `IDENTIDAD_CORREOS_DE_ALARMAS` | no | #1163, en `dev` | No cargarlas | Topes por motivo, 310 por día en total |
| `IDENTIDAD_EDAD_MINIMA` | no | #1163, en `dev` | No cargarla | Vale 18 |
| `GRUPOS_PRECALENTAMIENTO_HABILITADO` | no | #1165, en `dev` | Nada: `true` | Queda en `true` |
| `ALARMAS_BD_CLAVE` 🔒 | 🔒 | #1164 (E6) | 24 caracteres o más, antes de desplegar | Las alarmas que leen la base no se evalúan, y `alarmas` queda no sano |
| `ALARMAS_SERVICIO_TELEFONO`, `ALARMAS_SERVICIO_CLAVE` 🔒 y `ALARMAS_SERVICIO_TOTP_SEMILLA` 🔒 | 🔒 | #1164 | Las escribe el guion de cuentas, con el esquema nuevo ya aplicado (paso 7) | Se calculan pero nadie recibe el aviso |
| `ALARMAS_CORREO_HABILITADO` | no | #1164 y E13 | `true` recién cuando identidad tenga `POST /identidad/avisos/superusuarios` | Queda en `false`: solo llegan a la campana |
| `ALARMAS_VIGIA_HABILITADO` | no | #1164 | Nada: `true` | Queda en `true`. En `false`, nadie se entera si `alarmas` se cae |
| `GRAFANA_ADMIN_PASSWORD` 🔒 | 🔒 | #1164 | 16 caracteres o más | Grafana no arranca; el resto sigue |
| `GRAFANA_PUERTO_LOCAL`, `GRAFANA_COOKIE_SEGURA`, `TABLEROS_URL` | no | #1164 | Nada: Grafana no se publica | `3310`, `false` y vacía. Con una dirección que no sea `https`, `notificaciones` no arranca |
| `ERP_FACTURAS_PUBLICIDAD_HABILITADO`, `NOTIFICACIONES_CAMPANAS_HABILITADO`, `NOTIFICACIONES_CONSULTAS_HABILITADO` | no | #998 y #999, en `dev` | Nada (guía, «Lo que queda apagado») | Quedan en `false` |
| `SOCIOS_KYB_NIVEL_KYC_MINIMO` | no | #977 | **`BASICO`, solo en TEST** (lo decidió el usuario). En producción es una decisión pendiente de Cumplimiento y del usuario | Queda en `INTERMEDIO`, que hoy ningún proceso otorga: nadie puede representar a un negocio. La guía para si falta |
| `ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA`, con `ENTREGAS_ACH_SIMULADO_HABILITADO`, `ENTREGAS_METODO_DESEMBOLSO` y las `ENTREGAS_PROVEEDOR_DESEMBOLSO_*` 🔒 | 🔒 el secreto | ya en `dev` | **Nada durante el pase.** Se encienden en TEST con el paso 8-D, cuando el usuario lo confirme. Si el paso 1-D muestra que ya están en `true`, avisar antes de seguir. **Nunca en producción**: ahí `entregas` no arranca | Queda en `false`. Según T2, las rutas manuales ya no existen y nadie cobraría su turno. No lo reproduje |
| `DILIGENCIAS_REPUBLICAR_AL_ARRANCAR` | no | #1081 | Nada. `true` solo durante el paso 7-E, y después `false` | Queda en `false`. Si queda en `true`, publica avisos de más en cada arranque |
| `RETIROS_CUPO_PONER_AL_DIA` | no | #1095 | Nada. `true` solo durante el paso 7-F, y después `false` | Queda en `false` |
| `PUBLICIDAD_ENTREGA_PEPPER` 🔒 | 🔒 | #977 | Al azar, de 32 caracteres o más | **`publicidad` no arranca**: la guía frena en el paso 1-B |
| `SOCIOS_CUENTAS_PIMIENTA` | 🔒 | #977 | 32 caracteres o más. **No cambiarla después** | No se puede registrar la cuenta de un negocio (503), así que ninguno se aprueba |
| `SOCIOS_KYB_UMBRAL_PARTICIPACION` | no | #977 | No cargarla | Queda en `20` (por ciento), con su fuente en `application.yml`. Falta que Cumplimiento lo confirme |
| `EXPEDIENTE_AVISAR_DE_NUEVO_HABILITADO` y `EXPEDIENTE_AVISOS_DE_PLAZO_HABILITADO` | no | #1065 | No cargarlas | Quedan en `true`: `garantia` avisa el plazo del descargo, y vuelve a avisar una vez por cada expediente abierto sin constancia. Puede verse una tanda de avisos al instalar |
| `TURNOS_ENTREGADOS_CONSUMO_HABILITADO` | no | E11 | No cargarla | Queda en `true`. En `false` ningún grupo termina |
| `ENTREGAS_COMPLETAR_TURNOS_HABILITADO` | no | E11 | No cargarla en el pase | Queda en `false`. Se enciende otro día, en el paso 8-C |
| `IDENTIDAD_SIEMBRA_ARCHIVO` | no | CU-197 | No cargarla | Vacía: no se siembra a nadie |
| `PORTAL_SOCIOS_URL` | no | ya existe | `https://socios.aportaya.161.97.85.216.sslip.io`, si se usa ese dominio en el paso 6-B | El enlace de invitación sale vacío |
| `CONTACTO_LLAVES` 🔒 y `CONTACTO_LLAVE_VIGENTE` | 🔒 | #1070 | `1:<llave>` y `1`, **recién cuando entre el reparto por prioridad** (condición 103). **No reemplazarla después**: agregar una versión. Es la misma para `identidad` y `notificaciones` | No salen los avisos de seguridad: **el pase no sigue** |
| `CRIBADO_DOBLE_DISPONIBLE` | no | #977 y la 216 | **`true`, solo en TEST**; `preparar` frena si no | En `false`, nadie puede aprobar el alta de un negocio. El código nuevo la trae en `true`, pero gana lo que esté guardado en Coolify |
| `CRIBADO_DOBLE_SIN_RESPUESTA` | no | la 216 (E7) | **Nada:** trae un nombre inventado que simula la fuente caída | Usa ese valor |
| `CRIBADO_LISTAS_SIMULADAS` | no | la 216 (E7) | **`true`, solo en TEST** (lo decidió el usuario). Se carga antes de desplegar; `preparar` frena si no está en `true` | Queda en `false`: ningún alta de negocio termina. |
| `CUENTA_LOGICA_BANCO_PROPIO_BOB` | no | E15 `-h14` | `1.1.04` en TEST, con esa cuenta ya sembrada. En producción, **vacía** hasta que Contabilidad confirme cuenta y banco | Pagos a proveedores y cobros quedan esperando; no se pierde nada |
| `URL_COMPROBAR_EXTRACTO` | no | E15, sin entrar todavía | La dirección pública donde se comprueba un extracto | Sin ella, o sin la cuenta de servicio de `nucleo-financiero`, el extracto responde 503 |
| `INVERSIONES_ORDENES_HABILITADAS` | no | #1004 | **Nada.** No se enciende en ningún ambiente hasta que Contabilidad defina la cuenta y exista su asiento (condición 270) | Queda en `false`, que es lo decidido |
| `INVERSIONES_RESCATES_HABILITADOS` | no | condición 270, todavía sin subir | **Nada** | Queda en `true`: rescatar sigue funcionando (ADR-094) |
| `GRAFANA_ADMIN_PASSWORD` | 🔒 | #979 | 16 caracteres o más. Obligatoria para Coolify | Grafana no arranca; el resto sigue |
| `ALARMAS_BD_CLAVE` | 🔒 | #979 | 24 caracteres o más | Parte de las alarmas no se evalúa |
| `ALARMAS_SERVICIO_TELEFONO`, `_CLAVE` 🔒, `_TOTP_SEMILLA` 🔒 | sí | #979 | Las escribe `aprovisionar_cuentas_servicio_test.sh alarmas`, después del esquema | Las alarmas se calculan pero no avisan |
| `TABLEROS_URL` | no | #979 | `http://localhost:3310` si se entra por túnel | Vacía: falta el enlace. Un valor que no sea `https` ni `localhost` impide arrancar notificaciones |
| `ENLACES_URL_BASE`, `ENLACES_DOMINIOS_PERMITIDOS` | no | #985 | Nada: el dominio no está decidido | Sin QR de enlaces; todo destino lo aprueba otra persona. Mal escritas, publicidad no arranca |
| `NOTIFICACIONES_CAMPANAS_HABILITADO`, `ERP_FACTURAS_PUBLICIDAD_HABILITADO` | no | #999, #998 | Nada | Quedan apagadas |

## 3. Mirar en Coolify antes del pase

| Variable | Qué tiene que decir |
|---|---|
| `CONSUMO_DE_ASIENTOS_HABILITADO` | **`true`, obligatorio** (si no se carga, el compose ya pone `true`). En `false`, las entregas, las coberturas y las comisiones quedan sin asiento (condición 19). En producción, ver `RIESGOS-MAIN.md`, sección 13 |
| `CONSUMO_DE_SOCIOS_HABILITADO` | **`true`.** Con E15 `-h18` en el pase, la omisión ya es `true`; con un `false` cargado y los asientos encendidos, `nucleo-financiero` no arranca (condición 30) |
| `CUENTA_LOGICA_*` | No tener valores viejos `9.1.xx`, `9.2.xx` ni `4.1`. Si los hay, borrarlos |
| `APORTAYA_CORS_ORIGENES` | No estar vacía ni ser `*`. Si no, el gateway no arranca |
| `SALDO_MAXIMO_BILLETERA_BOB` y `_USD` | Tener valor. Si no, el servicio de dinero no arranca |
| `GRUPOS_SERVICIO_TELEFONO`, `_CLAVE`, `_TOTP_SEMILLA` | Estar las tres |

## 4. Producción beta

Hoy **no hay un despliegue de producción en el repositorio**: ningún workflow despliega `main`. Esto vale para cuando exista.
Además de todo lo anterior, con claves **propias**, nunca las de TEST:

| Variable | Valor | Si falta o está mal |
|---|---|---|
| `PERFIL_SPRING` | `production` | Con `local` quedan abiertas las simulaciones de pago |
| `DINERO_REAL_HABILITADO` | `false` | El compose ya trae `false` |
| `APORTES_PASARELA_MODO` | `simulada` | Con `real` y el interruptor apagado, no arranca |
| `SOCIOS_RETIROS_HABILITADOS`, `SOCIOS_RETIROS_DICTAMEN_L11` | `false`. La primera, hasta que #1181 esté dentro y probado con dos equipos distintos retirando a la vez | — |
| `ADMISION_HUMANA_OBLIGATORIA` | **`true`** | La omisión del compose es `false`: entraría gente sin revisión |
| `APORTES_WEBHOOK_SECRETO` 🔒 | 32 caracteres o más | aportes no arranca |
| `URL_BACKOFFICE` | La dirección `https://` de producción | Identidad no arranca |
| `PUBLICIDAD_ENTREGA_PEPPER` 🔒 | Propia | **publicidad no arranca** (en TEST sí arrancaba) |
| `CRIBADO_DOBLE_DISPONIBLE` y `CRIBADO_LISTAS_SIMULADAS` | `false` **en producción** (en TEST, las dos en `true`) | Con `true` el servicio no arranca. En `false`, las altas de proveedores quedan frenadas hasta que Cumplimiento elija la fuente real |
| `RETIRO_DESEMBOLSO_MODO` | `proveedor` | Con `prueba`, el servicio de dinero no arranca |
| `SOCIOS_RETIRO_EXIGIR_LIGADO` y el equivalente de personas | `true` | Con `false`, el servicio de dinero no arranca, a propósito |
| `CODIGO_CORREO_FIJO`, `IDENTIDAD_FACTOR_CORREO_OPERADOR` | No cargarlas | Un perfil productivo las ignora |

**Algo impide hoy arrancar el servicio de dinero en producción y no se arregla cargando variables.**
Con #1032, `CUENTAS_LOGICAS_APTO_PRODUCCION` se lee de Coolify y vale `false` si no se carga: producción no arranca hasta que Contabilidad confirme las cuentas. Hasta que entre, está escrita fija en `"false"` en el compose. En TEST no se carga.
`GuardiaDeCuentasLogicas` corta el arranque. Falta la confirmación de Contabilidad **y** un cambio de código.

**Sin proveedor de retiros contratado**, en producción el servicio arranca pero ningún retiro sale: la orden queda
autorizada, con el saldo retenido (`ProveedorDeRetiroNoConfigurado`). `despliegue/TEST.md` todavía dice que no arranca: quedó viejo.

## Decisiones que no son mías

1. `IDENTIDAD_FACTOR_CORREO_OPERADOR`: definido por la orquestadora, `false` desde el principio (25/12; reemplaza lo anterior). Antes del corte se prueba el
   correo y que nadie quede afuera: guía, paso 1-C.
2. `RETIRO_DESEMBOLSO_MODO=prueba` en TEST: simula la salida al banco.

## Condición 30

E15 pasa la omisión a `true` y hace que el servicio de dinero no arranque con el marketplace encendido y esto apagado. Hasta que ese
cambio esté en el pase, hay que cargar la variable a mano.
