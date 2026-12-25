# Guía del pase de `dev` a `test`

Para quien tenga acceso al VPS y a Coolify. Nada de esto se ejecutó contra el servidor: se ensayó en
Docker local (ver [REPORTE.md](./REPORTE.md)). Los guiones del host que no están en el repositorio
(`construir.sh`, `generar-clientes.sh`, `construir-movil-web.sh`, `disparar-despliegue.sh`) no se leyeron.

## Lo que hay que saber antes

1. **Hoy TEST ya tiene una incompatibilidad** si es cierto que corren contenedores de `63f1ed691`
   sobre el esquema de `5b391ffd8`: iniciar un grupo, enrolar TOTP y emitir una invitación responden
   500 (`evidencia/h1-ejercicio.txt`). La salud de los servicios sigue en verde.
2. **El pase repite esa ventana.** `reconstruir-si-cambio.sh` aplica el esquema nuevo sobre la base
   viva **antes** de construir los servicios. Desde ahí hasta el despliegue, los contenedores viejos
   siguen rotos en esas tres operaciones. Si una construcción falla, quedan así.
3. El pase borra `grupos.periodo.monto_recaudado` (con sus valores) y reparte `webhook_pasarela` en
   particiones; la tabla vieja queda como `aportes.webhook_pasarela_previa`.
4. **Volver atrás el código no alcanza.** Con el esquema nuevo, el código viejo no inicia grupos.
   Volver atrás es restaurar el respaldo **y** el código.

## 0. Condiciones para empezar

- [ ] El arreglo de hilos de Kafka (N1, `claude/n1-hilos-kafka-20261224`) está fusionado en `dev`.
- [ ] La rama del pase se actualizó con ese `dev` y su CI está en verde.
- [ ] Hay una ventana avisada: TEST va a estar sin servicio.

## 1. Variables en Coolify (aplicación `aportaya-api`)

| Variable | Qué hacer | Si falta o está mal |
|---|---|---|
| `URL_BACKOFFICE` | **Cargar** `https://backoffice.aportaya.161.97.85.216.sslip.io` (no es secreto). Única obligatoria nueva | `identidad` no arranca y con ella no hay ingreso |
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `true` si el operador de TEST debe seguir entrando con código por correo (D39, `despliegue/TEST.md`) | el operador necesita TOTP |
| `CUENTA_LOGICA_*` | **Mirar** si Coolify guardó valores viejos `9.1.xx`, `9.2.xx` o `4.1`. Si están, borrarlos para que rija la omisión del compose | los asientos van a cuentas retiradas. No verificable desde el repo |
| `METRICAS_OTLP_HABILITADAS` | Si está guardada como `false`, borrarla | sin métricas |
| `NOTIFICACIONES_CORREO_PROVEEDOR` | No cargar: la omisión es `simulado` | con `gmail_api` y `GMAIL_*` incompletas `notificaciones` no arranca |
| `APORTAYA_CORS_ORIGENES` | Ya debe estar cargada y no vacía | el guion no despliega |

El resto de las nuevas tiene omisión y en TEST no se carga: `APORTES_SERVICIO_*`, `ENTREGAS_*`
(desembolso apagado), `IDENTIDAD_PISO_RESPUESTA_MS`, `IDENTIDAD_TOPE_AVISOS_ALTA_AJENA`,
`PROMETHEUS_URL`, `NOTIFICACIONES_DESPACHO_HABILITADO`. Lista completa: `evidencia/h3-variables.txt`.

## 2. Comprobación previa de datos (solo lectura)

Las dos cuentas tienen que dar `0`. Con una fila `DIARIO_COMPUESTO` el trabajo de esquema **falla
sin cambiar nada** (`evidencia/h2-8-datos-que-rompen.txt`).

```sql
SELECT count(*) FILTER (WHERE tipo_recargo = 'DIARIO_COMPUESTO')                  AS diario_compuesto,
       count(*) FILTER (WHERE tipo_recargo = 'PORCENTUAL' AND valor_recargo > 3)  AS sobre_el_tope
  FROM aportes.politica_mora;
SELECT to_regclass('aportes.webhook_pasarela_previa');   -- tiene que venir vacío
```

Si no dan cero, **parar**: corregir esas políticas es una decisión de negocio.

## 3. Respaldo, probado antes de seguir

```bash
systemctl stop aportaya-autodespliegue.timer          # nada arranca solo mientras tanto
cd /opt/aportaya && mkdir -p respaldos && D=respaldos/antes-del-pase-$(date -u +%Y%m%dT%H%M%SZ).dump
# <pg> = contenedor de PostgreSQL de /opt/aportaya; las credenciales, las del trabajo de esquema
docker exec <pg> pg_dump -U <admin> -Fc pasanaku > "$D" && chmod 600 "$D"
docker exec <pg> createdb -U <admin> -T template0 ensayo_restauracion
docker exec -i <pg> pg_restore -U <admin> -d ensayo_restauracion --exit-on-error < "$D"
docker exec <pg> psql -U <admin> -d ensayo_restauracion -tAc "select count(*) from identidad.usuario"
docker exec <pg> dropdb -U <admin> ensayo_restauracion
```

