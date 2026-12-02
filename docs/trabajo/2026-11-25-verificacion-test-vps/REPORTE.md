# Reporte — TEST tras las promociones a `test` (respuesta a los pedidos 1 y 2)

> **AVANCE: 9 / 10 — 90 %.**
>
> **TEST está desplegado en `f0cb297` y los servicios aparecen sanos** (corte: 2026-11-26 11:25, hora del VPS).
> Quedan dos cosas sin demostrar: el componente `revocacion` y los logs ERROR/WARN (ver defecto D1).

- Plan: PLAN.md · Rama desplegada: `test` en `f0cb297` · Peldaño: salud y esquema observados en TEST; ningún flujo de usuario probado.
- Reemplaza al corte del 25-11 23:14 (copia en evidencia/REPORTE-corte-2314.md).

## Resultado por paso (pedido 2)
| Paso | Resultado |
|---|---|
| 1. Podar caché de build | **PASS**: `docker builder prune -f` liberó 40,61 GB (81 % → 70 %), sin build en curso |
| 2a. Esquema y semillas | **PASS** en presencia, conteos y marca; deriva e idempotencia de semillas no verificadas |
| 2b. Contenedores | **PASS**: 16 servicios sanos sin reinicios, job `esquema` con salida 0, 3 fronts sanos |
| 2c. Readiness de identidad | **BLOQUEADO** para `revocacion`: readiness da UP, pero no muestra ni permite consultar ese componente |
| 2d. Dominios | aportaya 200 · backoffice 200 · app 200 · api raíz 404; `api/actuator/health` 200 y `/readiness` 200 |
| 2e. Logs ERROR/WARN | **BLOQUEADO** por D1: lo visible no tiene ERROR, pero no se ve todo |
| 3. Pasarela | Sin cambios: secreto aleatorio, pasarela simulada (el log de aportes dice `PASARELA SIMULADA activa`) |

Paso 5 del pedido 1 (login de operador con TOTP, dispositivo real, keystore): lo hace Pablo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| M0 | Foto inicial | systemctl, docker ps, df | Registrada |
| M1 | Kafka y temas | `crear-topicos.sh`, `kafka-configs --describe` | 295 temas `aportaya.*`; revocación `compact,delete`, retención 3600000 ms (re-verificado tras recrear Kafka) |
| M2 | Autodespliegue | log y cola de Coolify | `10:58:27 listo en f0cb297`; api, web, backoffice y movil `finished` |
| M3 | Esquema y semillas | psql de solo lectura | `esquema: 463 tablas ... listo`, `svc_*` 15 de 15 |
| M5 | Respaldos | `pg_dump -Fc` | `pre-531-20261125-2114.dump` y `pre-f0cb297-20261126-1018.dump` (el segundo se puede listar; restauración no probada) |
| M6 | Dos secretos (los corrió Pablo) | script de secretos | Definidos, largo 64 |
| M7 | Arreglo del esquema | PR #535 y #536 | Aplicado en TEST |
| M8 | Disco recuperado | prune (ver E6) | 100 % → 72 % al cierre, 84 GB libres |
| M9 | Job `esquema` recreado | `docker compose create esquema` | El autodespliegue volvió a aplicar el esquema |

## A medias
### M4 — Salud
- Qué anda: los 16 servicios y 3 fronts sanos, 0 reinicios; Postgres, PgBouncer, MinIO, Redis y Kafka sanos; ningún contenedor del servidor en reinicio o unhealthy (11:25). `nucleo-financiero` y `tarifas` registraron `lista de revocaciones al dia`.
- Qué no anda: no se demostró `revocacion` UP en identidad ni en los otros 12; los logs están incompletos.
- Qué falta: corregir D1; revisar si `revocacion` debe entrar al grupo `readiness` (no encontré un `include` en la configuración); repetir 2c y 2e. El login de Pablo ejercita el validador de sesiones.
- Dónde quedó: desplegado; no se cambió código para D1.

## Pendiente
Ninguna microtarea sin empezar.

