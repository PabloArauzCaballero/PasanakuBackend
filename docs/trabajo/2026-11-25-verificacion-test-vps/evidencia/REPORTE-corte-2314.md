# Reporte — TEST tras la promoción #531 (respuesta al pedido para el agente del VPS)

> **AVANCE: 5 / 8 — 62,5 %.**
>
> **TEST TODAVÍA NO ESTÁ LISTO.** Corte: 2026-11-25 22:33 (hora del VPS).

- Plan: PLAN.md · Rama: `test` en `ea02d6a` (incluye #535) · Peldaño: TESTED en local para el arreglo; en TEST, sin desplegar.

## ÚLTIMA ACTUALIZACIÓN — 23:14 (hora del VPS). Reemplaza lo que diga distinto más abajo

- **TEST todavía no está listo: sigue corriendo la versión anterior.**
- E2 resuelto en TEST: a las 23:09 el esquema se aplicó sobre la base real (3 columnas, 3 CHECK, 463 tablas, `listo`).
- Construcción en curso sobre `a151e59` (#535 + #537, con lo de #533/#534). Sin variables nuevas en el compose. Fin estimado entre 01:00 y 02:00.
- E3 (identidad no compilaba): falta confirmar que la corrida nueva la construye.

### Pedido 2 (autorizado por Pablo)
| Paso | Resultado |
|---|---|
| 1. Podar caché de build | PENDIENTE: se hará al terminar la corrida. Docker marca 92,89 GB de caché y 0 B recuperables, puede liberar muy poco |
| 2. Repetir pasos 3 y 4 | PENDIENTE del despliegue |
| 3. Pasarela | Sin cambios: el secreto aleatorio queda; la pasarela irá simulada |

### Estado de los contenedores ahora (todavía versión anterior)
```text
transparencia	Created
publicidad	Created
tarifas	Created
organizador	Created
inversiones	Created
notificaciones	Created
nucleo-financiero	Created
garantia	Created
erp	Created
grupos	Created
entregas	Created
identidad	Up 24 hours (healthy)
aportes	Up 27 seconds (health: starting)
auditoria	Up 2 hours (healthy)
cumplimiento	Up 24 hours (healthy)
esquema	Exited (0) 24 hours ago
gateway	Up 24 hours (healthy)
/dev/sda1       290G  269G   22G  93% /
aportaya 200
backoffice.aportaya 200
app.aportaya 200
api.aportaya 404
```

## Estado por paso del pedido
| Paso | Resultado |
|---|---|
| 0. Foto inicial | PASS |
| 1. Tema de revocaciones | PASS |
| 2. Autodespliegue | EN CURSO |
| 3. Esquema y semillas | PENDIENTE del despliegue |
| 4. Salud | FAIL hoy; se repite tras el despliegue |
| 5. Login de operador, dispositivo real, keystore | Lo hace Pablo |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| M0 | Foto inicial | systemctl, tail, docker ps, df, free | Timer activo; disco 93 %; carga 31 |
| M1 | Kafka arriba y temas creados | `docker start aportaya-kafka`; `crear-topicos.sh` | `rc=0`; `aportaya.identidad.revocacion`: 1 partición, 1 réplica, `cleanup.policy=compact,delete` |
| M5 | Respaldo de la base | `pg_dump -Fc` | `/opt/aportaya/respaldos/pre-531-20261125-2114.dump` (4,8 MB, modo 600). Restauración no probada |
| M6 | Dos secretos definidos (los corrió Pablo) | `definir-secretos-test.sh` | `APORTES_WEBHOOK_SECRETO` y `ENTREGAS_LLAVE_CIFRADO_CUENTAS`, largo 64 |
| M7 | Arreglo del esquema | PR #535 (test) y #536 (dev), mergeados, CI en verde | En local: el script viejo reproduce el error; el nuevo aplica 463 tablas; segunda corrida 0 cambios; el esquema de dev aplica con exit 0 |

## A medias
### M2 — Autodespliegue
- Qué anda: el timer corre; el arreglo está en `test`.
- Qué no anda: sigue la corrida anterior (2182ecd), que no despliega. `identidad` falló a las 22:20 porque a la base viva le faltan las tablas nuevas (jOOQ se genera desde ella).
- Qué falta: que termine, y que la corrida de `ea02d6a` aplique el esquema, construya y despliegue.
- Dónde quedó: `/opt/aportaya/logs/autodespliegue.log`.

### M3 — Esquema y semillas
- Qué anda: conteos previos: `identidad.alcance_invitacion` 0, `asignacion_rol` 8, `rol` 32, `rol_permiso` 165. Marca `app.entorno` sin poner.
- Qué no anda: `politica_medida_cuenta` aún no existe en TEST.
- Qué falta: repetir las consultas tras el despliegue.
- Dónde quedó: base sin cambios.

### M4 — Salud (22:32)
- Qué anda: `identidad`, `cumplimiento`, `gateway` (versión anterior), `auditoria` (sana desde que Kafka volvió); PostgreSQL, PgBouncer, MinIO, Redis, Kafka; `aportaya`, `backoffice.aportaya`, `app.aportaya` en 200.
- Qué no anda: `aportes` en reinicio (el contenedor viejo no tiene el secreto nuevo hasta redesplegar); en `Created`: grupos, entregas, erp, garantia, nucleo-financiero, notificaciones, inversiones, organizador, tarifas, publicidad, transparencia. `api.aportaya` da 404 en la raíz.
- Qué falta: despliegue, readiness `revocacion`, logs ERROR/WARN, prueba de la API.
- Dónde quedó: sin desplegar.

## Pendiente
Ninguna microtarea sin empezar.

## Evidencia
evidencia/salidas.txt (foto inicial) y las salidas citadas arriba.

## No cubierto
Componente `revocacion` de la readiness; restauración del respaldo; flujos de usuario; comando `estado` (no existe); si el 404 de la raíz de la API es normal.

## Desvíos del plan
El tema de Kafka se creó después de mergear #531, no antes. Pablo autorizó arreglar en el servidor; se levantó Kafka, que el pedido original prohibía reiniciar.

## Riesgos residuales
- No redesplegar a mano desde Coolify mientras no termine la corrida nueva.
- Disco al 93 %; Kafka cayó el 21-11 por falta de espacio y la causa sigue sin resolver.
- El aviso de que una construcción fallida no detiene el despliegue quedó viejo: el guion termina en SIN DESPLEGAR.

## Decisiones y ambigüedades
- `APORTES_WEBHOOK_SECRETO` es aleatorio: no hay pasarela real configurada en TEST; ningún webhook externo se aceptará. Confirmar si existe un valor de la pasarela.

## Anexo — Errores detectados en el servidor (contexto completo)

Cadena de causas: (A) disco lleno el 21-11 → Kafka caído; (B) el esquema no se aplicaba → no se desplegaba nada; (C) variables vacías → servicios que no arrancan.

### E1. Kafka caído desde el 21-11 14:53 UTC — RESUELTO
```text
aportaya-kafka  status=exited exit=1 oom=false restart=unless-stopped reinicios=2
err=failed to mount : mkdir /var/lib/docker/rootfs/overlayfs/<id>: no space left on device
```
Efectos: `auditoria` en bucle (1137 reinicios, `No resolvable bootstrap urls given in bootstrap.servers`); `identidad` avisaba `Couldn't resolve server kafka:9092`; no se podían crear temas. Al arrancarlo quedó sano y `auditoria` también. La falta de espacio que lo tiró NO está resuelta (ver E5).

### E2. El esquema no se aplicaba — ARREGLADO EN EL REPOSITORIO, falta verlo en TEST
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
El build genera las clases jOOQ leyendo la base VIVA, que no tiene las tablas ni columnas nuevas. Debería desaparecer cuando la corrida nueva aplique el esquema primero (NO verificado todavía). No es un error de código.

### E4. Variables vacías en Coolify — DEFINIDAS, surten efecto al redesplegar
- `APORTES_WEBHOOK_SECRETO` vacía: `aportes` en bucle (1900 reinicios), `Falta APORTES_WEBHOOK_SECRETO ... aportes no puede verificar la firma de la pasarela y no arranca.`
- `ENTREGAS_LLAVE_CIFRADO_CUENTAS` vacía: `entregas` no habría arrancado.
- `APORTAYA_CORS_ORIGENES` vacía: normal, el perfil `local` no la usa.
- Como `grupos` depende de `aportes` y `auditoria` sanos, quedó sin arrancar; otros 10 servicios están igual en `Created` desde el despliegue anterior.

### E5. Estado de la máquina — SIN RESOLVER
- Disco: 290 GB, 93 % usado, 21 GB libres. Caché de build de Docker 92,89 GB; volúmenes 105 GB. No se limpió nada: la máquina es compartida con otros proyectos.
- Swap casi lleno (3,8 de 4 GiB) y carga 31 durante las construcciones (20 a las 22:33).
- RAM real 47 GB (la documentación dice 23).

### Orden de lo que falta
1. Termina la corrida de `2182ecd` (acabará en SIN DESPLEGAR).
2. El timer toma `ea02d6a`: aplica el esquema sobre la base real, construye y despliega.
3. Verificación: servicios sanos, `politica_medida_cuenta`, marca `app.entorno` sin poner, readiness `revocacion`, 4 dominios, logs ERROR/WARN.

### Si la corrida nueva falla
No redesplegar a mano desde Coolify. Hay respaldo en `/opt/aportaya/respaldos/pre-531-20261125-2114.dump`. Revisar `/opt/aportaya/logs/autodespliegue.log` buscando `FALLA`.
