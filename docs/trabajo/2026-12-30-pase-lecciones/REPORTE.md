# Reporte — cuatro lecciones del pase a TEST

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pase-lecciones-20261230`, `claude/f1-pase-espera-20261230`
- Peldaño: `TESTED` (dobles y Docker local). Nada se ejercitó en el servidor.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las 8 mezclas de `ENTREGA_AUTOMATICA` × `ACH_SIMULADO` × `PROVEEDOR` arrancan. El banco simulado exige el proveedor y lo avisa en el registro; sin banco, la entrega automática no tiene proveedor y el turno espera (`ESPERA_PROVEEDOR`) sin emitir orden | pruebas de `entregas` | antes 4 de 8 en rojo; después 0 fallas ([entregas.txt](evidencia/entregas.txt)) |
| H1.S1.M2 | `alarmas` y Grafana toman sus archivos de `aportaya/esquema:test`; `grafana-archivos` los copia a volúmenes y termina | Docker local | Grafana 13.3.1 mostró tableros y fuente ([montajes.txt](evidencia/montajes.txt)) |
| H1.S1.M3 | `scripts/verificar_montajes.py` en CI | `--self-test` | falla con los 4 montajes de antes; pasa ahora |
| H1.S1.M4 | El guion espera el estado final de lo encolado (tope 1800 s) antes de «listo en»; el pase lee esa línea para su SEGUIR | dobles | [espera.txt](evidencia/espera.txt) |
| H1.S1.M5 | `alarmas` espera a que `esquema` termine (deadlock en TEST entre su consulta y `columnas_agregadas.sql`, según el registro de la base que leyó quien coordina). Una prueba lo exige a todo servicio que entra a la base | `test_generar_compose.py` | falla con el compose anterior (`alarmas`); 29 pruebas OK ([esquema.txt](evidencia/esquema.txt)) |
| H1.S1.M6 | `timeout -k 10 60` (137 cuenta como 124) en cada `docker` de la espera y en las lecturas del CORS y de las cuentas de servicio; vencido es FALLA, sin reintento | dobles | [ajustes-espera.txt](evidencia/ajustes-espera.txt) |
| H1.S1.M7 | `disparar-despliegue.sh` versionado: falla si las encoladas no son todas las `aportaya%`. Tras `finished`, los contenedores tienen que quedar sanos dentro del mismo tope | dobles; `probar_reconstruir.sh` | 0 fallos |

## A medias
ninguna

## Pendiente
ninguna dentro del alcance. **Paso manual de quien opera:** instalar en el host `despliegue/host/reconstruir-si-cambio.sh`
(`install -m 700 … /opt/aportaya/bin/`) y `disparar-despliegue.sh`, **después de compararlo con el del host**. Sin eso no rige la espera, y un cambio posterior solo en `despliegue/alertas/` o en
`despliegue/observabilidad/grafana/` no reconstruye la imagen.

## Evidencia
[entregas.txt](evidencia/entregas.txt) · [montajes.txt](evidencia/montajes.txt) · [espera.txt](evidencia/espera.txt)

## No cubierto
- Un despliegue real de Coolify: la cola, `service_completed_successfully` y los nombres de volumen se probaron con dobles o en Docker local.
- `disparar-despliegue.sh` se escribió sin leer el del host. La etiqueta (`coolify.applicationUuid`, no `applicationId`) y la firma de `queue_application_deployment` las comprobó quien coordina en el servidor (Coolify 4.7.13); `e2fc0096f8` usaba la etiqueta equivocada.
- El versionado muestra todas las líneas, no solo las dos últimas.
- `volver-a.sh` sigue pidiendo verificar en Coolify.

## Desvíos del plan
- El `PLAN.md` se escribió después del código, contra la regla 20.
- El contenedor, los volúmenes y la imagen de prueba creados en la Mac se borraron con permiso de quien coordina.

## Qué más puede chocar con el esquema, y propuesta (sin aplicar)
- Contenedores viejos: el código de Coolify v4 (rama `v4.x`, `deploy_docker_compose_buildpack` → `stop_running_container(force: true)`) los quita antes del `up -d`. No se confirmó la versión del servidor.
- Contenedores nuevos: solo `alarmas` entraba a la base sin esperar. Prometheus, Grafana y el colector no consultan PostgreSQL; no hay exportador de base en el compose.
- **`vigia.sh` (en el host) sigue vivo** y consulta las tablas de outbox. Si una sola consulta toma varias tablas en otro orden que `aplicar.sql`, podría trabarse igual. No está demostrado.
- Propuesta: en `aplicar-esquema.sh`, repetir hasta 3 veces la transacción de `aplicar.sql` solo ante deadlock (`40P01`) o `lock_timeout` (`55P03`), con `lock_timeout` de unos 10 s. Es una sola transacción, así que repetirla no deja nada a medias. `lock_timeout` solo, sin reintento, no sirve: cambia un deadlock por otra falla.

## Riesgos residuales
- Si cambian solo las fuentes de Grafana, Grafana las lee recién al recrearse o reiniciarse; los tableros se releen solos.
- Coolify puede mostrar la aplicación como degradada por un contenedor que termina (`grafana-archivos`), como con `esquema`.
- Cuando exista un adaptador real de desembolso, la condición de `ProveedorDeLasOrdenesConfigurado` debe cambiar: hoy exige el banco simulado.
- Las órdenes emitidas antes y todavía sin respuesta no cambian: se contestan cuando banco y proveedor estén encendidos.
- `despliegue/coolify/grafana.yml` tiene los mismos montajes relativos; se arregla antes de publicarlo.
- Una aplicación ya encolada con el mismo commit responde `skipped` y cuenta como FALLA.
- Un contenedor `unhealthy` al vencer el tope es FALLA aunque se recupere después.
- Una entrada vieja trabada en la cola de Coolify hace vencer la espera.

## Decisiones y ambigüedades
- Tope de 1800 s: SINTÉTICO, a confirmar por quien opera (`APORTAYA_TOPE_DESPLIEGUE`).
- Los dos archivos sueltos de métricas (`otel-collector.coolify.yml`, `prometheus.yml`) siguen montados y admitidos por nombre: no estaban entre los que fallaron.
