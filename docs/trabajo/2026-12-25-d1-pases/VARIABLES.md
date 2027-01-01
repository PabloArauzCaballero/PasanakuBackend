# Variables que cambian con los pases

> **Tercer pase (2027-01): no trae variables nuevas.** `APORTAYA_RETENCION_VENCIMIENTO_CRON` ya no se carga (quedó encendida la tarea en el segundo pase).

## Qué cargar para este pase

**Es la única lista.** En Coolify → aplicación `aportaya-api` → *Environment Variables*, **después** de `pase.sh cuentas` y sin redesplegar. Lo que lleva 🔒 no se pega en ningún chat; si hay que inventarlo, `openssl rand -hex 32`. **Si una con 🔒 ya tiene valor, no cambiarla.**

| Variable | Valor |
|---|---|
| `<SERVICIO>_SERVICIO_TELEFONO`, `_CLAVE` 🔒 y `_TOTP_SEMILLA` 🔒 (39) | Las tres de cada archivo de `/opt/aportaya/secretos/`: `aportes`, `cumplimiento`, `entregas`, `erp`, `garantia`, `grupos`, `inversiones`, `kyc`, `nucleo-financiero`, `publicidad`, `transparencia`, `notificaciones` y `alarmas`. El de `organizador` no se carga. **Sin las 39, el despliegue no empieza** |
| `KYC_ARCHIVOS_USUARIO` y `_CLAVE` 🔒, `IDENTIDAD_ARCHIVOS_…`, `CONVERSACIONES_ARCHIVOS_…` y `PUBLICIDAD_ARCHIVOS_…` (8) | Las de `/opt/aportaya/secretos/almacen-test.env`, que deja `pase.sh cuentas`. **Sin las ocho, el despliegue no empieza.** `ARCHIVOS_USUARIO` y `ARCHIVOS_CLAVE` se dejan como están |
| `URL_COMPROBAR_EXTRACTO` (puede quedar vacía; si se carga, **tiene que empezar con `https://`** o `nucleo-financiero` no arranca) | `https://aportaya.161.97.85.216.sslip.io/comprobar-extracto` |
| `URL_BACKOFFICE` | `https://backoffice.aportaya.161.97.85.216.sslip.io` |
| `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` | `true` |
| `CONSUMO_DE_ASIENTOS_HABILITADO` y `CONSUMO_DE_SOCIOS_HABILITADO` | `true` |
| `APORTAYA_RETENCION_VENCIMIENTO_CRON` | `-` (un guion). Se borra después de `comprobar` |
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `true`: decisión D39 del dueño, solo TEST |
| `RETIRO_DESEMBOLSO_MODO` | `prueba` |
| `SOCIOS_KYB_NIVEL_KYC_MINIMO` | Ya no se lee: borrarla |
| `ERP_ARCHIVOS_USUARIO` y `ERP_ARCHIVOS_CLAVE` 🔒 | Las de `almacen-test.env` (son diez con las otras ocho) |
| `DOCUMENTO_HUELLA_CLAVE` 🔒, `CRIBADO_HUELLA_CLAVE` 🔒 y `ERP_LLAVE_CIFRADO_CUENTAS` 🔒 | Al azar, una distinta para cada una. La última no se cambia nunca más |
| `CUENTA_LOGICA_BANCO_PROPIO_BOB` | `1.1.04` |
| `NOTIFICATION_EMAIL_PROVIDER` y `NOTIFICACIONES_CORREO_PROVEEDOR` | `gmail_api` en las dos |
| `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET` 🔒, `GMAIL_REFRESH_TOKEN` 🔒 y `GMAIL_FROM_EMAIL` | Las de la cuenta de correo de la empresa. Si ya están cargadas, no tocarlas. Si falta alguna, se le pide a quien administra esa cuenta; no se inventan. `pase.sh correo` prueba que sirvan |
| `CONTACTO_LLAVES` 🔒 y `CONTACTO_LLAVE_VIGENTE` | `1:` y al azar; `1` |
| `INVITACIONES_CLAVE` 🔒, `SOCIOS_CUENTAS_PIMIENTA` 🔒 y `PUBLICIDAD_ENTREGA_PEPPER` 🔒 | Al azar, una distinta para cada una |
| `ALARMAS_BD_CLAVE` 🔒 y `GRAFANA_ADMIN_PASSWORD` 🔒 | Al azar, una distinta para cada una |
| `CRIBADO_LISTAS_SIMULADAS` | `true`, solo en TEST. El código la trae en `false`, y sin ella ningún alta de negocio termina |
| `CRIBADO_DOBLE_DISPONIBLE` | `true`, solo en TEST. En `false`, la fuente de listas aparece caída |

**No tocar:** `SEGURIDAD_PIMIENTA`, `MFA_LLAVES`, `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` y las demás `CRIBADO_*`: solo se cargan las dos de la tabla.

**Apagados: no se cargan, y si están en `true` se ponen en `false`:** `PAGO_AUTOMATICO_HABILITADO`, `SOCIOS_RETIROS_HABILITADOS`, `COMPLETAR_BILLETERAS_HABILITADO`, `ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO`, `CUOTA_POR_QR_HABILITADO`, `SOCIOS_DEVOLUCION_UNICA_HABILITADA`, `SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA`. **No se cargan:** `CUOTA_POR_QR_VIGENCIA`, `RECARGA_AVISOS_PROVEEDOR`, `RECARGA_AVISOS_SECRETO`, `SOCIOS_RETIROS_DESPACHO_DESDE`, `GRUPOS_REPARTO_REEMITIR_DESDE` y `QR_COMISION_EN_EL_LOCAL`.

**Si están cargadas, borrarlas:** `MODELO_A_HABILITADO` en `true` (con ella `garantia` no arranca), `CUOTA_EXIGIR_SEGUNDO_FACTOR`, `PUBLICIDAD_PUBLICOS_POR_COMPRAS`, `REEMPLAZO_Y_DISOLUCION_HABILITADO`, `TRASPASO_DE_CUPO_HABILITADO`, `EXIGIR_CUENTA_DE_SERVICIO`, `ALARMAS_VIGIA_HABILITADO`, `CONTACTO_EN_GRUPO_HABILITADO`, `NOTIFICACIONES_CORREO_TOPE_DIARIO`, `NOTIFICACIONES_CORREO_RESERVADO`, `NOTIFICACIONES_CORREO_ALARMAS` y las `IDENTIDAD_CORREO_*`.

`pase.sh preparar` revisa esta lista y nombra lo que falte o sobre. No comprueba que las claves sean las correctas ni su largo, salvo el de `PUBLICIDAD_ENTREGA_PEPPER`.

Para saber qué cambió en el compose: `python3 ensayo/variables.py 2cb096d08 <código del pase>`. El detalle de las guías anteriores quedó en la historia del repositorio (`9d0b6cf4c`).
