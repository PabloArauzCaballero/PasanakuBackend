# Producción = beta cerrada con pagos simulados — lista de verificación de despliegue

Decisión D30 (Pablo, 2026-12-09): «producción» es una **beta cerrada con pagos simulados**: entorno desplegado y
endurecido, usuarios invitados, y un interruptor de servidor que impide dinero real. No contiene secretos: los valores
secretos se cargan en el gestor de secretos del despliegue, nunca en este archivo ni en el repositorio.

## A. Antes de desplegar (lo hace quien despliega)

| # | Verificación | Cómo se comprueba |
|---|---|---|
| 1 | `DINERO_REAL_HABILITADO=false` declarado en el entorno de `aportes` | `docker compose config \| grep DINERO_REAL_HABILITADO` muestra `"false"`. Sin la variable el servicio **no arranca** (`aportaya.dinero-real.habilitado`, regla 90.3.4). |
| 2 | `APORTES_PASARELA_MODO=simulada` | Con `real` y el interruptor apagado el arranque falla con `AP-CU99-07`. |
| 3 | Perfil de producción (`PERFIL_SPRING=production`) | Sin perfil local/test los endpoints de simulación de pago no existen. |
| 4 | `SOCIOS_RETIROS_HABILITADOS=false` y `SOCIOS_RETIROS_DICTAMEN_L11=false` | Guardia `GuardiaDeRetirosDeSocio`. |
| 4b | Al encender los retiros de negocio: `SOCIOS_RETIROS_DESPACHO_DESDE` con la fecha y hora **del encendido**, no una anterior | Lo pedido antes espera dos firmas de Tesorería. Una fecha vieja lo manda sin firmas. Al arrancar, `nucleo-financiero` escribe «despacho encendido» con cuántos esperan y cuántos salen solos: el segundo tiene que ser 0. |
| 5 | `APORTES_WEBHOOK_SECRETO` cargado desde el gestor (≥ 32 caracteres) | El servicio no arranca sin él. |
| 6 | Límites del piloto vigentes: 10 grupos vivos, 100 personas (`PILOTO_MAX_GRUPOS`, `PILOTO_MAX_PERSONAS`) | Rechazo `AP-CU20-09` y `AP-CU01-14` (ver `docs/trabajo/2026-12-09-dec2-produccion-beta/evidencia/`). |
| 7 | Backup verificado de la base antes de cualquier migración | `docs/operacion/backup-recovery.md`. |
| 8 | Usuarios solo por invitación | Admisión humana obligatoria (`ADMISION_HUMANA_OBLIGATORIA=true`). |
| 9 | Registro contable encendido: `CONSUMO_DE_ASIENTOS_HABILITADO=true` y `CONSUMO_DE_APORTES_HABILITADO=true` (omisión del compose) | Con cualquiera de los dos apagado, `nucleo-financiero` **no arranca**. No se apaga para destrabar un arranque: la plata se movería sin asentarse. |
| 10 | `CUENTAS_LOGICAS_APTO_PRODUCCION=true`, solo **después** de que Contabilidad confirme por escrito los códigos `CUENTA_LOGICA_*` | Por omisión es `false` y `nucleo-financiero` **no arranca** en producción. Quien lo pone en `true` archiva esa confirmación. |

### A.1 Variables del carril L4 (2026-12-12): correo, backoffice y métricas

Mismo detalle que `despliegue/TEST.md` («Correo real, URL del backoffice y métricas»). En producción beta:

| Variable | Valor en producción beta | ¿Secreta? | Sin ella / mal cargada |
| --- | --- | --- | --- |
| `URL_BACKOFFICE` | la URL pública **https** del backoffice de producción | no | **identidad no arranca** (vacía, no http(s) o `localhost`) |
| `NOTIFICACIONES_CORREO_PROVEEDOR` | `gmail_api` cuando la cuenta de Gmail de producción esté lista; mientras tanto `simulado` | no | valor desconocido → notificaciones no arranca |
| `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`, `GMAIL_REFRESH_TOKEN` | cliente OAuth y refresh token de la cuenta de **producción** (alcance `gmail.send`), del gestor de secretos; **no** los de TEST | **sí** | con `gmail_api`, notificaciones no arranca |
| `GMAIL_FROM_EMAIL` | la dirección remitente de producción (la dueña del refresh token) | no | con `gmail_api`, notificaciones no arranca |
| `NOTIFICACIONES_DESPACHO_HABILITADO` | `true` (omisión del compose) | no | `false` → no sale ningún mensaje |
| `NOTIFICACIONES_CAMPANAS_HABILITADO` | `false` (omisión del compose) | no | `true` → salen los avisos comerciales aprobados (ADR-086) |
| `PUBLICIDAD_PUBLICOS_POR_COMPRAS` | `false` (omisión del compose) | no | `true` → se puede elegir el público de un anuncio por historial de compras. Lo confirma Legal (ADR-087) |
| `PROMETHEUS_URL` | `http://prometheus:9090` (omisión del compose) | no | indicadores de operación «fuente no disponible» |
| `METRICAS_OTLP_HABILITADAS` | `true` (omisión del compose) | no | Prometheus vacío |