El respaldo que hace el propio guion **no frena el despliegue si falla**: no confiar en él.
El respaldo contiene datos personales: no sacarlo del servidor.

## 4. Orden del pase

1. Comprobar que no quede Gradle corriendo (el intento anterior falló por un bloqueo):
   `pgrep -af 'GradleDaemon|gradlew'` no debe devolver nada. `df -h` con al menos 40 GB libres.
2. Comparar el guion instalado con el del repo (`despliegue/host/README.md`).
3. Cerrar la entrada para que nadie reciba errores: `docker stop $(docker ps -qf name=^gateway-)`.
   **No** detener la aplicación desde Coolify: el guion necesita el contenedor `esquema-*` para tomar
   las credenciales. El despliegue vuelve a crear el gateway.
4. Fusionar el PR de la rama del pase en `test`. Cerrar #961 y #940 sin fusionar (absorbidos,
   `evidencia/h4-prs.txt`).
5. Correr a mano y mirar el registro:
   ```bash
   /opt/aportaya/bin/reconstruir-si-cambio.sh; tail -f /opt/aportaya/logs/autodespliegue.log
   ```
   Se reconstruyen los 17 servicios, el esquema, kong y los fronts. Coolify además baja
   `otel/opentelemetry-collector-contrib:0.115.1` y `prom/prometheus:v3.1.0`.
6. Si dice `SIN DESPLEGAR`: el sha queda marcado y **no se reintenta solo**. Arreglada la causa,
   `rm /opt/aportaya/ultimo-fallido` y volver a correr. La base ya tiene el esquema nuevo.
7. `systemctl start aportaya-autodespliegue.timer`.

La salida esperada del trabajo de esquema está en `evidencia/h2-3-esquema-dev.txt`: termina en
`esquema: listo`. Aplicarlo dos veces no cambia nada.

## 5. Comprobaciones por fuera

```bash
B=aportaya.161.97.85.216.sslip.io
curl -s -o /dev/null -w '%{http_code}\n' https://$B/                       # 200
curl -s -o /dev/null -w '%{http_code}\n' https://backoffice.$B/            # 200
curl -s -o /dev/null -w '%{http_code}\n' https://app.$B/                   # 200
curl -s -o /dev/null -w '%{http_code}\n' https://api.$B/api/v1/version     # 200
curl -s -o /dev/null -w '%{http_code}\n' https://api.$B/api/v1/sesion/factores/totp -X POST   # 401
```

En el VPS: `docker ps --format '{{.Names}} {{.Status}}'` — los 17 servicios, `gateway`,
`prometheus` y los fronts `healthy`; `otel-collector` arriba (no tiene healthcheck).

Con las cuentas sintéticas `SINT-E2E-*` (`despliegue/TEST.md`), porque la salud en verde no prueba
nada de esto: ingresar; crear e **iniciar un grupo**; **enrolar un segundo factor** y abrir un
desafío de retiro con una cuenta de participante; **emitir una invitación**. Ninguna puede dar 500.

## 6. Vuelta atrás

Se pierde lo escrito desde el respaldo.

```bash
systemctl stop aportaya-autodespliegue.timer
docker stop $(docker ps -q --filter name='^(gateway|aportes|auditoria|conversaciones|cumplimiento|entregas|erp|garantia|grupos|identidad|inversiones|kyc|notificaciones|nucleo-financiero|organizador|publicidad|tarifas|transparencia)-')
docker exec <pg> createdb -U <admin> -T template0 pasanaku_vuelta
docker exec -i <pg> pg_restore -U <admin> -d pasanaku_vuelta --exit-on-error < "$D"
docker exec <pg> psql -U <admin> -d postgres -c "ALTER DATABASE pasanaku RENAME TO pasanaku_pase" \
                                             -c "ALTER DATABASE pasanaku_vuelta RENAME TO pasanaku"
```

Si `RENAME` dice que la base está en uso, pausar PgBouncer y reintentar. Después: revertir en `test`
la fusión (`git revert -m 1 <merge>`), para lo que el guion reconstruye el código anterior y vuelve a
aplicar el esquema anterior sobre la base restaurada; `rm -f /opt/aportaya/ultimo-fallido`; arrancar
el temporizador. `pasanaku_pase` se conserva hasta decidir qué datos nuevos recuperar.

Ensayado: respaldo, pase, restauración y cambio de nombre dejan las 489 tablas con el mismo conteo y
contenido (`evidencia/h6-vuelta-atras.txt`). No ensayado: con PgBouncer y los servicios conectados.
