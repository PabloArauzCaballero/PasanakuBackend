# Qué cambia para desplegar todo junto

Compara `2dbb9fbc1` (el pase del #1203) con `2dd060be4` (#1205, que contiene `dev` ace97e8dc). Son 149 commits y 1008 archivos. Leído en el código; lo ensayado dice «ensayado».

**Resumen:** el código nuevo no pide cargar ninguna variable más que el paso 1. Lo pendiente está en [VARIABLES.md](./VARIABLES.md#qué-cargar-para-este-pase). Se suman 2 canales, un cambio de base que corre solo y una red de Docker que se crea sola.

| Qué | Cambia | Qué hacer |
|---|---|---|
| **Variables** | 1 nueva: `PUBLICIDAD_PUBLICOS_POR_COMPRAS`. Ninguna se quita | **No cargarla.** Vale `false` y espera a Legal (ADR-087) |
| **Interruptores** | Con `MODELO_A_HABILITADO=true`, `garantia` ya no arranca | Tiene que estar vacío o en `false`. Lo mira el paso 3 |
| **Canales de Kafka** | 2 nuevos: `aportaya.publicidad.campana_pausada` y `…campana_reanudada`. Total esperado 502; contra TEST faltan 94 | Los crea la misma función del paso 3-C, con el código final |
| **Esquema** | Ver abajo | Corre solo. Ensayado dos veces |
| **Semillas** | 5 públicos de anuncios y el aviso `AVISO_COMERCIAL` | Corre solo |
| **Cuentas de servicio** | Las variables de las 13 cuentas tienen que estar en Coolify **antes de desplegar**, incluidas `NOTIFICACIONES_SERVICIO_*` y `ALARMAS_SERVICIO_*`: sin ellas, el guion del servidor se niega a desplegar | La etapa `cuentas` deja listos los archivos en la preparación; las cuentas de esos dos se crean después, con esos mismos valores |
| **Roles y permisos** | Las semillas de permisos no cambian. El aviso de ticket vencido llega a quien tenga `TICKET_ATENDER` | Nada |
| **Entrada (Kong)** | Rutas nuevas `/api/v1/bandeja` y `/api/v1/anuncios`, con sesión | Se despliega junto con lo demás |
| **Orden de servicios** | Sin cambios: el esquema primero y todos los servicios juntos | No desplegar servicios sueltos |
| **Imágenes** | Ningún `Dockerfile` ni dependencia cambia | Nada |
| **Compose** | Red nueva `aportaya-metricas`, que se crea sola. Prometheus se recrea para sumarse | Nada |
| **Grafana** | Archivo aparte, `despliegue/coolify/grafana.yml` | **No publicarlo** en este pase |
| **Tareas programadas** | Ninguna nueva. Los guiones de `despliegue/host` son iguales | Nada |
| **App** | La versión de contrato sigue en `3`. La app nueva usa las dos rutas nuevas | Publicarla antes de desplegar, como antes |

Contratos: publicidad 5.1.0 → 5.4.0, notificaciones 1.5.1 → 1.7.1. Identidad y grupos no cambian.

## La base

- `campana_publicitaria`: quién la creó y quién la pausó. Desde el pase **otra persona tiene que aprobar una campaña**. Las que ya están activas siguen. Una vieja en borrador, sin autor registrado, no se puede activar: se duplica.
- `pieza_creativa`: quién la subió; esa persona no la puede moderar.
- `conjunto_anuncios`: tope por persona y por día, mayor que cero.
- `representante_socio_comercial`: cuándo se le quitó el acceso.
- `presupuesto_consumido` y `saldo_consumido_mes` guardan cuatro decimales.
- **Entregas ya pagadas (304):** completa fecha y monto de las que quedaron vacías.

## Qué filas toca la 304

| Situación | Qué pasa |
|---|---|
| Entregada o confirmada, sin fecha y con monto 0, con un pago confirmado en la misma moneda | **Se completan** la fecha y el monto, copiados del pago |
| Ya tiene la fecha, el monto o los dos | No se toca |
| Entregada sin orden de pago, con la orden rechazada o en otra moneda | No se toca. Se avisa cuántas son |
| El proveedor pagó, pero la entrega dice otro estado | No se toca. Se avisa: la mira una persona |

No crea ni cambia asientos, billeteras ni órdenes. Ensayado con 11 casos inventados: 2 completados, 9 iguales; la segunda pasada no cambió nada ([evidencia](../2026-12-26-s2-guia-pase-completo/evidencia/condicion-304.txt)). Antes del pase se cuentan con [`entregas-pagadas-sin-datos.sql`](./consultas/entregas-pagadas-sin-datos.sql).

## Ensayo de datos

Con datos sintéticos, en PostgreSQL 16 ([evidencia](../2026-12-26-s2-guia-pase-completo/evidencia/ensayo-de-datos.txt)):

| | Desde `test` 2cb096d08 | Desde 2dbb9fbc1 |
|---|---|---|
| Tablas y filas antes | 537 y 2358 | 577 y 2638 |
| Tablas que pierden filas | 0 | 0 |
| Columnas borradas | 0 | 0 |
| Tablas que ganan filas (catálogos) | 10 | 2 |
| Tablas que cambian de contenido | 1 (`auditoria.definicion_reporte`) | 0 |
| Segunda pasada | 0 cambios | 0 cambios |
| Diferencia con una base nueva | 0 de 13195 objetos | 0 |
| Debe y haber | 17000.00 y 17000.00; 0 descuadrados | igual |
| Volver atrás con el respaldo | 0 diferencias | 0 diferencias |

## Lo que sigue sin entrar

La cuota con código (#1197), la 127 (permiso y peso antes de leer un archivo) y corregir una cuenta de cobro rechazada.