Comprobación después del despliegue: `docker compose config | grep -E 'URL_BACKOFFICE|NOTIFICACIONES_|METRICAS_OTLP'`
muestra los valores esperados; `notificaciones`, `identidad`, `otel-collector` y `prometheus` en ejecución; y un aviso
por CORREO de prueba a una cuenta del equipo termina `ENVIADO` (ver TEST.md, paso 2). Riesgo declarado: Gmail no
deduplica (un `TIEMPO_AGOTADO` puede producir un correo repetido) y tiene tope diario de envíos por cuenta.

### A.2 Variables del carril E6 (2026-12-25): tableros y alarmas

Las mismas de `despliegue/TEST.md` («Tableros y alarmas»), con claves propias de producción: `GRAFANA_ADMIN_PASSWORD`,
`TABLEROS_URL`, `ALARMAS_BD_CLAVE` y las tres `ALARMAS_SERVICIO_*`. El guion de cuentas de servicio es solo de TEST: en
producción la cuenta con rol `SERVICIO_ALARMAS` se da de alta desde el panel «Cuentas de servicio». Los umbrales de
`despliegue/alertas/reglas.yml` son provisorios: hasta que Operaciones y Tesorería los fijen, un aviso orienta y no reemplaza la guardia.

## B. Después de desplegar

1. Arranque de `aportes` sano (`/actuator/health`) y, en el log, ninguna línea con la propiedad `dinero-real` en error.
2. Intento de crear el grupo número 11 → 422 `AP-CU20-09`.
3. Ninguna pantalla promete que un pago «se acreditó» sin evento de la pasarela simulada (regla 91.3).

## C. Qué falta para encender dinero real (NO es del código: es de Pablo)

El interruptor no se pone en `true` hasta que **todas** estas filas tengan responsable, fecha y evidencia archivada.
Detalle de cada una en `docs/trabajo/2026-10-08-endurecimiento-integral/PLAN.md` (H15) y
`docs/trabajo/2026-11-21-plan-correcciones/`.

| # | Condición | Fila del plan | Quién | Estado |
|---|---|---|---|---|
| 1 | Dictamen jurídico por operación y licencias | H15.S1.M1 · `PREGUNTAS-LEGALES.md` | Asesor jurídico (a designar por Pablo) | BLOQUEADO |
| 2 | Proveedores contratados (custodia, liquidación, QR interoperable) | H15.S1.M2 · `PLAN-PROVEEDORES.md` | Pablo | BLOQUEADO |
| 3 | Capital y caja que respaldan la cobertura | H15.S1.M3 | Pablo / Dirección | BLOQUEADO |
| 4 | Matriz fiscal aprobada | H15.S1.M4 | Responsable fiscal (a designar) | BLOQUEADO |
| 5 | Adaptador real de pasarela + sandbox oficial del proveedor | H15.S1.M5 · `docs/operacion/pasarela-real-como-enchufar.md` | Proveedor + equipo | BLOQUEADO (no existe adaptador) |
| 6 | Parámetros financieros firmados | plan-correcciones H3.S8.M6 · `evidencia/parametros-provisionales.md` | Pablo; Cumplimiento confirma | A MEDIAS |
| 7 | Opinión de Cumplimiento | — | Cumplimiento | Pendiente |
| 8 | Dictamen L-11 (retiros del socio) | `PREGUNTAS-LEGALES.md` | Asesor jurídico | Pendiente |

Encender = (a) las 8 filas cerradas, (b) adaptador real que llame a `InterruptorDeDineroReal.exigirHabilitado(...)`,
(c) `DINERO_REAL_HABILITADO=true` + `APORTES_PASARELA_MODO=real` en el mismo despliegue, (d) revisión de seguridad 90.5.