## Defectos encontrados
- **D1 — Saltos de línea en los logs.** En identidad, grupos, aportes y tarifas, `docker logs` muestra `%n` literal en lugar de saltos de línea (37 líneas visibles; gateway no lo hace). Docker retiene lo que no terminó en salto, así que lo último visible en identidad es de las 15:02 UTC con el reloj en 15:24 UTC (en parte puede ser falta de actividad). El patrón está en `plataforma/comun-web/src/main/resources/logback-spring.xml`, que comparten los servicios; leí el código en `origin/test`: `EnmascaradorPii` sí es un conversor compuesto y el patrón `%maskPii(%msg)%n` se ve correcto, así que la causa NO se explica leyendo; hace falta reproducirlo en local con el perfil de TEST (`PERFIL_SPRING=local`, que usa el appender CONSOLA). Impacto: no se puede confiar en los logs para operar.
- **D2 — `revocacion` y readiness.** El indicador existe (`ConfiguracionDeRevocacion`, bean `revocacion`) y su documentación dice que la readiness avisa. `/actuator/health/revocacion` da 404 y no encontré que el grupo lo incluya. Revisión del código en `origin/test`: ningún `application.yml` declara `management.endpoint.health.group.readiness.include`, y por defecto Spring no mete un indicador propio en `readiness`; es una lectura, no una prueba. Tampoco se explica el 404 de `/actuator/health/revocacion`, porque el bean `revocacion` existe y se carga por `@ComponentScan`. Falta confirmarlo en local; si no está incluido, una réplica sin lista recibiría tráfico y rechazaría sesiones.

## Evidencia
```text
[2026-11-26T10:58:27] listo en f0cb297
identidad: alcance_invitacion 0 · apelacion_medida_cuenta 0 · asignacion_rol 8 · evidencia_medida_cuenta 0
  expediente_medida_cuenta 0 · historial_estado_medida_cuenta 0 · politica_medida_cuenta 2 · rol 34
  rol_permiso 176 · solicitud_cambio_rol 0
columnas: entrega_liberada_en, entrega_liberada_por, fundamento_liberacion_entrega
app.entorno: (no definido); 0 ajustes por rol o base
readiness identidad: {"status":"UP"}   health/revocacion: HTTP 404
Total reclaimed (builder prune -f): 40.61GB    disco 235G 81% -> 203G 70%
11:25 contenedores en marcha 143; en reinicio o unhealthy: ninguno
```
Frente al 25-11: `rol` 32 → 34, `rol_permiso` 165 → 176, `asignacion_rol` 8 sin cambio.
WARN visibles: avisos de arranque de logback, tres de Spring en gateway y el de pasarela simulada en aportes.

## No cubierto
Componente `revocacion`; logs completos; deriva esquema-código; segunda corrida de semillas; restauración de respaldos; flujos de usuario; comando `estado` (no existe); si el 404 de la raíz de la API es esperado; funcionamiento de las otras aplicaciones del servidor más allá del estado de sus contenedores.

## Desvíos del plan
- Pablo autorizó arreglar en el servidor; se levantó Kafka, que el pedido 1 prohibía reiniciar.
- Con el disco al 100 %, Pablo ordenó borrar todo lo que se pudiera: se fue más allá de la poda que permitía el pedido 2.
- Detuve temporalmente el timer y un build en curso (autorizado) y lo reactivé.
- Borré dos veces la marca `ultimo-fallido` para que el autodespliegue reintentara. No hubo redespliegue manual desde Coolify.

## Riesgos residuales
- **Disco:** volverá a llenarse. Quedan 110 GB de caché de build y no hay limpieza programada. El swap sigue lleno (3 de 3 GiB en la medición) y la carga estaba en 26 justo tras el despliegue.
- El autodespliegue depende de que exista el contenedor parado `esquema-*`: cualquier `docker container prune` lo rompe.
- Las imágenes sin uso se borraron: un rollback a una versión anterior exigiría reconstruirla.

## Decisiones y ambigüedades
- `APORTES_WEBHOOK_SECRETO` queda aleatorio por decisión de Pablo (pasarela simulada).
- Confirmar con quien mantiene la plataforma si el 404 de la raíz de la API es esperado.

## Anexo — Errores detectados en el servidor (contexto completo)

Cadena de causas: (A) disco lleno el 21-11 → Kafka caído; (B) el esquema no se aplicaba → no se desplegaba nada; (C) variables vacías → servicios que no arrancan.

### E1. Kafka caído desde el 21-11 14:53 UTC — RESUELTO
```text
aportaya-kafka  status=exited exit=1 oom=false restart=unless-stopped reinicios=2
err=failed to mount : mkdir /var/lib/docker/rootfs/overlayfs/<id>: no space left on device
```
Efectos: `auditoria` en bucle (1137 reinicios, `No resolvable bootstrap urls given in bootstrap.servers`); `identidad` avisaba `Couldn't resolve server kafka:9092`; no se podían crear temas. Al arrancarlo quedó sano y `auditoria` también. La falta de espacio que lo tiró NO está resuelta (ver E5).

### E2. El esquema no se aplicaba — RESUELTO (aplicado en TEST)
```text
psql:/tmp/expandir.sql:32584: ERROR:  cannot drop inherited constraint "ck_registro_acceso_datos_tipo_dato" of relation "registro_acceso_datos_202601"
esquema: la expansion fallo
FALLA construyendo aplicar_esquema     (17:05, 19:06 y 21:07 del 25-11)
```
- Causa: el modelo amplió el CHECK de `comun.registro_acceso_datos`, tabla particionada por mes. `despliegue/aplicar-esquema.sh` intentaba cambiarlo en cada partición, y una restricción heredada solo se cambia en la tabla madre. La consulta de columnas tenía el mismo defecto latente.
- La base no quedó a medias: la expansión corre en una transacción (`psql -1`).
- Arreglo: operar sobre la tabla madre (excluir particiones y CHECK heredados). PR #535 (test) y #536 (dev).

### E3. `identidad` no compila (22:20) — CONSECUENCIA DE E2
```text
MedidasDeCuentaRepositorio.java: error: cannot find symbol  EXPEDIENTE_MEDIDA_CUENTA, APELACION_MEDIDA_CUENTA, ...
LecturasDeMedidasRepositorio.java: ... POLITICA_MEDIDA_CUENTA
RolesPersonalizadosRepositorio.java: ... ROL.CREADO_EN, ROL.RETIRADO_EN
FALLA construyendo /opt/aportaya/bin/construir.sh
```
El build genera las clases jOOQ leyendo la base VIVA, que no tiene las tablas ni columnas nuevas. Confirmado: con el esquema aplicado, la corrida de `f0cb297` terminó sin ese fallo.

### E4. Variables vacías en Coolify — RESUELTO (en efecto tras el despliegue)
- `APORTES_WEBHOOK_SECRETO` vacía: `aportes` en bucle (1900 reinicios), `Falta APORTES_WEBHOOK_SECRETO ... aportes no puede verificar la firma de la pasarela y no arranca.`
- `ENTREGAS_LLAVE_CIFRADO_CUENTAS` vacía: `entregas` no habría arrancado.
- `APORTAYA_CORS_ORIGENES` vacía: normal, el perfil `local` no la usa.
- Como `grupos` depende de `aportes` y `auditoria` sanos, quedó sin arrancar; otros 10 servicios están igual en `Created` desde el despliegue anterior.

### E5. Estado de la máquina al 25-11 (el disco terminó llenándose; ver E6)
- Disco: 290 GB, 93 % usado, 21 GB libres. Caché de build de Docker 92,89 GB; volúmenes 105 GB. No se limpió nada: la máquina es compartida con otros proyectos.
- Swap casi lleno (3,8 de 4 GiB) y carga 31 durante las construcciones (20 a las 22:33).
- RAM real 47 GB (la documentación dice 23).

### E6. Disco lleno el 26-11 y daños de la limpieza — RESUELTO, con efectos
- El disco llegó al 100 % durante los builds (`No space left on device`) y Kafka entró en reinicio.
- `docker builder prune -f` no liberó nada en ese momento (0 B).
- Con la orden de Pablo de borrar todo: `container prune` (61 MB), `image prune -a` (30,6 GB), `builder prune -a` (0 B) y 1.110 volúmenes anónimos sin contenedor (unos 70 GB). **Los volúmenes borrados no se recuperan y no inspeccioné su contenido.** El servidor es compartido: la limpieza de contenedores parados, imágenes y volúmenes anónimos alcanzó a todos los proyectos. No borré volúmenes con nombre.
- Errores míos: `container prune` eliminó el contenedor de Kafka (recreado, temas vueltos a crear) y el job `esquema`, del que el autodespliegue toma credenciales. Esto último hizo fallar las corridas siguientes hasta recrearlo (M9).
