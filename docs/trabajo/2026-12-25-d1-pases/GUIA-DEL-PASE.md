# Guía del pase a TEST

Para la persona que tiene acceso al servidor y a Coolify. **Primero leer la [HOJA-CORTA.md](./HOJA-CORTA.md):** dice qué comando correr y a qué hora. Esta guía explica cada paso, y qué hacer cuando algo dice `PARAR`.

> **TERCER PASE.** Lleva `dev` (`1917a0e26d`) a TEST: las tres operaciones de dos personas (#1288), los arreglos de los recorridos y avisos (#1289), volver a enviar una entrega rechazada (#1293 y #1299, **apagado**), la pantalla de cobranza (#1292), la guarda D-1 (#1297) y el arreglo de las particiones del año nuevo (#1295). El #1290, #1294, #1296 y #1298 son app, pruebas y documentos: no cambian lo que se hace en el servidor. **Se instala el 2027-01-02, hora de Bolivia: se prepara desde las 07:00** (TEST sigue andando) **y `cerrar` tiene que empezar antes de las 12:00** (conviene a las 09:00). A `test` fusiona solo la orquestadora, con las condiciones cumplidas, el respaldo hecho y el despliegue automático en pausa.

- **El código anterior, `d6810d712`, no sirve desde el 1/1:** su esquema no aplica sobre TEST, porque el primer mes nuevo de tres tablas (`_202801`) se solapa con el último viejo (`_202712`). Lo arregla #1295.
- **De dónde a dónde:** de `a2d579fdc6` (el segundo pase, instalado; `origin/test` = `5d3446ed0a`, mismo contenido) al código escrito en [guiones/PASE](./guiones/PASE). Es el único lugar donde está ese código.
- Se ensayó en Docker, con datos sintéticos, no en el servidor. Lo no ensayado está dicho al final.
- El respaldo contiene datos personales: no sacarlo del servidor.
- **Avisar antes, con día y hora**: durante el pase nadie puede usar TEST. Si hubiera que volver atrás, se pierde lo que carguen después del respaldo.

**Antes de este pase, el segundo tiene que estar terminado:** `confirmar` y `abrir` en `SEGUIR`, con los guiones que hoy están instalados. **No instalar los del tercer pase antes** (`instalar.sh` se niega).

## Qué cambia con este pase, y qué no permite volver atrás

Sale de comparar `a2d579fdc6` con `dev` (`1917a0e26d`). Si el código final trae más, la orquestadora repite la comparación.

| Qué | Cambio | Dónde está |
|---|---|---|
| Tabla nueva | `grupos.solicitud_sustitucion`, con sus dos índices | `sql/10_tablas/02_grupos_turnos/solicitud_sustitucion.sql` |
| Columnas nuevas, todas opcionales | 8 en `aportes.proveedor_pago` y 7 en `inversiones.corrida_trabajo` | `sql/15_infra/columnas_agregadas.sql`, `nulabilidad.sql` |
| Restricciones | Claves a `identidad.usuario`; `corrida_trabajo` admite además `PEDIDA` y `RECHAZADA`. **Las filas que ya existen siguen valiendo** | `sql/20_claves/`, `sql/40_reglas/restricciones.sql` |
| Reglas nuevas en la base (disparadores) | Dos personas para activar un proveedor de pago (R-TAR-34), para devengar o reintentar a mano (R-INV-11) y para cambiar al administrador de un grupo (R-GRP-27) | `sql/40_reglas/restricciones.sql` |
| Permisos y cargos | Ninguno nuevo. Se usan `PROVEEDOR_PAGO_REGISTRAR`, `INVERSIONES_PROCESAR` y `GRUPO_ADMINISTRADOR_SUSTITUIR`, ahora en **dos personas distintas** | contratos `openapi` |
| Volver a enviar una entrega que el banco rechazó (#1293, #1299) | 10 columnas opcionales en `entregas.orden_desembolso`, 2 restricciones y 8 disparadores (R-DES-11 y R-DES-12). Rutas nuevas en `entregas` (contrato 7.6.0). **Apagado:** `ENTREGAS_REENVIO_HABILITADO` no se carga | `sql/10_tablas/04_entregas_fondo/`, `sql/15_infra/`, `sql/40_reglas/restricciones.sql` |
| Cobranza (#1292) | Pantalla del backoffice y ruta `GET /cobranza/restricciones` (`garantia`, contrato 7.7.0). Kong ya la cubre. Sin tablas nuevas | `servicios/garantia/` |
| Guarda D-1 (#1297) | Para aplicar el reparto de tareas D-1 hacen falta 2 personas en Seguridad con el cargo **sin vencimiento**. Si faltan, avisa y no cambia nada; si D-1 ya está aplicada, no cambia | `sql/60_semillas/10-roles-y-permisos.sql` |
| Particiones mensuales (#1295) | Cada mes nuevo empieza donde termina el anterior. Crea `202801` a `202812` en `webhook_pasarela`, `bitacora_evento` y `registro_acceso_datos` | `sql/10_tablas/` |
| Datos iniciales | El aviso `ENTREGA_NO_ENVIADA` sale como versión 2 en sus tres canales y se cierra la 1 | `sql/60_semillas/15-eventos-y-plantillas.sql` |
| Variables de Coolify | **Ninguna que cargar.** El compose trae `ENTREGAS_REENVIO_HABILITADO`, que vale `false` si no se carga, **y no se carga** | `docker-compose.coolify.yml` |
| Canales de Kafka | Dos nuevos: `aportaya.aportes.proveedor_dado_de_alta` y `aportaya.aportes.proveedor_rechazado`. Nadie los consume | `CU99EnrutarProveedor.java`, `CU99ActivarProveedor.java` |
| Contratos | Rutas nuevas en `aportes`, `grupos`, `inversiones` y `nucleo-financiero` (rechazar una recarga de prueba). `POST` de devengo y de reintento piden `motivo` y quedan **pedidos**, no corren. El cambio de administrador queda pedido. Kong ya cubre las rutas | `servicios/*/src/main/resources/openapi/` |
| Tareas programadas | Ninguna nueva | — |
| App y backoffice | «Cobrar mi turno» dice que el banco rechazó el envío; la bandeja de segunda persona suma las tres operaciones. Hace falta la app nueva | `apps/movil/`, `apps/backoffice/` |

**El esquema se aplica siempre entero, con el despliegue (`aplicar.sql`). Nunca se corre `sql/40_reglas/restricciones.sql` solo:** los disparadores nuevos usan columnas que crea un paso anterior.

**No permite volver atrás:**

- **Volver solo el código (`volver-a.sh`) no sirve:** con la base nueva, el código viejo no puede cambiar un administrador, devengar o reintentar a mano, ni dar de alta un proveedor. Se vuelve con `bash pase/pase.sh volver`, que restaura también la base (y pierde lo cargado después del respaldo).
- **La versión 1 del aviso queda cerrada.** Solo vuelve con la base.
- **`despliegue/ensayos/proveedor_qr_test.sh --retirar` ya no se corre.** Un proveedor apagado sin autor (los de antes) no se activa desde el sistema. Volver a activar `QR_INTEROP` pediría correr el guion sin `--retirar`, que solo funciona si existen las dos cuentas sintéticas `USR000007` y `USR000008`. `preparar` muestra cómo está.
- **Rechazar un proveedor no se deshace**, y su código queda usado. Igual un cambio de administrador o un trabajo rechazados: se piden de nuevo.
- Los proveedores de pago **apagados** de antes no se pueden activar: se dan de alta otra vez.

Otros dos cambios de comportamiento para avisar al personal: lo que antes hacía una persona sola ahora espera en la bandeja a otra, y quien queda como administrador no puede aprobar su propio cambio.

## Estado de TEST el 2027-01-01, y qué no es una falla nueva

Contado por la orquestadora; no se comprobó desde acá. A las 10:52 se intentó redesplegar el código instalado y el trabajo de esquema terminó en 3 sin tocar la base (el solape de particiones de arriba). Los 21 servicios se prendieron a mano y quedaron sanos.

| Lo que puede mostrar el servidor | Qué es | Qué hacer |
|---|---|---|
| Un contenedor `esquema-…` en `Exited (3)` (`mirar` lo lista) | El intento de ese día | Nada. No se borra: el despliegue toma de él las variables, y no cuenta como servicio detenido |
| En `logs/autodespliegue.log`, líneas del 01/01 con `SIN DESPLEGAR`, `esquema` o `would overlap partition`; o un archivo `ultimo-fallido` | Rastros del mismo intento, si pasó por el guion | `preparar` dice `AVISAR: el ultimo despliegue tuvo un fallo anotado`: se sigue. `desplegar` borra `ultimo-fallido` antes de construir |
| La misma falla **con fecha del pase**, o un `PARAR` en 3-B o en `desplegar` que nombre un solape | **Es nueva** | Parar y avisar |
| `prometheus.yml ya es el del repositorio` | Ya quedó igual | Nada |

**Antes de `abrir` del segundo pase, avisar a la orquestadora.** `abrir` prende el despliegue automático, y si `ultimo-construido` no es exactamente el commit de `origin/test`, reconstruye todo y vuelve a aplicar el esquema de antes, que desde el 1/1 falla (es lo de las 10:52). Se mira con `cat /opt/aportaya/ultimo-construido; git -C /opt/aportaya/repo ls-remote origin refs/heads/test`. Si son distintos, ella decide antes de seguir. No se comprobó en el servidor: sale de leer `reconstruir-si-cambio.sh`.

Las cuentas de operadores que se dan de baja se dan de baja **antes** de `confirmar` del segundo pase. Después, y antes del tercero, se mira la cuenta de administradores (paso 3, «Administradores sin ficha»): el tercer pase acepta que ninguno esté sin ficha o exactamente `6|4`; **cualquier otra cosa es `PARAR`**.

## Antes del tercer pase · cerrar el segundo

Del segundo pase quedan sus marcas en el servidor. Mientras estén, `preparar` y `cerrar` dicen que el pase ya empezó a cambiar la base.

Este bloque **no está dentro de `pase.sh`**: se copia entero y se pega, una sola vez, con el sí de la orquestadora, **después de `abrir` del segundo pase y con el despliegue automático otra vez en pausa**. **Mueve** las marcas a `respaldos/estado-pase-2/`, no borra nada y deja el respaldo donde está. Desde acá `volver` ya no puede llevar la base a antes del segundo pase. Se puede repetir.

```bash
cerrar_pase_anterior() (
  cd /opt/aportaya || { echo "PARAR: no esta /opt/aportaya"; exit 1; }
  D=respaldos/estado-pase-2; V=a2d579fdc; VC=a2d579fdc6e2585cb0e08f421d2a30d436cdfb26
  [ ! -e "$D/.completo" ] || { echo "el segundo pase ya se habia cerrado el $(cat "$D/.completo"): SEGUIR"; exit 0; }
  [ ! -e pase/.corriendo ] || flock -n pase/.corriendo true || { echo "PARAR: hay una etapa del pase corriendo"; exit 1; }
  [ ! -e reconstruir.lock ] || flock -n reconstruir.lock true || { echo "PARAR: hay un despliegue corriendo"; exit 1; }
  [ "$(systemctl is-active aportaya-autodespliegue.timer)" != active ] || { echo "PARAR: el despliegue automatico esta prendido: pausarlo (paso B de la hoja corta)"; exit 1; }
  f=pase/estado/abrir; [ -e "$f" ] || f=$D/abrir
  case "$(cut -d' ' -f1,2 "$f" 2>/dev/null)" in "SEGUIR $V"*) ;; *) echo "PARAR: «abrir» no esta en SEGUIR para $V: primero terminar el segundo pase. No se movio nada"; exit 1 ;; esac
  u=$(cat ultimo-construido 2>/dev/null)
  case "$u" in "$V"*) ;; *) git -C repo diff --quiet "$VC" "${u:-nada}" -- . ':!docs' 2>/dev/null || { echo "PARAR: lo desplegado no es $V. No se movio nada"; exit 1; } ;; esac
  for e in preparar cerrar desplegar comprobar confirmar abrir; do
    [ ! -e "pase/estado/$e" ] || case "$(cut -d' ' -f2 "pase/estado/$e")" in "$V"*) ;; *) echo "PARAR: «${e}» es de otro codigo: el tercer pase ya empezo. No se movio nada"; exit 1 ;; esac
  done
  [ ! -e respaldos/pase-en-curso.txt ] || { echo "PARAR: todavia hay un pase en curso. No se movio nada"; exit 1; }
  mkdir -p "$D" && chmod 700 "$D" || { echo "PARAR: no se pudo crear $D"; exit 1; }
  mover() { [ -e "$1" ] || return 0; [ ! -e "$D/$2" ] || { echo "PARAR: ya existe $D/$2 y no se pisa"; exit 1; }; mv "$1" "$D/$2" || { echo "PARAR: no se pudo mover $1"; exit 1; }; echo "movido: $1"; }
  for e in pase/estado/*; do [ "$e" = pase/estado/base-tocada ] || mover "$e" "$(basename "$e")"; done
  mover vigia/mantenimiento vigia-mantenimiento
  systemctl enable --now aportaya-vigia.timer 2>/dev/null || systemctl start aportaya-vigia.timer
  [ "$(systemctl is-active aportaya-vigia.timer)" = active ] || { echo "PARAR: el vigia no quedo prendido: avisar y repetir"; exit 1; }
  mover pase/estado/base-tocada base-tocada # al final: mientras este, un cierre a medias no deja correr preparar ni cerrar
  TZ=America/La_Paz date '+%d/%m %H:%M' > "$D/.completo"
  ls -l "$D"; echo SEGUIR
)
cerrar_pase_anterior
```


## Cómo se corre

Los comandos de esta guía los corre, en orden, un guion que se baja al servidor. No hay que copiarlos uno por uno. La guía es la única copia: el guion los saca de acá.

```bash
I=COMMIT_DE_LA_HOJA_CORTA; cd /opt/aportaya
git -C repo fetch -q origin $I && git -C repo show $I:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh | bash
```

| Comando | Pasos que hace | Cambia algo |
|---|---|---|
| `bash pase/pase.sh cuentas` | Pausa el despliegue automático y crea las cuentas de servicio (paso 1) | Solo agrega cuentas. TEST sigue andando |
| `bash pase/pase.sh correo` | El correo de prueba (1-C) | No |
| `bash pase/pase.sh preparar` | Todo lo que se mira y se ensaya antes (de «Antes de empezar» al 3-C). Se puede repetir | No |
| `bash pase/pase.sh canales` | Paso 3-C, con `preparar` en `SEGUIR`, o con un solo `PARAR`: el del CI | Crea canales vacíos. TEST sigue andando |
| `bash pase/pase.sh cerrar` | Pasos 2, 4, 4-B y 4-C | **Cierra TEST** |
| `bash pase/pase.sh desplegar` | Pasos 5, 5-B y 6. Espera la fusión y la app nueva | **Cambia la base y los servicios, y abre TEST** |
| `DOMINIO_DE_TEST=<dirección> bash pase/pase.sh comprobar` | Paso 7, los frenos. La dirección está en la hoja corta; sin ella no arranca | Crea las dos cuentas que faltan |
| `bash pase/pase.sh confirmar` | Paso 7, lo que se mira después de Coolify | Manda una alarma de prueba |
| `bash pase/pase.sh abrir` | Paso 8 | Prende lo automático |
| `bash pase/pase.sh reabrir` | Abre TEST como estaba, si se cerró y todavía no se cambió la base | Sí |
| `bash pase/pase.sh volver` | «Si algo sale mal»: vuelve la base y la versión de antes | **Borra lo cargado después del respaldo** |
| `bash pase/pase.sh abandonar` | Si el pase no se hace: vuelve a prender el despliegue automático, solo si `test` tiene lo desplegado más el arreglo de particiones (ver «volver») | Sí |
| `bash pase/pase.sh ver` | Muestra por dónde va, desde otra terminal | No |

- Cada comando de la guía da `SEGUIR`, `AVISAR` (se sigue, y se cuenta), `ANOTADO` o `PARAR`. Las etapas que cambian TEST se detienen en el primer `PARAR`; las que solo miran llegan hasta el final y dicen todo lo que falta.
- Una etapa no arranca si la anterior no terminó bien con el mismo código.
- El resumen queda en `respaldos/pase/resumen-<etapa>.txt`. **Es lo que se le manda a la orquestadora:** no lleva importes de personas ni claves. Lo que dice «tiene importes» se mira solo en el servidor.
- Si se corta la conexión, sigue andando: entrar de nuevo y usar `ver`.
- Si el servidor se reinicia o alguien corta el guion, **repetir la misma etapa**: vuelve a mirar todo y no repite lo que ya quedó hecho. Se probó cortando cada comando que cambia algo.
- Lo que se corre es lo revisado: se instala un commit exacto, y antes de cada etapa se comprueba que ningún archivo cambió.
- Los comandos sin marca de guion se hacen a mano, solo si la guía lo pide. Antes hay que preparar la terminal: está en «Antes de empezar».

**Lo que todavía NO llega con este pase:**

| Qué | Cómo queda |
|---|---|
| Pagar la cuota con código | Se paga como hoy, sin código. `CUOTA_EXIGIR_SEGUNDO_FACTOR` no se carga |
| Registrar la cuenta donde se cobra, desde la app | Se puede: la app nueva pide el código (65 y 208). Con la app anterior, no |
| Confirmar que un retiro igual «es otro» | Se rechaza con su motivo (condición 205, con observaciones) |
| Transferencia igual a una de hace menos de 5 minutos (286) | Avisa y pide confirmar que es otra |
| Listas simuladas con cartel (216) y revisión del poder (116) | **Solo en TEST: `CRIBADO_LISTAS_SIMULADAS=true` y `CRIBADO_DOBLE_DISPONIBLE=true`**; las demás `CRIBADO_*` no se tocan |

**Para saber qué falta fusionar en `dev`, en qué orden y con qué vistos:** [RETOMAR.md, de F1](https://github.com/pabloarauzcaballero/pasanakubackend/blob/claude/f1-retomar-20261226/docs/operacion/fusion/RETOMAR.md). Esta guía empieza cuando eso terminó.

**El orden que no se cambia**, porque al revés los servicios sin cuenta quedan caídos:

1. Las trece cuentas de servicio y las cuatro cuentas del almacén de archivos cargadas en Coolify (paso 1). El paso 1-B lo comprueba: sin ellas, el despliegue no empieza.
2. Los guiones nuevos instalados en el servidor (paso 4-C). Ese paso lo comprueba, y vuelve a mirar las cuentas.
3. Recién ahí, la fusión en `test` (paso 5).

## Desde hoy y hasta el pase

Quien opere TEST: **no aprobar reembolsos de cuotas en grupos que ya entregaron**, hasta que entre el arreglo de E15, **ni de cuotas pagadas por QR**, hasta que la condición 38 esté cerrada.

Y **nadie cierra días** (cierre diario) en TEST hasta que esté desplegado el pase que trae la condición 238: un día cerrado no se corrige.

**Nadie suspende cuentas ni carga medidas sobre personas en TEST** (condición 70), salvo la persona de prueba que use T2. Hasta que esté la 293, tampoco se acreditan avisos ni se decide en los expedientes que ya estén abiertos (orquestadora). El rol `FRAUD_ANALYST` no se le asigna a nadie más que a ella. Ninguna suspensión ocurre sola (E17, leído en el código).

**Los pedidos sobre datos personales** (acceso, corrección, borrado) no se atienden en TEST desde el sistema: esa función se estrena en producción (E18).

**`CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` no se cambia sin decisión de la orquestadora**: apaga una confirmación.

**No encender las inversiones (`INVERSIONES_ORDENES_HABILITADAS`, y con el aliado `INVERSIONES_ALIADO_MODO`) ni los retiros de negocios (`SOCIOS_RETIROS_HABILITADOS`)** en TEST. Se comprueba en el paso 1-D, y otra vez en el paso 7. Los retiros de negocios, además, no se encienden en ningún ambiente hasta que #1181 esté dentro y probado con dos equipos distintos retirando a la vez (orquestadora). El resto de los requisitos está en `RIESGOS-MAIN.md`.

## Paso 0 · Cómo está TEST (solo lee)

`bash pase/pase.sh mirar`, apenas instalados los guiones. No detiene, no arranca y no escribe en la base, y anda también con la base caída. Muestra el despliegue automático y su registro, los contenedores, la versión desplegada, los respaldos que hay y si el esquema es el de antes o el nuevo. Se manda entero a la orquestadora. Termina en uno de tres caminos:

| Dice | Qué pasa |
|---|---|
| `CAMINO 1` | La base está sana con el esquema de antes. Es lo ensayado: seguir con la hoja corta |
| `CAMINO 2` | El esquema nuevo ya está aplicado, entero o en parte. Se sigue igual: el trabajo de esquema se puede repetir y completa lo que falte. **El respaldo de hoy ya no sirve para volver a `2cb096d08`** y `volver` se niega. El del despliegue que lo aplicó, si existe, figura en «Respaldos»: avisar antes de seguir |
| `CAMINO 3` | La base no contesta. **Parar** y avisar. No correr nada más |

Si además dice `TEST esta caido`, el pase no le exige estar andando: no espera pedidos en camino ni 17 servicios que detener. El respaldo y su prueba siguen siendo obligatorios.

## Respaldo de hoy (no cierra nada)

`bash pase/pase.sh respaldar`. Copia la base a `respaldos/previo-*.dump` y prueba que se pueda restaurar. No depende de la hora ni de que TEST ande, y no reemplaza al respaldo que `cerrar` hace mañana.

<!-- pase: respaldar | juez=respaldo -->
```bash
mkdir -p respaldos; D=/opt/aportaya/respaldos/previo-$(date -u +%Y%m%dT%H%M%SZ).dump
( umask 077; docker exec $PG pg_dump -U "$ADMIN" -Fc pasanaku > "$D" ) && ls -lh "$D"
docker exec $PG dropdb -U "$ADMIN" --if-exists prueba_respaldo; docker exec $PG createdb -U "$ADMIN" -T template0 prueba_respaldo
docker exec -i $PG pg_restore -U "$ADMIN" -d prueba_respaldo --exit-on-error < "$D" && echo RESTAURA BIEN
for b in pasanaku prueba_respaldo; do docker exec $PG psql -U "$ADMIN" -d $b -tAc "select '$b', (select count(*) from identidad.usuario), (select count(*) from nucleo_financiero.movimiento_contable), (select coalesce(sum(debe),0) from nucleo_financiero.movimiento_contable)"; done
docker exec $PG dropdb -U "$ADMIN" prueba_respaldo
```

## Antes de empezar

- [ ] **Lo primero: la corrida completa del CI**, abajo, dice `SEGUIR`. El verde normal de `dev` no alcanza, porque saltea lo que no cambió.
- [ ] La comprobación «piezas del segundo factor», abajo, dice `SEGUIR`.
- [ ] **La hora:** el pase no carga datos iniciales **entre las 20:00 y las 24:00 de Bolivia**, porque lo cargado a esa hora rige recién al día siguiente (T1). Se empieza de mañana; los pasos 4 y 6 lo comprueban.
- [ ] El paquete de E11 (`-h9`, `-h12` y `-h14`, en un solo PR) está en el pase. #1048 ya está en `dev`, y sin ese paquete cada retiro de un integrante deja plata en la billetera del grupo. Si falta, no empezar.
- [ ] **Nada de lo que quedó afuera entró por error:** la cuota con código (E2 y E17). Lo comprueba «piezas», abajo.
- [ ] **#1175 y #1177 van juntos, o ninguno**, y con ellos la condición 217: un asiento que queda en espera avisa a una persona.
- [ ] **Retiro repetido (condición 205), con observaciones:** la app explica el motivo del rechazo `AP-CU11-25` (E4, con visto de R1). Aceptada por la orquestadora y por R7 solo para TEST. Lo comprueba «piezas», abajo.
- [ ] **La 285 está en el pase** (fotos y audios sin datos del teléfono): se estrenan los adjuntos de soporte. Lo comprueba «piezas».
- [ ] **Condición 204:** los frenos de canales, cuentas de servicio, eventos y alarmas del paso 7 se ensayaron sobre el commit exacto del pase.
- [ ] El APK nuevo sale junto con el servidor (#1056). El paso 5 comprueba que se haya construido desde el mismo commit que se despliega.
- [ ] **Bloque de la cuota: en este pase, ninguna de las tres partes** (la `-h7` de E17, la app `-h4` de E2 y su interruptor). Con solo una parte, nadie puede pagar su cuota desde la app.
- [ ] `python3 -I scripts/test_listar_topicos.py`, sobre el commit exacto del pase, termina en `OK` (condición 144). Si no, **no empezar**.
- [ ] **Memoria de `identidad` (condición 171):** #1136 y el cambio de E17 están **los dos** en el pase (ya están en `dev`, con #1143). Si falta uno, no empezar. Van juntos también al volver atrás.
- [ ] #1058 y #1128 están en el pase (ya están en `dev`, y en `test` por #1132). Son los topes de CPU y el plazo de la credencial de servicio; sin ellos se pierden al desplegar.
- [ ] #1114 y la condición 162 de E12 están **las dos**, o ninguna: `notificaciones` tiene que poder leer el aviso cuando #1052 apague los pagos automáticos.
- [ ] #1037 (código para transferir y comprar), #1033 (la app pide el código al comprar) y #1049 (aviso de versión nueva) están **los tres** en el pase, y el APK nuevo se puede descargar. Si falta uno, no empezar.
- [ ] La orquestadora confirmó que las condiciones de TEST están cerradas y que el PR del pase tiene el CI en verde.
- [ ] **Condición 185:** la disolución de un grupo y el reemplazo de un integrante tienen su propio interruptor, `REEMPLAZO_Y_DISOLUCION_HABILITADO`, y el traspaso de un cupo tiene el suyo, `TRASPASO_DE_CUPO_HABILITADO`. Los dos van **apagados**. Los trae #1155 (E12 `-h24`); «piezas del segundo factor», abajo, para si falta alguno.
- [ ] Se sabe quién decide si hay que volver atrás, y está disponible.

Abrir una terminal en el servidor y dejarla abierta hasta el final. **Los guiones no necesitan esto.** Estas líneas preparan los nombres para correr a mano un comando suelto:

```bash
ssh root@161.97.85.216
cd /opt/aportaya; PASE=$(cat pase/PASE); GUIA=$(cat pase/version-de-la-guia); . pase/bloques/funciones.sh; texto() { cat "pase/textos/$1/$2"; }
PG=aportaya-postgres
ADMIN=$(docker exec $PG printenv POSTGRES_USER)
sql() { docker exec -i $PG psql -U "$ADMIN" -d pasanaku -v ON_ERROR_STOP=1 "$@"; }
mkdir -p respaldos; sql -tAc 'select 1'
```

Tiene que salir: `1`.

**Corrida completa del CI.** La orquestadora la lanza a mano sobre la punta exacta del PR del pase. El comando busca solo la última corrida completa de ese código:

<!-- pase: preparar | seguir -->
```bash
corrida() { # <codigo del pase>
  local a=https://api.github.com/repos/PabloArauzCaballero/PasanakuBackend/actions n
  n=$(curl -fsS "$a/workflows/ci.yml/runs?head_sha=$1&event=workflow_dispatch&per_page=1" 2>/dev/null | python3 -c 'import json,sys; print(json.load(sys.stdin)["workflow_runs"][0]["id"])' 2>/dev/null) || { echo "PARAR: no hay una corrida completa de este codigo, o no se pudo leer"; return; }
  echo "corrida $n"; a=$a/runs/$n
  { curl -fsS "$a"; echo; curl -fsS "$a/jobs?per_page=100"; } 2>/dev/null | python3 -c '
import json,sys
try:
    t=sys.stdin.read(); d=json.JSONDecoder(); c,i=d.raw_decode(t); j,_=d.raw_decode(t[i:].lstrip())
except ValueError: sys.exit(print("PARAR: no se pudo leer esa corrida"))
mal=[]
if c["head_sha"]!=sys.argv[1]: mal.append("es de otro commit, "+c["head_sha"][:9])
if c["event"]!="workflow_dispatch": mal.append("no es la completa, la lanzo "+c["event"])
if not c["path"].startswith(".github/workflows/ci.yml"): mal.append("es de otro flujo")
if c["conclusion"]!="success": mal.append("termino en "+str(c["conclusion"] or c["status"]))
if j["total_count"]!=len(j["jobs"]) or not j["jobs"]: mal.append("no se leyeron todos los controles")
osv=[x for x in j["jobs"] if x["conclusion"]=="failure" and "OSV-Scanner" in x["name"]] # 30/12: tres avisos medios o bajos de tar y minimatch, herramientas de construccion; se corrigen en dev
if osv: print("AVISAR: dependencias con vulnerabilidades medias o bajas (tar, minimatch); no frenan este pase a TEST")
ios=[x for x in j["jobs"] if x["conclusion"]=="failure" and x["name"]=="Release iOS (macOS)" and [s["name"] for s in x["steps"] if s["conclusion"]=="failure"]==["release-ios \u00b7 deep link (simulador)"]] # 30/12: se cayo la herramienta (patrol_log_reader), no la prueba; se repite aparte
if ios: print("AVISAR: la prueba de enlaces en iPhone se corto por la herramienta; no toca el servidor y se repite aparte")
osv+=ios
if osv and mal==["termino en failure"]: mal=[]
mal+=["%s: %s" % (x["name"],x["conclusion"] or x["status"]) for x in j["jobs"] if x["conclusion"]!="success" and "solo en main" not in x["name"] and x not in osv]
print("PARAR: "+"\n       ".join(mal) if mal else "SEGUIR, %d controles" % len(j["jobs"]))' "$1"
}
corrida "$PASE" | tee respaldos/corrida-del-pase.txt
```

Tiene que salir `SEGUIR`. El 30/12 se admite como aviso el de dependencias (OSV): tres hallazgos medios o bajos de `tar` y `minimatch`, que solo se usan al construir. También como aviso, el paso «release-ios · deep link (simulador)»: en la corrida 52806244252 se cayó `patrol_log_reader` («Bad state: No element») con la prueba recién empezada; se repite aparte y su resultado va en el REPORTE. Un control salteado cuenta como falla; el único que se admite es «Punta a punta — solo en main». Si después entra un commit más al pase, hay que lanzar otra corrida.

**Cómo está TEST de verdad, no solo qué dice la rama.** Hay topes cambiados a mano en el servidor. Se guardan para compararlos después:

<!-- pase: preparar | seguir -->
```bash
docker ps --format '{{.Names}}' | xargs -r docker inspect --format '{{.Name}} cpu={{.HostConfig.NanoCpus}} memoria={{.HostConfig.Memory}} reinicios={{.RestartCount}} imagen={{.Config.Image}}' | sort | tee respaldos/topes-antes.txt
reinicios() { docker ps -a --format '{{.Names}}' | xargs -r docker inspect --format '{{.ID}}|{{.Name}}|{{.RestartCount}}|{{if and .State.Running .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}|{{.State.ExitCode}}' | sort; }
reinicios > respaldos/reinicios-antes.txt; awk -F'|' '$3 > 0 {print "AVISAR: ya tenia " $3 " reinicios antes del pase, no frena: " substr($2, 2)}' respaldos/reinicios-antes.txt
nproc; free -m
[ "$(free -m | awk '/^Mem:/{print $7}')" -ge 3328 ] && echo SEGUIR || echo PARAR
```

La última línea mira la memoria disponible con TEST andando. **El mínimo son 3.328 MB**: unos 2.000 para construir los servicios (Gradle toma hasta 1.536 más lo suyo), 512 que sube `identidad`, 256 que suben `publicidad` y `conversaciones` (quedan en 640 MB cada uno) y un margen. Lo de construir lo calculé leyendo el
`Dockerfile`; no lo medí en el servidor. Para comparar: en el ensayo, los 17 servicios con su base, PgBouncer, Redis, MinIO, Kafka y Kong usaron 5.940 MB. Los topes declarados suman 11.264 MB de la aplicación, 1.536 de Kafka y 1.024 de los sitios.

Si dice `PARAR`, bajar en este orden y volver a medir. **Nunca `identidad` ni la base:**

1. Detener `prometheus` y `otel-collector` hasta terminar. Se pierden las métricas de ese rato y las alarmas que salen de ahí.
2. Detener la web pública (`aportaya-web`) hasta terminar.
3. Si no alcanza, **no empezar** y avisar: hace falta más memoria en el servidor. No bajar el tope de ningún servicio que mueve dinero.

**Qué versión corre hoy TEST.** Hay que anotarla, porque es a la que se vuelve si algo falla:

<!-- pase: preparar | juez=version -->
```bash
{ cut -c1-9 ultimo-construido; grep 'listo en' logs/autodespliegue.log | tail -1; cat ultimo-fallido esquema-adelantado 2>/dev/null; } | tee respaldos/version-antes-del-pase.txt
sql -tAc "SELECT 'base con #1001: '||(to_regclass('auditoria.despliegue_registrado') IS NOT NULL)||', base con el tramo 1: '||(to_regclass('garantia.reverso_sin_recargo') IS NOT NULL)||', base con este pase: '||(to_regclass('grupos.solicitud_sustitucion') IS NOT NULL)" | tee -a respaldos/version-antes-del-pase.txt
```

| Sale | Qué es | Qué hacer |
|---|---|---|
| `a2d579fdc` o `5d3446ed0`, y `true` / `true` / `false` | El segundo pase instalado. Es de donde parte este | Seguir, con la comprobación de abajo |
| Otra, con el mismo contenido que `a2d579fdc6` | Se deshizo un pase con un commit nuevo | Seguir: `pase.sh` compara el contenido, no el código |
| Otra más nueva que `a2d579fdc6` | Entró otro cambio a `test` | **Parar** y avisar: hay que repetir la comparación con el pase |
| Cualquier otra combinación | Un despliegue quedó a medias | **Parar** y avisar: la base y el código no son de la misma versión |

**Que lo instalado esté arriba y sea lo construido.** Solo lee:

<!-- pase: preparar | seguir -->
```bash
dos_arriba() {
  local mal=0 s c v
  v=$(cut -c1-9 ultimo-construido); git -C repo diff --quiet a2d579fdc6 "$v" -- . ':!docs' 2>/dev/null || git -C repo diff --quiet "$PASE" "$v" -- . ':!docs' 2>/dev/null || { echo "todavia no: lo desplegado es $v"; mal=1; }
  for s in nucleo-financiero aportes grupos; do
    c=$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1); if [ -e pase/estado/caido ] && { [ -z "$c" ] || [ "$(docker inspect -f '{{.State.Health.Status}}' "$c" 2>/dev/null)" != healthy ]; }; then echo "AVISAR: $s no esta sano (TEST caido, paso 0)"; continue; fi
    [ -n "$c" ] || { echo "$s: no esta corriendo"; mal=1; continue; }
    [ "$(docker inspect -f '{{.Image}}' "$c")" = "$(docker image inspect -f '{{.Id}}' "aportaya/$s:test")" ] && echo "$s: corre la imagen construida" || { echo "$s: corre OTRA imagen"; mal=1; }
    [ "$(docker inspect -f '{{.State.Health.Status}}' "$c")" = healthy ] && echo "$s: sano" || { echo "$s: no esta sano"; mal=1; }
  done
  [ $mal = 0 ] && echo SEGUIR || echo ESPERAR
}
dos_arriba
```

Con `ESPERAR`, repetir a los 5 minutos; si a los 15 sigue igual, avisar con lo que muestra.

**Que #1001 esté desplegado de verdad.** Solo lee:

<!-- pase: preparar | seguir -->
```bash
[ "$(sql -tAc "SELECT count(*) FROM identidad.rol WHERE codigo = 'SERVICIO_APORTES'")" = 1 ] && echo SEGUIR || echo "PARAR: falta desplegar #1001"
```

Si dice `PARAR`: que #1001 esté fusionado en `test` no alcanza. Desplegarlo con su guía (`docs/trabajo/2026-12-24-pase-test/GUIA-PASE.md`), comprobar que TEST anda y volver a empezar esta desde arriba.
No crear el rol a mano: lo carga ese despliegue.

**Piezas del pase.** Que esté todo lo que tiene que estar, y nada de lo que quedó afuera. No cambia nada:

<!-- pase: preparar | seguir -->
```bash
piezas() {
  local r=$1 c=$2 f=0
  mira() { git -C "$r" show "$c:$2" 2>/dev/null | grep -qE "$3" && echo "bien   $1" || { echo "FALTA  $1"; f=1; }; }
  mira "servidor (#1037)" servicios/identidad/src/main/resources/openapi/identidad.yaml 'enum: \[.*TRANSFERENCIA, COMPRA'
  mira "app, transferir (E2)" apps/movil/lib/dominio/cu12_transferir_saldo.dart "'evidenciaMfa'"
  mira "app, comprar (E4, #1033)" apps/movil/lib/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart evidenciaMfa
  mira "publicidad (E3, #977)" servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/BilleteraPorHttp.java evidenciaMfa
  sin() { git -C "$r" show "$c:$2" 2>/dev/null | grep -qE "$3" && { echo "SOBRA  $1"; f=1; } || echo "bien   sin $1"; }
  git -C "$r" cat-file -e "$c:servicios/aportes/src/main/resources/application.yml" 2>/dev/null || { echo "FALTA  no se pudo leer el commit"; f=1; }
  sin "cuota con codigo, servidor (queda afuera)" servicios/aportes/src/main/resources/application.yml 'CUOTA_EXIGIR_SEGUNDO_FACTOR'
  sin "cuota con codigo, app (queda afuera)" apps/movil/lib/dominio/operacion_a_confirmar.dart PAGO_CUOTA
  mira "cuenta destino, servidor (E1)" servicios/entregas/src/main/resources/application.yml 'CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR'
  for s in garantia grupos; do mira "reemplazo y disolucion, interruptor en $s (E12 -h24)" servicios/$s/src/main/resources/application.yml 'REEMPLAZO_Y_DISOLUCION_HABILITADO:false'; done
  git -C "$r" grep -qE 'TRASPASO_DE_CUPO_HABILITADO:false' "$c" -- 'servicios/*/src/main/resources/application.yml' && echo "bien   traspaso de cupo, interruptor (E12)" || { echo "FALTA  traspaso de cupo, interruptor (E12)"; f=1; }
  mira "comision al mayor (E15, condicion 28)" servicios/tarifas/src/main/java/bo/aportaya/tarifas/dominio/AsientoDeComision.java 'INGRESO_COMISIONES\("4\.1\.[0-9]+"\)'
  mira "comisiones viejas al mayor (E15, condicion 28)" servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/ConsumoDeAsientos.java 'esMadreDe'
  mira "transferir por nombre a una sola persona (#1153)" servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml 'AP-CU12-19 +DESTINO_NO_VERIFICABLE'
  mira "retiro repetido, texto en la app (E4, condicion 205)" apps/movil/lib/dominio/errores_del_dinero.dart AP-CU11-25
  mira "retiro repetido, rechazo en la app (E4, condicion 205)" apps/movil/lib/dominio/rechazos_definitivos.dart AP-CU11-25
  git -C "$r" ls-tree -r --name-only "$c" plataforma | grep -q '/main/.*AudioSinRastro.java' && echo "bien   fotos y audios sin datos del telefono (E5, condicion 285)" || { echo "FALTA  fotos y audios sin datos del telefono (E5, condicion 285)"; f=1; }
  mira "evaluador de alarmas (E6, #1164)" docker-compose.coolify.yml '^  alarmas:'
  mira "reembolsos solo de la billetera (E5, condicion 38)" servicios/aportes/src/main/resources/application.yml 'REEMBOLSO_DE_OTROS_CANALES_HABILITADO:false'
  mira "plazos de las compras, freno (E1, condicion 250)" docker-compose.coolify.yml 'APORTAYA_RETENCION_VENCIMIENTO_CRON'
  mira "devoluciones por QR apagadas (#1174)" servicios/nucleo-financiero/src/main/resources/application.yml 'REVERSO_DE_CUOTA_CON_QR_HABILITADO:false'
  mira "pago con saldo sin cadena (#1183, llevado a dev)" servicios/aportes/src/main/java/bo/aportaya/aportes/infraestructura/clientes/SaldoDeQuienPagaPorHttp.java 'soloLibro=true'
  mira "pago con saldo sin cadena, del otro lado (#1184)" servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/web/BilleteraController.java 'saldos\.soloLibro\('
  mira "primera invitacion tras un reinicio (#1190, llevado a dev con #1191)" servicios/grupos/src/main/java/bo/aportaya/grupos/trabajos/PrecalentamientoDelAlta.java contactoSuprimido
  mira "aviso de version nueva, subida a 3 (E4, corrida chica)" apps/movil/lib/dominio/verificacion_contrato.dart "versionDeContratoCompilada = '3'"
  # Las dos tandas del 26/12
  mira "alta de negocio con plaza y rubro (#1178)" servicios/publicidad/src/main/resources/openapi/publicidad.yaml '/anuncios'
  mira "anuncios de la app en el gateway (#1178)" despliegue/kong/kong.yml '/anuncios'
  mira "bandeja de avisos en el gateway (#1202)" despliegue/kong/kong.yml '/bandeja'
  mira "bandeja de avisos en la app (#1202)" apps/movil/lib/pantallas/notificaciones/pantalla_de_bandeja.dart 'class PantallaDeBandeja'
  mira "publicos de anuncios, datos iniciales" sql/60_semillas/37-publicos-de-anuncios.sql segmento_audiencia
  mira "Enter en el armador de tableros (316)" apps/backoffice/src/app/rutas/tablero/propios/foco-del-armador.ts export
  mira "entregas pagadas de antes, con fecha y monto (304)" sql/15_infra/correccion_304_entrega_pagada.sql entrega_fondo
  mira "pruebas de punta a punta que corren de verdad (305)" scripts/ci/e2e_ejecutadas.py def
  mira "el ticket vencido avisa a quien atiende (306)" servicios/notificaciones/src/main/resources/openapi/notificaciones.yaml TICKET_ATENDER
  mira "invitacion que no corresponde (309)" apps/movil/lib/pantallas/pasanaku/pantalla_unirse.dart 309
  mira "invitar a otro numero con otra clave (311)" apps/movil/lib/pantallas/pasanaku/dominio/cu69_invitar_al_grupo.dart 'claveDe\('
  mira "anular una invitacion en la app (312)" apps/movil/lib/pantallas/pasanaku/dominio/cu69_anular_invitacion.dart revocarInvitacionDelGrupo
  # La cuarta y la quinta tanda
  mira "permiso y peso antes de leer un archivo (127)" plataforma/comun-dominio/src/main/java/bo/aportaya/plataforma/dominio/CupoDeMemoria.java 'class CupoDeMemoria'
  mira "corregir una cuenta rechazada" servicios/entregas/src/main/java/bo/aportaya/entregas/aplicacion/CuentaYaRegistrada.java 'boolean rechazada'
  mira "una cuenta del almacen por servicio" despliegue/host/cuentas-del-almacen.sh 'solo-\$servicio'
  mira "cuenta del almacen de kyc en el compose" docker-compose.coolify.yml KYC_ARCHIVOS_USUARIO
  mira "pago automatico, apagado" docker-compose.coolify.yml 'PAGO_AUTOMATICO_HABILITADO:-false'
  mira "topes de recargo, antes del esquema" despliegue/diagnosticos/topes_de_recargo_fuera_del_maximo.sql politica_mora
  mira "tarifario completo, antes de desplegar" despliegue/diagnosticos/tarifario_vigente_incompleto.sql para_confirmar
  mira "retiros de negocios, despacho (quinta)" docker-compose.coolify.yml SOCIOS_RETIROS_DESPACHO_DESDE
  mira "avisos de recarga del banco, apagados (quinta)" docker-compose.coolify.yml 'RECARGA_AVISOS_PROVEEDOR:-\}'
  mira "asentar atrasados (quinta)" docs/operacion/asentar-atrasados.md Contabilidad
  # La tercera tanda, del 27/12
  mira "transferencia igual, servidor (286)" servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml 'AP-CU12-25 +TRANSFERENCIA_IGUAL_RECIENTE'
  mira "transferencia igual, app (286)" apps/movil/lib/dominio/transferencia_igual.dart AP-CU12-25
  mira "invitar por numero responde igual a todos (307)" servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/QuienYaIntegra.java 'class|record|interface'
  mira "tope de invitaciones, en la app (307)" apps/movil/lib/pantallas/pasanaku/limite_de_invitaciones.dart 'class LimiteDeInvitaciones'
  mira "fotos guardadas sin sus metadatos (111)" plataforma/comun-dominio/src/main/java/bo/aportaya/plataforma/dominio/OrientacionExif.java 'class OrientacionExif'
  mira "cuenta donde se cobra, con codigo en la app (65 y 208)" apps/movil/lib/pantallas/pasanaku/cobro/dominio/cobro_por_api.dart evidenciaMfa
  mira "recarga sin QR (245)" apps/movil/lib/pantallas/billetera/recarga_sin_qr.dart 'class RecargaSinQr'
  mira "la clave se conserva al cerrar la app (284 y 181)" apps/movil/lib/dominio/operacion_en_duda.dart vigenciaParaRepetir
  mira "analitica por sucursal (218)" servicios/publicidad/src/main/java/bo/aportaya/publicidad/socios/aplicacion/CU150AnaliticaDelSocio.java 'algunas sucursales'
  mira "listas simuladas, marcadas (216)" docker-compose.coolify.yml CRIBADO_LISTAS_SIMULADAS
  mira "quien atiende un negocio, aviso (120 y 277)" servicios/publicidad/src/main/java/bo/aportaya/publicidad/socios/aplicacion/DifundirMiembros.java miembro_de_socio_actualizado
  mira "quien atiende un negocio, en los chats (120 y 277)" servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/infraestructura/chat/ConsumidorDeMiembrosKafka.java miembro_de_socio_actualizado
  mira "el poder lo abre Cumplimiento, con motivo (116)" servicios/publicidad/src/main/java/bo/aportaya/publicidad/socios/dominio/MotivoDeApertura.java 'record MotivoDeApertura'
  # El tercer pase (#1288, #1289)
  mira "cambio de administrador, dos personas (#1288)" sql/10_tablas/02_grupos_turnos/solicitud_sustitucion.sql solicitud_sustitucion
  mira "activar un proveedor de pago, dos personas (#1288)" servicios/aportes/src/main/resources/openapi/aportes.yaml activarProveedorDePago
  mira "devengo y reintento, dos personas (#1288)" servicios/inversiones/src/main/resources/openapi/inversiones.yaml aprobarCorridaDeInversiones
  mira "bandeja de las tres en el backoffice (#1288)" apps/backoffice/src/app/rutas/operacion/por-autorizar/dominio/actos-de-produccion.ts .
  mira "aviso de envio rechazado, version 2 (#1289)" sql/60_semillas/15-eventos-y-plantillas.sql 'Nuestro equipo debe volver a enviar'
  mira "volver a enviar una entrega, apagado (#1293)" servicios/entregas/src/main/resources/application.yml 'ENTREGAS_REENVIO_HABILITADO:false'
  mira "pantalla de cobranza (#1292)" servicios/garantia/src/main/resources/openapi/garantia.yaml listarRestriccionesDeCobranza
  mira "particiones del anio nuevo (#1295)" sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql 'coalesce\(desde'
  mira "guarda D-1 cuenta cargos sin vencimiento (#1297)" sql/60_semillas/10-roles-y-permisos.sql 'fn_seg_personas_de_seguridad\(NULL, NULL\) < 2'
  [ $f = 0 ] && echo SEGUIR || echo "PARAR: no empezar el pase y avisar a la orquestadora"
}
piezas repo "$PASE"
```

Tiene que salir `SEGUIR`. Con los interruptores en `true` y una pieza de menos, nadie podría transferir o comprar. `SOBRA` quiere decir que entró algo que quedaba afuera, sin su app. **No se resuelve apagándolos**: se para
y se avisa.

## Paso 1 · Cargar las variables

**Este pase no trae variables nuevas: nadie tiene que cargar nada.** Lo de abajo es lo que ya está en Coolify desde los pases anteriores; `preparar` lo comprueba. Si dice que falta algo, está en [VARIABLES.md](./VARIABLES.md#qué-cargar-para-este-pase).

**Primero, dejar en pausa el despliegue automático:** `systemctl disable --now aportaya-autodespliegue.timer` (`pase.sh cuentas` también lo hace; con TEST caído las variables se cargan antes, el día anterior). Desde ahí se pueden cargar todas las variables juntas, también los interruptores, sin que rija ninguna: rigen recién con el despliegue. **No redesplegar desde Coolify.** La más importante es `URL_BACKOFFICE`: sin ella nadie puede entrar.

- **`TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` van en `true`, cargadas a mano**. **La de transferir es obligatoria** (orquestadora, 26/12): si no se carga, queda en `false` y el pase no se cierra. Mismo orden que las otras: primero la app publicada (paso 5). La de comprar ya vale `true` si no se carga, pero un `false` viejo en Coolify le gana. Rigen al reabrir, junto con la app web nueva. Quien tenga
  una app instalada vieja **no va a poder transferir ni comprar** hasta actualizarla, y no se mueve plata. **La app de hoy no avisa sola que hay una versión nueva** (T1): por eso el aviso va por mensaje. Lo corrige E4 en la corrida chica, y T1 lo comprueba en vivo; es condición del pase. Al intentar la operación dice «Algo salió mal de nuestro lado. Probá de nuevo en un momento»: no es una falla, es la app vieja. La app nueva y el servidor nuevo se necesitan
  entre sí: la vieja no compra en el servidor nuevo, ni la nueva en el viejo. Por eso el APK está listo para bajar **antes** de desplegar, se despliega con la entrada cerrada y se
  reparte al terminar el paso 7, **antes de avisar que TEST volvió**.
- **`CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` no se toca:** si no está cargada vale `true`, igual que hoy, y la app de este pase manda ese código. Si está cargada en `false`, no cambiarla: avisar a la orquestadora.
- **`REEMPLAZO_Y_DISOLUCION_HABILITADO` y `TRASPASO_DE_CUPO_HABILITADO` no se cargan.** Si faltan, quedan apagados, que es como tienen que estar. Si alguno ya está cargado en `true`, borrarlo.
- **`CUOTA_EXIGIR_SEGUNDO_FACTOR` no se carga.** El servidor de este pase no la lee. Si ya está cargada, borrarla.
- **`PUBLICIDAD_PUBLICOS_POR_COMPRAS` no se carga** (nueva): queda en `false`, y los anuncios no se eligen por lo que la persona compró.
- **`APORTAYA_RETENCION_VENCIMIENTO_CRON` no se carga.** El segundo pase la borró después de `comprobar` y así queda: la tarea de las compras con el plazo cumplido ya está encendida. Si figura con algo, `preparar` dice `borrar`. `confirmar` vuelve a mirar que corra.
- **Avisos de seguridad por correo: `CONTACTO_LLAVES`, `CONTACTO_LLAVE_VIGENTE=1` y `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api`.** Se cargan recién cuando la orquestadora
  confirme que el pase trae el reparto de correos por prioridad con tope diario (condición 103). Mientras no esté, **no se cargan y el pase no empieza**. Una sola
  variable alimenta a `identidad` y a `notificaciones`: no cargar valores distintos por servicio.
- **Topes de correos: no se carga ninguno.** La casilla `@gmail.com` admite 500 por día, repartidos: 310 para los códigos de `identidad` (`IDENTIDAD_CORREO_*`) y 180 para los avisos (`NOTIFICACIONES_CORREO_TOPE_DIARIO`), con 80 reservados (`_RESERVADO`) y, dentro de ellos, 40 para alarmas (`NOTIFICACIONES_CORREO_ALARMAS`). **Si en Coolify quedó cargado el 500 o el 200 de antes, borrarlo:** pasaría el tope de la casilla. Si se cambia el de avisos, cambiar también `correo_tope` en `despliegue/alertas/reglas.yml`.
- **`PUBLICIDAD_ENTREGA_PEPPER`** 🔒: al azar, de 32 caracteres o más. **Sin ella `publicidad` no arranca.** Va antes de desplegar, junto con `SOCIOS_KYB_NIVEL_KYC_MINIMO=BASICO`.
- **`CRIBADO_PERSONAS_HABILITADO`** no se carga: queda en `false` hasta que lo diga la orquestadora.
- **`CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04`**, solo en TEST, con #1177 (ERP), que es obligatorio en este pase: la pantalla de anulaciones de #1175 depende de él. Va **antes de usar el ERP**; sin ella, los pagos a proveedores y los cobros quedan esperando. La cuenta es provisoria: la define Contabilidad.
- **`ALARMAS_BD_CLAVE`** 🔒, con #1164 (E6): 24 caracteres o más, **antes de desplegar**. El paso del esquema la usa para darle clave a la cuenta de base de las alarmas.
- **`ALARMAS_VIGIA_HABILITADO` no se carga:** por omisión vale `true`. Si está en `false`, borrarla.
- **`CRIBADO_HUELLA_CLAVE`** 🔒, si el pase trae la condición 125 (E18): propia de cada ambiente y distinta de las demás, de 32 caracteres o más. Más corta, `cumplimiento` no arranca; vacía, arranca y vuelve a revisar todo.
- **`DOCUMENTO_HUELLA_CLAVE`** 🔒, si el pase trae la condición 125 (E18): propia de cada ambiente, de 32 caracteres o más, una sola carga que leen `identidad` y `kyc`. **Tiene que estar antes de desplegar:** vacía los servicios arrancan, pero los documentos que se carguen mientras tanto no se comparan nunca. `kyc` se despliega antes que `identidad`.
- **`NOTIFICACIONES_CAMPANAS_HABILITADO` no se carga.** Los avisos comerciales siguen apagados hasta probar la cuenta de servicio de
  `notificaciones` y un envío real por Firebase y por Apple.

**Las cuentas de servicio.** Once hacen falta para arrancar, y dos más para que el despliegue empiece. **Antes, lo automático en pausa**, para que cargar variables no despliegue nada:

<!-- pase: cuentas | seguir -->
```bash
systemctl disable --now aportaya-autodespliegue.timer
[ "$(systemctl is-active aportaya-autodespliegue.timer)" = inactive ] && echo SEGUIR || echo "PARAR: no se detuvo"
```

Las crea este guion, con la versión del pase. Repetirlo no cambia las que ya están, y no muestra claves:

<!-- pase: cuentas | juez=cuentas -->
```bash
# el guion lee llaves de «identidad» y necesita su contenedor en marcha. Con TEST caido se arranca solo ese y se lo vuelve a parar.
IDC=$(docker ps -a --format '{{.Names}}' | grep '^identidad-' | head -1); ENCENDIDA= PRESTADO=
# tambien si se corta (Ctrl-C o kill): no queda el contenedor prestado ni el archivo con claves, y identidad vuelve a quedar como estaba
soltar() { [ -z "$PRESTADO" ] || rm -f "$PRESTADO"; docker rm -f prestada-identidad >/dev/null 2>&1; [ -z "$ENCENDIDA" ] || docker stop "$ENCENDIDA" >/dev/null 2>&1; unset IDENTIDAD_CONTENEDOR; }
trap 'soltar; exit 130' INT TERM; trap soltar EXIT
if [ -e pase/estado/caido ] && [ -n "$IDC" ] && [ -z "$(docker ps -q --filter name="^$IDC\$")" ]; then
  if docker start "$IDC" >/dev/null 2>&1; then ENCENDIDA=$IDC; echo "identidad estaba detenida: se arranca mientras se crean las cuentas"; sleep 5
  else echo "el contenedor viejo de identidad ya no puede arrancar (su red no existe): se usa uno prestado"; IDC=; fi
fi
if [ -e pase/estado/caido ] && [ -z "$IDC" ]; then # sin contenedor de identidad (borrado): el guion lee de uno prestado con lo cargado en Coolify
  PRESTADO=$(mktemp /dev/shm/identidad.XXXXXX); docker rm -f prestada-identidad >/dev/null 2>&1
  docker exec coolify php artisan tinker --execute='foreach(\App\Models\Application::find(13)->environment_variables()->get() as $v){ if(in_array($v->key,["PERFIL_SPRING","MFA_LLAVES","MFA_LLAVE_VIGENTE","SEGURIDAD_PIMIENTA"])) echo $v->key."=".base64_encode((string)$v->value)."\n"; }' 2>/dev/null \
    | python3 -c 'import sys,base64
for l in sys.stdin:
    k,_,v=l.strip().partition("="); v=base64.b64decode(v).decode()
    if v: print(("SPRING_PROFILES_ACTIVE" if k=="PERFIL_SPRING" else k)+"="+v)' | sort -u > "$PRESTADO"
  if [ "$(wc -l < "$PRESTADO")" = 4 ]; then
    docker run -d --rm --name prestada-identidad --network none --env-file "$PRESTADO" --entrypoint sleep "$(docker inspect -f '{{.Config.Image}}' $PG)" 900 >/dev/null && export IDENTIDAD_CONTENEDOR=prestada-identidad && echo "identidad no tiene contenedor: se presta uno con lo cargado en Coolify"
  else echo "PARAR: falta en Coolify alguna de PERFIL_SPRING, MFA_LLAVES, MFA_LLAVE_VIGENTE o SEGURIDAD_PIMIENTA; cargarlas y repetir"; fi
  rm -f "$PRESTADO"
fi
bash pase/cuentas.sh 2>&1 | grep -v '^\[aviso\]' | tail -40
for s in aportes cumplimiento entregas erp garantia grupos inversiones kyc nucleo-financiero publicidad transparencia; do [ -s /opt/aportaya/secretos/$s-cuenta-servicio-test.env ] || echo "SIN ARCHIVO $s"; done
soltar; trap - INT TERM EXIT
[ -z "$ENCENDIDA" ] || echo "identidad queda detenida, como estaba"
```

Cada una tiene que decir `cuenta=si clave=si asignado=si totp=si registrada=si`. Cargar en Coolify las tres variables de cada archivo de `/opt/aportaya/secretos/`. Con una línea `SIN ARCHIVO`, parar: si las
tres ya están en Coolify, avisar a la orquestadora para seguir. Si `aportes` dice `rol=falta`, **parar**: falta desplegar #1001. En `alarmas` y `notificaciones`, `rol=falta` es normal en este paso: el guion las saltea y se crean después, con el esquema nuevo. Si el pase trae #999, se suma la cuenta de `notificaciones`; antes, comprobar que su teléfono esté libre. Tiene que salir `0`:

<!-- pase: cuentas | dice=^0$ -->
```bash
sql -tAc "SELECT count(*) FROM identidad.usuario WHERE telefono_e164 = '+59100009014' AND codigo_publico <> 'SVCNOTIFICA'"
```

**Las cuentas de `alarmas` y `notificaciones` se preparan ahora, y nacen después.** El despliegue nuevo no empieza si en Coolify faltan sus seis variables, y su cargo recién existe con el esquema nuevo. Por eso se generan primero los dos archivos, con valores al azar; el guion de cuentas usa esos mismos valores cuando crea la cuenta, en el paso 7. No muestra claves, y no cambia un archivo que ya está:

<!-- pase: cuentas | seguir -->
```bash
preparar_cuentas() {
  local par s p t f; mkdir -p /opt/aportaya/secretos; chmod 700 /opt/aportaya/secretos
  for par in notificaciones:NOTIFICACIONES:+59100009014 alarmas:ALARMAS:+59100009012; do
    IFS=: read -r s p t <<< "$par"; f=/opt/aportaya/secretos/$s-cuenta-servicio-test.env
    grep -qF " $t $p " pase/cuentas.sh || { echo "PARAR: el guion de cuentas usa otros datos para $s"; return; }
    [ -s "$f" ] || ( umask 077; python3 -c 'import base64,secrets,sys; p,t=sys.argv[1:]; print(f"{p}_SERVICIO_TELEFONO={t}\n{p}_SERVICIO_CLAVE={secrets.token_urlsafe(32)}\n{p}_SERVICIO_TOTP_SEMILLA={base64.b32encode(secrets.token_bytes(20)).decode()}")' "$p" "$t" > "$f" )
    [ "$(grep -cE "^${p}_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=.+" "$f")" = 3 ] || { echo "PARAR: $f esta incompleto"; return; }
  done
  echo SEGUIR
}
preparar_cuentas
```

Son entonces **trece archivos y 39 variables** para cargar en Coolify.

**Las cuentas del almacén de archivos.** `kyc`, `identidad`, `conversaciones` y `publicidad` dejan de usar la cuenta principal del almacén: cada uno tiene la suya y alcanza solo sus carpetas. Sin las diez variables (se suma `erp`), esos cinco no arrancan y el despliegue no empieza. El guion las crea (no toca las que están en uso ni borra nada), prueba cada una contra cada carpeta y deja las claves en `/opt/aportaya/secretos/almacen-test.env`, sin mostrarlas:

<!-- pase: cuentas | seguir -->
```bash
almacen() {
  local f=/opt/aportaya/secretos/almacen-test.env
  texto pase despliegue/host/cuentas-del-almacen.sh > /dev/null || { echo "PARAR: el codigo del pase no trae el guion del almacen"; return; }
  mkdir -p /opt/aportaya/secretos; chmod 700 /opt/aportaya/secretos
  local m; m=$(docker inspect -f '{{.HostConfig.Memory}}' aportaya-minio)
  [ "$m" = 0 ] || [ "$m" -ge 1073741824 ] || { echo "PARAR: aportaya-minio tiene un tope de $((m / 1048576)) MB, y con menos de 1.024 el guion lo puede dejar sin memoria: avisar"; return; }
  bash pase/textos/pase/despliegue/host/cuentas-del-almacen.sh crear "$f" && bash pase/textos/pase/despliegue/host/cuentas-del-almacen.sh comprobar "$f"
}
almacen
```

El guion trabaja dentro del contenedor del almacén y le hace usar memoria: en el ensayo pasó de 310 a 710 MB, y con un tope de 256 MB el sistema lo detuvo. Por eso mira primero el tope.

Tiene que terminar en `SEGUIR`. Cargar en Coolify las diez variables de ese archivo: `KYC_ARCHIVOS_USUARIO` y `_CLAVE`, y las mismas dos de `IDENTIDAD_`, `CONVERSACIONES_`, `PUBLICIDAD_` y `ERP_`. **`ARCHIVOS_USUARIO` y `ARCHIVOS_CLAVE` no se tocan ni se borran:** son de la cuenta principal y con ellas anda la versión de hoy. `preparar` comprueba que lo cargado en Coolify sirva, y `abrir` borra el archivo. Con `PARAR` por una cuenta que ya existe y cuya clave no está en el archivo, avisar: no se cambia la clave de una cuenta en uso.

**`clave=si` no alcanza: puede ser otra clave.** Si aparece `ERROR: … la base tiene otros valores`, correr `bash pase/cuentas.sh --resincronizar SERVICIO`, que solo dice qué cambiaría. Para hacerlo se agrega `--confirmar --por CODIGO --motivo "TEXTO"`: `CODIGO` es el código público de quien lo corre, y queda en la auditoría. Deja en la base los del archivo, no borra nada y cierra las sesiones
de ese servicio: **no entra hasta que Coolify tenga los mismos valores y se redespliegue**. Por eso se hace con la entrada cerrada (después del paso 4), y no ahora.

Quien figura en `--por` tiene que tener su ficha de personal; si no, lo rechaza (T1). `fichas`, en el paso 3, dice si a alguien le falta: conviene mirarlo antes de llegar acá.

> ## ⛔ `SEGURIDAD_PIMIENTA` Y `MFA_LLAVES`: NO TOCAR
> Con otra pimienta **ninguna persona puede entrar**, y no lo arregla ningún guion. Con otra llave dejan de servir todos los autenticadores. No se cambian ni se regeneran en un pase.

## Paso 1-B · Probar la lectura de Coolify (no cambia nada)

El guion nuevo mira en Coolify si están las trece cuentas de servicio, y eso nunca se probó contra un Coolify real. Se prueba ahora, con la entrada
todavía abierta:

<!-- pase: preparar,cerrar | seguir -->
```bash
mirar_cuentas() (
  T=$(mktemp -d); git -C "$1" show "$2:docker-compose.coolify.yml" > "$T/compose.yml"
  git -C "$1" show "$2:despliegue/host/reconstruir-si-cambio.sh" | sed -n '/^TOPE_DOCKER=/p; /^con_tope() {/,/^}/p; /^leer_cuentas_de_coolify() {/,/^}/p; /^revisar_cuentas() {/,/^}/p' > "$T/control.sh"
  marca() { echo "$*"; }
  . "$T/control.sh" && type revisar_cuentas >/dev/null 2>&1 || { echo "PARAR: el pase no trae este control"; exit 1; }
  docker exec coolify php artisan tinker --execute='echo "aplicacion 13: ".(\App\Models\Application::find(13)?->name ?? "NO EXISTE");'; echo
  e=$(revisar_cuentas "$T/compose.yml") && [ -z "$e" ] && echo SEGUIR || echo "PARAR: $e"
)
mirar_cuentas repo "$PASE"
```

Tiene que decir el nombre de la aplicación de la API (`aportaya-api`) y `SEGUIR`. No muestra ninguna clave. Si dice `PARAR`:

| Dice | Qué hacer |
|---|---|
| `faltan en Coolify…` | Cargar las que nombra y repetir |
| `no se pudieron leer…`, u otra aplicación | **No empezar el pase** y avisar: el guion lee mal este Coolify |
| `EXIGIR_CUENTA_DE_SERVICIO=false` | Borrar esa variable en Coolify y repetir |

**Un token por cada cuenta, con lo cargado en Coolify** (freno). No muestra claves ni tokens:

<!-- pase: preparar,comprobar | seguir -->
```bash
if [ "$_ETAPA" = comprobar ] && [ ! -e pase/estado/caido ]; then echo "se probo en «preparar»: SEGUIR"
elif [ -e pase/estado/caido ] && ! docker ps --format '{{.Names}}' | grep -q '^identidad-'; then
  echo "AVISAR: TEST esta caido y el ingreso no se puede probar ahora: «comprobar» lo repite con TEST arriba"; echo SEGUIR
else
docker exec coolify php artisan tinker --execute='foreach(\App\Models\Application::find(13)->environment_variables()->get() as $v){ if(str_contains($v->key,"_SERVICIO_")) echo $v->key."=".base64_encode((string)$v->value)."\n"; }' 2>/dev/null | bash pase/cuentas.sh --comprobar coolify grupos entregas inversiones garantia kyc nucleo-financiero erp cumplimiento publicidad transparencia aportes
fi
```

Se nombran las once porque `notificaciones` y `alarmas` nacen recién con el esquema nuevo (T1). Tiene que terminar en `SEGUIR: 11 cuentas con token`. Si no:

| Dice | Qué hacer |
|---|---|
| `faltan variables` | Cargar las tres de ese servicio y repetir |
| `AP-CU04-01` | La clave de la base es otra. Primero comparar que lo cargado sea lo del archivo; si lo es, `--resincronizar` con la entrada cerrada |
| `AP-CU04-04` | Lo mismo, con la semilla |
| `AP-CU04-02` o `AP-CU04-05` | Bloqueada 30 minutos por intentos fallidos. La levanta `--resincronizar` |

Con cuentas pendientes de resincronizar se puede seguir, pero **no se reabre** hasta que el control del paso 7 dé `SEGUIR`.

**Las cuentas del almacén, con lo cargado en Coolify** (freno). Prueba cada una contra cada carpeta. No muestra claves:

<!-- pase: preparar | seguir -->
```bash
almacen_de_coolify() (
  umask 077; mkdir -p secretos; f=$(mktemp -p /opt/aportaya/secretos); trap 'rm -f "$f"' EXIT
  docker exec coolify php artisan tinker --execute='foreach(\App\Models\Application::find(13)->environment_variables()->get() as $v){ if(preg_match("/^(KYC|IDENTIDAD|CONVERSACIONES|PUBLICIDAD|ERP)_ARCHIVOS_(USUARIO|CLAVE)$/",$v->key)) echo $v->key."=".$v->value."\n"; }' 2>/dev/null | grep -E '^[A-Z]+_ARCHIVOS_' > "$f"
  bash pase/textos/pase/despliegue/host/cuentas-del-almacen.sh comprobar "$f"
)
almacen_de_coolify
```

Tiene que terminar en `SEGUIR`. Si dice que faltan las variables de un servicio, cargarlas; si dice `MAL`, el valor de Coolify no es el del archivo.

**La clave de las entregas de la tienda** (freno). Dice solo si está y si alcanza el largo, no el valor:

<!-- pase: preparar | seguir -->
```bash
docker exec coolify php artisan tinker --execute='$v=\App\Models\Application::find(13)?->environment_variables()->where("key","PUBLICIDAD_ENTREGA_PEPPER")->first(); echo strlen((string)($v->value ?? "")) >= 32 ? "SEGUIR" : "PARAR";'; echo
```

**Para volver atrás acá no hace falta nada:** TEST sigue andando igual, porque no se tocó.

## Paso 1-C · Que el personal pueda entrar después (no cambia nada)

En TEST sigue valiendo D39: `IDENTIDAD_FACTOR_CORREO_OPERADOR=true`, el personal sin autenticador entra con el código que le llega por correo. Con `false` entraría solo con autenticador. Quien no lo tenga lo activa con un código que le llega **a su correo**: si el correo
no sale, nadie nuevo entra. Las dos comprobaciones frenan el pase.

**1. Un correo de prueba**, con la credencial cargada en Coolify. Pide el destino sin mostrarlo:

<!-- pase: correo | pantalla -->
```bash
read -rsp 'Correo de destino: ' DESTINO; export DESTINO; echo
DICE=$(docker exec coolify php artisan tinker --execute='foreach(\App\Models\Application::find(13)->environment_variables()->get() as $v){ if(str_starts_with($v->key,"GMAIL_") || $v->key==="NOTIFICATION_EMAIL_PROVIDER") echo $v->key."=".base64_encode((string)$v->value)."\n"; }' 2>/dev/null | python3 -I pase/textos/guia/ensayo/probar-correo.py 2>&1); unset DESTINO
echo "$DICE"; grep -q '^MANDADO' <<< "$DICE" # si no lo mando, PARAR
```

Tiene que decir `MANDADO`, **y la persona tiene que confirmar que lo recibió** (mirar también correo no deseado). Si dice `PARAR` o no llega, no empezar el pase. La
salida del comando de Coolify lleva la credencial: no separarlo de lo que sigue ni copiarlo a otro lado.

Un alta de prueba no sirve para comprobar el correo: con `CODIGO_CORREO_FIJO` cargada, el alta no manda ninguno. Ese código vale solo ahí; no sirve para el ingreso del personal ni para operaciones con dinero.

**2. Nadie del personal queda afuera.** Solo códigos internos, sin nombres ni correos:

<!-- pase: preparar | sin=FRENA -->
```bash
sql -X <<'Q'
SET row_security = off;
WITH p AS (
  SELECT u.id, u.codigo_publico, u.estado, coalesce(btrim(u.correo), '') = '' AS sin_correo,
         EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND a.revocada_en IS NULL
                    AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND r.codigo = 'SUPER_ADMIN') AS super,
         EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id) AS clave,
         EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id) AS interno,
         EXISTS (SELECT 1 FROM identidad.token_verificacion t WHERE t.usuario_id = u.id AND t.estado = 'CONSUMIDO' AND t.proposito IN
                    ('VERIFICACION_CORREO', 'INVITACION_OPERADOR', 'RECUPERACION_OPERADOR_CLAVE', 'REINSCRIPCION_FACTOR')) AS confirmo,
         EXISTS (SELECT 1 FROM identidad.solicitud_recuperacion_acceso s WHERE s.usuario_id = u.id AND s.alcance = 'CLAVE'
                    AND (s.estado IN ('APROBADA', 'EMITIDA') OR s.estado = 'COMPLETADA' AND s.completada_en > now() - interval '72 hours')) AS espera,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.confirmado_en IS NOT NULL) AS tuvo,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL
                    AND f.secreto_cifrado NOT LIKE 'enc:v1:sintetico-%') AS tiene
    FROM identidad.usuario u
   WHERE u.estado NOT IN ('ELIMINADO', 'BAJA_LABORAL', 'BAJA_VOLUNTARIA')
     AND EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND a.ambito = 'GLOBAL' AND a.revocada_en IS NULL
           AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND r.codigo NOT IN ('PARTICIPANTE', 'ORGANIZADOR', 'ANUNCIANTE') AND r.codigo NOT LIKE 'SERVICIO_%')
), m AS (
  SELECT codigo_publico, super, CASE
      WHEN estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD') THEN 'MIRAR: la cuenta esta ' || estado || '; confirmar que es a proposito'
      WHEN NOT clave THEN 'MIRAR: no acepto la invitacion; mandarle otra'
      WHEN super AND NOT confirmo THEN 'FRENA: SUPER_ADMIN siempre recibe un codigo por correo, y nadie comprobo el suyo'
      WHEN tiene THEN NULL
      WHEN tuvo THEN 'FRENA: tuvo autenticador y hoy no sirve; no puede activar otro sin ayuda'
      WHEN sin_correo THEN 'FRENA: no tiene correo'
      WHEN NOT (interno OR confirmo) THEN 'FRENA: nadie comprobo su correo'
      WHEN espera THEN 'FRENA: recupero la clave hace poco; puede activar el autenticador a las 72 horas o al cerrarse el pedido' END AS que
    FROM p)
SELECT codigo_publico, super AS super_admin, que FROM m WHERE que IS NOT NULL ORDER BY que, codigo_publico;
Q
```

Ninguna fila puede decir `FRENA`. Si alguna lo dice, **parar** y resolverla antes: comprobarle el correo, o quitarle el rol si ya no trabaja. Las que dicen `MIRAR` no
frenan: confirmar que es a propósito.

- **Conviene que haya alguien con otro cargo, por ejemplo `ADMIN_PLATAFORMA`, y su autenticador activo:** entra aunque el correo esté caído. Si el correo deja de salir y ningún `SUPER_ADMIN` puede entrar, seguir
  `docs/operacion/ingreso-al-backoffice.md` (E12, #1103).
- La consulta no puede ver si alguien cambió su correo después de comprobarlo. Para los dos administradores, la prueba buena es que entren (paso 7-C).
- **`MFA_LLAVES` no se toca si ya tiene valor**: con otra llave, nadie que ya tenga autenticador podría entrar.

## Paso 1-D · Anotar con qué valores corre TEST (no cambia nada)

El ensayo tiene que correr con los mismos valores que TEST. De las que no son secretas muestra el valor; de las demás, solo si están cargadas:

<!-- pase: preparar,cerrar | dice== | dice=PERFIL_SPRING -->
```bash
docker exec coolify php artisan tinker --execute='$ver=explode(" ","PERFIL_SPRING CUOTA_POR_QR_HABILITADO SOCIOS_DEVOLUCION_UNICA_HABILITADA SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA SOCIOS_KYB_NIVEL_KYC_MINIMO CRIBADO_DOBLE_DISPONIBLE CUENTA_LOGICA_BANCO_PROPIO_BOB COMPRA_EXIGIR_SEGUNDO_FACTOR TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR CUOTA_EXIGIR_SEGUNDO_FACTOR SOCIOS_RETIROS_HABILITADOS SOCIOS_RETIROS_ENFRIAMIENTO ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA ENTREGAS_ACH_SIMULADO_HABILITADO ENTREGAS_METODO_DESEMBOLSO ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO RETIRO_DESEMBOLSO_MODO PILOTO_MAX_PERSONAS PILOTO_MAX_GRUPOS CONSUMO_DE_ASIENTOS_HABILITADO CONSUMO_DE_SOCIOS_HABILITADO CRIBADO_LISTAS_SIMULADAS EXIGIR_CUENTA_DE_SERVICIO INVERSIONES_ALIADO_MODO INVERSIONES_ORDENES_HABILITADAS MODELO_A_HABILITADO NOTIFICACIONES_DESPACHO_HABILITADO NOTIFICACIONES_CORREO_PROVEEDOR NOTIFICATION_EMAIL_PROVIDER IDENTIDAD_FACTOR_CORREO_OPERADOR IDENTIDAD_STEP_UP_V1_HASTA ENTREGAS_STEP_UP_EXIGIDO_DESDE SALDO_MAXIMO_BILLETERA_BOB SALDO_MAXIMO_BILLETERA_USD TRAZAS_HABILITADAS METRICAS_OTLP_HABILITADAS PAGO_AUTOMATICO_HABILITADO COMPLETAR_BILLETERAS_HABILITADO RECARGA_AVISOS_PROVEEDOR SOCIOS_RETIROS_DESPACHO_DESDE GRUPOS_REPARTO_REEMITIR_DESDE KYC_NIVEL_COMPLETO_HABILITADO BORRADO_DE_DATOS_HABILITADO CRIBADO_PERSONAS_HABILITADO PUBLICIDAD_APROBAR_CORRECCIONES PUBLICIDAD_RECLAMOS_HABILITADOS ERP_FACTURAS_PUBLICIDAD_HABILITADO REPARTO_DE_RECARGOS_HABILITADO RESTITUCION_ASUMIR_PERDIDA_HABILITADO RESTITUCION_AVISO_PREVIO_HABILITADO RESTITUCION_DEVOLVER_HABILITADO TARIFAS_ANULACION_DE_FACTURAS_HABILITADA TARIFAS_PREAVISO_DESDE_CONSTANCIA NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO REEMBOLSO_DE_OTROS_CANALES_HABILITADO REVERSO_DE_CUOTA_CON_QR_HABILITADO IDENTIDAD_MEDIDAS_CORREO_ALCANZA"); foreach(\App\Models\Application::find(13)->environment_variables()->orderBy("key")->get() as $v){ $x=trim((string)$v->value); echo $v->key."=".(in_array($v->key,$ver,true) ? $x : ($x==="" ? "(vacia)" : "(cargada)"))."\n"; }' 2>/dev/null | tee respaldos/valores-de-test.txt
```

Una variable que no figura toma el valor por omisión del código. Pasarle el archivo a T2 y a la orquestadora: no tiene claves ni datos personales, porque de lo que no está en la lista no muestra el valor.

**Que esté cargado todo lo de «Qué cargar»** ([VARIABLES.md](./VARIABLES.md#qué-cargar-para-este-pase)). Usa la lista que se acaba de anotar. Nombra lo que falta o sobra, sin mostrar claves:

<!-- pase: preparar,cerrar | seguir -->
```bash
cargadas() {
  local f=respaldos/valores-de-test.txt par v x mal=0; [ -s "$f" ] || { echo "PARAR: no se leyo Coolify"; return; }
  for par in TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=true COMPRA_EXIGIR_SEGUNDO_FACTOR=true RETIRO_DESEMBOLSO_MODO=prueba CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04 NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api NOTIFICATION_EMAIL_PROVIDER=gmail_api; do
    grep -qxF "$par" "$f" || { echo "cargar $par"; mal=1; }
  done
  for v in URL_BACKOFFICE CONTACTO_LLAVES CONTACTO_LLAVE_VIGENTE INVITACIONES_CLAVE MFA_LLAVES MFA_LLAVE_VIGENTE SEGURIDAD_PIMIENTA SOCIOS_CUENTAS_PIMIENTA PUBLICIDAD_ENTREGA_PEPPER ALARMAS_BD_CLAVE GRAFANA_ADMIN_PASSWORD KYC_ARCHIVOS_USUARIO KYC_ARCHIVOS_CLAVE IDENTIDAD_ARCHIVOS_USUARIO IDENTIDAD_ARCHIVOS_CLAVE CONVERSACIONES_ARCHIVOS_USUARIO CONVERSACIONES_ARCHIVOS_CLAVE PUBLICIDAD_ARCHIVOS_USUARIO PUBLICIDAD_ARCHIVOS_CLAVE ERP_ARCHIVOS_USUARIO ERP_ARCHIVOS_CLAVE DOCUMENTO_HUELLA_CLAVE CRIBADO_HUELLA_CLAVE ERP_LLAVE_CIFRADO_CUENTAS ARCHIVOS_USUARIO ARCHIVOS_CLAVE GMAIL_CLIENT_ID GMAIL_CLIENT_SECRET GMAIL_REFRESH_TOKEN GMAIL_FROM_EMAIL APORTAYA_CORS_ORIGENES SALDO_MAXIMO_BILLETERA_BOB; do
    grep -qE "^$v=.+" "$f" && ! grep -qxF "$v=(vacia)" "$f" || { echo "cargar $v"; mal=1; }
  done
  for par in MODELO_A_HABILITADO=true CUOTA_POR_QR_HABILITADO=true SOCIOS_DEVOLUCION_UNICA_HABILITADA=true SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA=true CONSUMO_DE_ASIENTOS_HABILITADO=false CONSUMO_DE_SOCIOS_HABILITADO=false EXIGIR_CUENTA_DE_SERVICIO=false PAGO_AUTOMATICO_HABILITADO=true SOCIOS_RETIROS_HABILITADOS=true COMPLETAR_BILLETERAS_HABILITADO=true ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO=true KYC_NIVEL_COMPLETO_HABILITADO=true BORRADO_DE_DATOS_HABILITADO=true CRIBADO_PERSONAS_HABILITADO=true PUBLICIDAD_APROBAR_CORRECCIONES=true PUBLICIDAD_RECLAMOS_HABILITADOS=true ERP_FACTURAS_PUBLICIDAD_HABILITADO=true REPARTO_DE_RECARGOS_HABILITADO=true RESTITUCION_ASUMIR_PERDIDA_HABILITADO=true RESTITUCION_AVISO_PREVIO_HABILITADO=true RESTITUCION_DEVOLVER_HABILITADO=true TARIFAS_ANULACION_DE_FACTURAS_HABILITADA=true TARIFAS_PREAVISO_DESDE_CONSTANCIA=true NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO=true REEMBOLSO_DE_OTROS_CANALES_HABILITADO=true REVERSO_DE_CUOTA_CON_QR_HABILITADO=true IDENTIDAD_MEDIDAS_CORREO_ALCANZA=true ENTREGAS_REENVIO_HABILITADO=true; do
    grep -qixF "$par" "$f" && { echo "corregir $par"; mal=1; }
  done
  for v in CUOTA_EXIGIR_SEGUNDO_FACTOR PUBLICIDAD_PUBLICOS_POR_COMPRAS ALARMAS_VIGIA_HABILITADO CONTACTO_EN_GRUPO_HABILITADO APORTAYA_RETENCION_VENCIMIENTO_CRON RECARGA_AVISOS_PROVEEDOR RECARGA_AVISOS_SECRETO SOCIOS_RETIROS_DESPACHO_DESDE GRUPOS_REPARTO_REEMITIR_DESDE; do
    grep -E "^$v=" "$f" | grep -qvE '=(\(vacia\))?$' && { echo "borrar $v"; mal=1; }
  done
  if texto pase docker-compose.coolify.yml | grep -q CRIBADO_DOBLE_DISPONIBLE; then # en false, la fuente de listas aparece caida
    grep -qxF CRIBADO_DOBLE_DISPONIBLE=true "$f" || { echo "cargar CRIBADO_DOBLE_DISPONIBLE=true"; mal=1; }
  fi
  # Solo si el codigo del pase la trae (condicion 216): sin ella no termina ningun alta de negocio, y con otro perfil cumplimiento no arranca.
  [ -s pase/textos/pase/docker-compose.coolify.yml ] || { echo "PARAR: no se pudo leer el codigo del pase"; return; }
  if texto pase docker-compose.coolify.yml | grep -q CRIBADO_LISTAS_SIMULADAS; then
    grep -qxF CRIBADO_LISTAS_SIMULADAS=true "$f" || { echo "cargar CRIBADO_LISTAS_SIMULADAS=true"; mal=1; }
    x=$(docker exec "$(docker ps --format '{{.Names}}' | grep '^cumplimiento-' | head -1)" printenv SPRING_PROFILES_ACTIVE 2>/dev/null)
    [ -n "$x" ] || [ ! -e pase/estado/caido ] || x=$(sed -n 's/^PERFIL_SPRING=//p' "$f") # sin contenedor, el que Coolify le va a dar
    case $x in local | test) echo "perfil de cumplimiento: $x" ;; *) echo "el perfil de cumplimiento es «$x», y las listas simuladas piden local o test"; mal=1 ;; esac
  fi
  [ $mal = 0 ] && echo SEGUIR || echo PARAR
}
cargadas
```

**Interruptores que tienen que seguir apagados** (condiciones 179 y 270, y tandas cuatro y cinco). Mira lo que hoy corre en TEST, no lo cargado en Coolify, y solo muestra esos:

<!-- pase: preparar,cerrar,comprobar | seguir -->
```bash
apagados() {
  local mal=0 par s v c x
  for par in inversiones:INVERSIONES_ORDENES_HABILITADAS:false inversiones:INVERSIONES_ALIADO_MODO:deshabilitado nucleo-financiero:SOCIOS_RETIROS_HABILITADOS:false entregas:ENTREGAS_REENVIO_HABILITADO:false nucleo-financiero:COMPLETAR_BILLETERAS_HABILITADO:false aportes:PAGO_AUTOMATICO_HABILITADO:false aportes:CUOTA_POR_QR_HABILITADO:false nucleo-financiero:SOCIOS_DEVOLUCION_UNICA_HABILITADA:false publicidad:SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA:false entregas:ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO:false; do
    IFS=: read -r s v x <<<"$par"; c=$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1)
    if [ -z "$c" ] && [ -e pase/estado/caido ] && [ -s respaldos/valores-de-test.txt ]; then # TEST caido: lo cargado en Coolify; sin cargar es apagado
      val=$(sed -n "s/^$v=//p" respaldos/valores-de-test.txt); [ "$val" != "(vacia)" ] || val=
      if [ "${val:-$x}" = "$x" ]; then echo "$v: apagado en Coolify"; else echo "$v: ENCENDIDO en Coolify"; mal=1; fi; continue; fi
    if [ -z "$c" ]; then echo "$v: no encuentro $s"; mal=1; continue; fi
    val=$(docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n "s/^$v=//p")
    if [ "${val:-$x}" = "$x" ]; then echo "$v: apagado"; else echo "$v: ENCENDIDO"; mal=1; fi
  done
  [ $mal = 0 ] && echo SEGUIR || echo PARAR
}
apagados
```

Con `PARAR`, **no empezar** y avisar a la orquestadora: hay que saber desde cuándo estuvo encendido y qué se movió. No apagarlo sin avisar. `SOCIOS_RETIROS_HABILITADOS` tiene que quedar en `false` también en Coolify: con este código todo retiro de un negocio se rechaza (tanda cinco).

**Topes de correo viejos** (condición 158):

<!-- pase: preparar | seguir -->
```bash
[ -s respaldos/valores-de-test.txt ] && ! grep -E '^(NOTIFICACIONES_CORREO_(TOPE_DIARIO|RESERVADO|ALARMAS)|IDENTIDAD_CORREO)' respaldos/valores-de-test.txt | grep -v '=(vacia)$' && echo SEGUIR || echo "PARAR: borrar en Coolify las que figuran y repetir el paso 1-D"
```

**Reemplazo, disolución y traspaso, sin cargar** (condición 185). El despliegue abre la entrada solo, así que se mira antes de cortar:

<!-- pase: preparar,cerrar | seguir -->
```bash
[ -s respaldos/valores-de-test.txt ] && ! grep -E '^(REEMPLAZO_Y_DISOLUCION|TRASPASO_DE_CUPO)_HABILITADO=' respaldos/valores-de-test.txt | grep -v '=(vacia)$' && echo SEGUIR || echo "PARAR: borrar en Coolify la que figura y repetir el paso 1-D"
```

**Interruptores bien escritos** (#1054). Con el código nuevo, un servicio **no arranca** si un interruptor tiene algo que no sea exactamente `true` o `false`: ni espacios, ni mayúsculas, ni comillas. Se mira antes de cortar.
Muestra nombres, nunca valores:

<!-- pase: preparar,cerrar | seguir -->
```bash
LISTA=$(texto pase docker-compose.coolify.yml | grep -oE '\$\{[A-Z0-9_]+:-(true|false)\}' | sed -E 's/^..([A-Z0-9_]+).*/\1/' | sort -u | tr '\n' ' ')
docker exec -e LISTA="$LISTA" coolify php artisan tinker --execute='$l=array_filter(explode(" ",getenv("LISTA"))); $m=0; $n=0; foreach(\App\Models\Application::find(13)->environment_variables()->orderBy("key")->get() as $v){ if(!in_array($v->key,$l,true)) continue; $n++; $x=(string)$v->value; if($x!=="" && $x!=="true" && $x!=="false"){ $m++; echo "corregir ".$v->key."\n"; } } echo "conocidos: ".count($l).", cargados: ".$n."\n".((count($l)>0 && $m===0) ? "SEGUIR" : "PARAR")."\n";' 2>/dev/null
```

Tiene que salir `SEGUIR`. Con `PARAR`, corregir en Coolify las que nombra y repetir. Si no sale nada, tampoco seguir: no se pudo leer Coolify.

## Paso 1-E · Cuánto tarda en construir este servidor (no cambia nada)

**Se hace primero, y se puede hacer ya mismo.** Es lo único grande que nadie sabía. El servidor construyó todo el 25/12, con el tramo 1 (`fc3963287`), y su registro guarda las horas. Solo lee:

<!-- pase: preparar | info -->
```bash
tiempos() {
  python3 - "${1:-logs/autodespliegue.log}" <<'P'
import re, sys, datetime as d
r = None; hechas = []
for l in open(sys.argv[1], errors="replace"):
    m = re.match(r"\[(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)\] (.*)", l)
    if not m: continue
    t, x = d.datetime.fromisoformat(m[1]), m[2]
    a = re.match(r"test avanzo: \S* -> (\w+)", x)
    if a: r = {"sha": a[1], "ini": t, "pasos": [], "fin": None, "listo": None, "mal": ""}; hechas.append(r)
    elif r and x.startswith("construyendo "): r["pasos"].append((t, x[13:]))
    elif r and x.startswith("desplegando"): r["fin"] = t
    elif r and x.startswith("SIN DESPLEGAR"): r["fin"] = t; r["mal"] = " NO DESPLEGO"
    elif r and x.startswith("listo en"): r["listo"] = t
mi = lambda a, b: "%d min" % round((b - a).total_seconds() / 60) if a and b else "?"
for r in hechas[-8:]:
    n = sum("construir.sh" in p for _, p in r["pasos"])
    print(f'{r["ini"]:%d/%m %H:%M} {r["sha"]}: construir {mi(r["ini"], r["fin"])}, desplegar {mi(r["fin"], r["listo"])}, {n} servicios{r["mal"]}')
c = [r for r in hechas if r["fin"] and not r["mal"] and sum("construir.sh" in p for _, p in r["pasos"]) >= 15]
if not c: print("SIN DATO: ninguna construccion completa en este registro")
else:
    r = c[-1]; m = (r["fin"] - r["ini"]).total_seconds() / 60
    print(f'ultima completa: {r["sha"]}, {m:.0f} minutos'); h = r["pasos"] + [(r["fin"], "")]
    for s, p in sorted(((h[i + 1][0] - h[i][0]).total_seconds(), h[i][1]) for i in range(len(h) - 1))[:-5:-1]: print(f"  {s / 60:.0f} min  {p[:70]}")
    print("SEGUIR" if m <= 120 else "AVISAR: tarda mas de las 2 horas reservadas")
P
}
tiempos | tee respaldos/tiempos-de-construccion.txt
```

Mandar esa salida a la orquestadora y a F1: no tiene claves ni datos personales.

- **`SEGUIR`:** la última construcción completa entró en las 2 horas reservadas. La ventana de 10:00 a 16:00 queda con 1 hora y 20 minutos de margen.
- **`AVISAR`:** tarda más. Hasta 3 horas y 20 minutos todavía entra, sin margen. Con más, la orquestadora agranda la ventana o cambia el día **antes** de avisar a quienes prueban.
- **`SIN DATO`:** avisar. No se inventa un número: se reserva lo que dice la tabla de tiempos, y se cierra a las 10:00 en punto.

**Por qué no se construye todo antes de cerrar.** Los servicios se compilan contra la base ya actualizada, y con la base nueva los servicios viejos rechazan transferencias. El guion hace las dos cosas juntas, con la entrada cerrada, y es el que se ensayó. Construir aparte y saltear ese paso sería un camino sin probar.

## Paso 2 · Frenar lo automático

El despliegue automático ya está en pausa desde `pase.sh cuentas`. Acá se confirma, y se pausa también el vigía.

<!-- pase: cerrar | juez=frenado -->
```bash
systemctl disable --now aportaya-autodespliegue.timer
systemctl disable --now aportaya-vigia.timer 2>/dev/null; mkdir -p vigia respaldos && touch vigia/mantenimiento
systemctl is-active aportaya-autodespliegue.service aportaya-autodespliegue.timer
pgrep -af 'GradleDaemon|gradlew'
df -BG /var/lib/docker
```

Tiene que salir: dos veces `inactive`, ningún proceso de Gradle, y al menos 40 GB libres.

**Para que la app web de TEST ofrezca «Simular carga».** El guion `/opt/aportaya/bin/construir-movil-web.sh` no está en el
repositorio. Abrirlo y, en la línea que dice `docker build`, agregar `--build-arg PAGOS_DE_PRUEBA=true`. Comprobar:

<!-- pase: preparar | dice=^1$ -->
```bash
grep -c 'PAGOS_DE_PRUEBA=true' /opt/aportaya/bin/construir-movil-web.sh
```

Tiene que salir: `1`.

**Cómo se simulan una carga y un retiro en TEST** (E5; no mueve plata de verdad):

- **Desde la app, solo lo propio:** pedir la recarga y tocar «Simular pago», o pedir el retiro y simular la respuesta del banco. Hace falta la app compilada para pruebas.
- **Desde el backoffice:** hoy, solo cuotas. Con #1023, también recargas y retiros de otras personas, en Operación → Recargas y retiros → Pagos simulados. E5 lo probó en local con el servicio real, no en el servidor de TEST.

## Paso 2-B · Mirar la base (no cambia nada)

<!-- pase: preparar | info -->
```bash
sql -c "SELECT current_user AS usuario, rolsuper AS superusuario, rolbypassrls AS bypassrls, rolcreaterole AS crea_roles, rolcreatedb AS crea_bases FROM pg_roles WHERE rolname = current_user" | tee respaldos/permisos-antes-del-pase.txt
docker inspect -f 'init={{.HostConfig.Init}} control={{json .Config.Healthcheck}}' $PG
```

- Queda anotado en `respaldos/permisos-antes-del-pase.txt` qué permisos tenía el usuario antes de empezar.
- **Usuario:** `superusuario` o `bypassrls` tiene que decir `t`. Si las dos dicen `f`, **parar**: la base rechazaría las semillas, no se podrían
  asignar roles y ningún cliente nuevo quedaría activo. No hace falta dar superusuario: alcanza con que quien administra PostgreSQL corra `ALTER ROLE <usuario> BYPASSRLS`.
- Anotar si el usuario es superusuario y decírselo a la orquestadora. En TEST se acepta; **en producción el dueño del esquema no puede serlo** (`RIESGOS-MAIN.md`, sección 8).
- **`crea_bases`** tiene que decir `t`, o `superusuario` decir `t`: el esquema nuevo se compara contra una base vacía que crea y borra. Si no, **parar**: `ALTER ROLE <usuario> CREATEDB`.
- **Control de salud:** si `init` no dice `true` y el `Timeout` es de `3000000000` o menos, hay riesgo de que
  PostgreSQL se reinicie solo si la base queda bloqueada unos segundos. El paso 4-B lo corrige: no se puede saltear.

## Paso 3 · Mirar los datos (no cambia nada)

<!-- pase: preparar | juez=datos -->
```bash
sql <<'Q'
SELECT 'politicas de recargo que frenan el pase' AS que, count(*) FROM aportes.politica_mora
 WHERE tipo_recargo = 'DIARIO_COMPUESTO' OR (tipo_recargo = 'PORCENTUAL' AND valor_recargo > 3)
UNION ALL SELECT 'mensajes en cola que podrian salir', count(*) FROM notificaciones.cola_envio
UNION ALL SELECT 'asientos descuadrados', count(*) FROM (SELECT 1 FROM nucleo_financiero.movimiento_contable
 GROUP BY asiento_id, moneda HAVING sum(debe) <> sum(haber)) x
UNION ALL SELECT 'rescates de inversion viejos', count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'RESCATE_INVERSION' AND orden_inversion_id IS NULL AND estado = 'APLICADA'
UNION ALL SELECT 'creditos de rescate pendientes con el importe viejo', count(*) FROM inversiones.instruccion_libro i JOIN inversiones.comprobante_inversion c ON c.origen_id = i.origen_id
 WHERE i.tipo = 'ACREDITAR' AND i.estado = 'PENDIENTE' AND i.monto > c.principal
UNION ALL SELECT 'cuentas de desarrollo con datos reales', count(*) FROM identidad.usuario WHERE codigo_publico IN ('USR000090','USR000091') AND correo NOT LIKE '%@example.com'
UNION ALL SELECT 'representantes de negocio sin rol', count(*) FROM publicidad.representante_socio_comercial WHERE estado = 'ACTIVO' AND rol IS NULL
UNION ALL SELECT 'comprobantes de publicidad repetidos', count(*) FROM (
 SELECT 1 FROM publicidad.factura_publicidad WHERE factura_electronica_id IS NOT NULL GROUP BY factura_electronica_id HAVING count(*) > 1
 UNION ALL SELECT 1 FROM erp.cuenta_por_cobrar WHERE origen_tipo = 'FACTURA_PUBLICIDAD' GROUP BY origen_id HAVING count(*) > 1) y
UNION ALL SELECT 'cuotas acreditadas por un aviso que no confirmaba el pago', count(DISTINCT h.pago_id) FROM aportes.webhook_pasarela w JOIN aportes.historial_estado_webhook h ON h.webhook_id = w.id
 WHERE h.estado_nuevo = 'PROCESADO' AND h.pago_id IS NOT NULL AND w.evento IS DISTINCT FROM 'pago.acreditado'
UNION ALL SELECT 'tarifas cargadas, sin la de entrega', count(*) FROM tarifas.concepto_tarifa c JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id
 WHERE h.codigo <> 'ENTREGA_FONDO_ACREDITADA' AND (COALESCE(c.valor_porcentual, 0) > 0 OR COALESCE(c.valor_fijo, 0) > 0
  OR EXISTS (SELECT 1 FROM tarifas.regla_tarifa r WHERE r.concepto_tarifa_id = c.id AND (COALESCE(r.valor_porcentual, 0) > 0 OR COALESCE(r.valor_fijo, 0) > 0)));
Q
sql -tAc "SELECT 'entregas sin asiento: ' || count(*) FROM entregas.entrega_fondo e WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA') AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = e.id)" | tee respaldos/entregas-sin-asiento.txt
N=$(docker ps --format '{{.Names}}' | grep ^nucleo-financiero- | head -1)
echo "asientos=$(docker exec $N printenv CONSUMO_DE_ASIENTOS_HABILITADO 2>/dev/null) socios=$(docker exec $N printenv CONSUMO_DE_SOCIOS_HABILITADO 2>/dev/null)"
sql -tAc "SELECT 'personas con rol CONTABILIDAD: ' || count(DISTINCT a.usuario_id) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
 JOIN identidad.usuario u ON u.id = a.usuario_id WHERE r.codigo = 'CONTABILIDAD' AND a.revocada_en IS NULL AND u.estado = 'ACTIVO'"
```

Tiene que salir: `0` en todas (las entregas sin asiento solo se anotan, y se avisa a Contabilidad si hay), `asientos=true socios=true`, y `2` personas de contabilidad o más. Si alguna no da `0`:

| Fila | Qué hacer |
|---|---|
| Políticas de recargo | **Parar.** Es una decisión de negocio |
| Mensajes en cola | Con el despacho **ya encendido** en `notificaciones`, es trabajo normal: dice `AVISAR` con la cantidad y **no se carga nada** (cargarlo en `false` dejaría a TEST sin avisos). Si está apagado o no se puede leer, dice `PARAR`: cargar `NOTIFICACIONES_DESPACHO_HABILITADO=false` en Coolify y avisar, porque el código nuevo prende el envío y podrían salir avisos viejos |
| Asientos descuadrados | **Parar.** Hay que explicarlo antes de tocar nada |
| Rescates de inversión viejos (los que no dicen su orden: desde R-BIL-39 todo rescate la dice), o créditos pendientes con el importe viejo | **Parar.** Se resuelven uno por uno, con dos personas, siguiendo `docs/trabajo/2026-12-25-e11-rescate-de-inversion/evidencia/antes-de-desplegar.sql` (#1007) |
| Cuentas con datos reales | Seguir y avisar: se corrigen con un guion versionado, no a mano |
| Comprobantes de publicidad repetidos | **Parar.** El índice que lo impide no se podría crear. Los resuelve Contabilidad con E14, antes del pase |
| Cuotas acreditadas por un aviso que no confirmaba el pago | Seguir y avisar a E6 cuántas son. Se reversan por el camino normal, **nunca a mano** |
| Representantes sin rol | Seguir y anotar la cantidad: **dejan de entrar** hasta que alguien les asigne un rol desde Accesos. Hacerlo apenas termine el pase |
| Tarifas cargadas | **Parar** y avisar: no se carga ninguna antes del arreglo de comisiones. La de la entrega de turno no cuenta: viene de fábrica |

- **El registro en el mayor, en este orden y sin saltear ninguno** (condiciones 19 y 28):
  1. La condición 28 está en el pase: lo dice «piezas del segundo factor». Sin ella, las comisiones se rechazan aunque el interruptor esté encendido.
  2. El conteo: «entregas sin asiento», arriba, y la consulta de devoluciones, abajo.
  3. El interruptor: cargarlo en `true` en Coolify, **sin redesplegar**. Empieza a regir con el despliegue del paso 6, ya con la 28 adentro.
  4. La comprobación, en el paso 7. Si había comisiones apartadas, antes se reprocesan en el paso 6-C.
  5. Lo que quede sin asentar porque Kafka ya no lo guarda. Anotarlo ahora y repetirlo en el paso 7:

<!-- pase: preparar | info -->
```bash
atrasados() { texto guia consultas/asientos-atrasados.sql | sql -X; }
atrasados | tee respaldos/asientos-atrasados-antes.txt
```

  Antes del pase puede dar filas: la mayoría se asienta sola al encender el interruptor.
- **Avisar a Contabilidad, y hacer el pase antes del 31 de diciembre si se puede:** lo de diciembre que se asiente en enero queda en enero.
- `asientos=false`: **ponerla en `true` en Coolify, en ese orden. Es obligatorio en TEST** (condición 19). Con `false`, las entregas, las coberturas y las comisiones no llegan al mayor. Al encenderla:
  - Se asientan solas, una sola vez, también las atrasadas. **Aparecen de golpe y con la fecha de ese día**, no con la del hecho: algo de noviembre asentado en enero queda en enero. El total es correcto; el mes, no.
    Avisar antes a Contabilidad (confirmado por E15; #1075 no lo cambia).
  - **No cerrar ningún mes** hasta que terminen de entrar y Contabilidad los haya mirado.
  - Las entregas y las coberturas mueven también la billetera del grupo: los saldos de los grupos pueden cambiar.
  - Solo entra lo que Kafka todavía guarda (7 días, si nadie cambió ese plazo). Lo más viejo no se asienta solo: queda contado en «entregas sin asiento». Los servicios guardan
    esos hechos sin borrarlos, así que se van a poder volver a publicar con una herramienta que escribe T1. **No cambiar esos registros a mano en la base, ni cargar
    un asiento manual por ellos**: si después se procesa el hecho, se cuenta dos veces.
  - **Si `asientos=false` y el conteo de entregas sin asiento no da `0`, no empezar** y avisar a la orquestadora: hace falta esa herramienta, ya ensayada. Si da `0`, no hace falta para TEST.
- **Devoluciones del fondo y comisiones devueltas**, siempre antes de encender. La del fondo mueve la billetera de cada persona; la comisión devuelta escribe solo en el mayor:

  <!-- pase: preparar | juez=devoluciones | reservado -->
  ```bash
  devoluciones() { texto guia consultas/devoluciones-sin-aplicar.sql | sql -X; }
  ( umask 077; devoluciones | tee respaldos/devoluciones-antes.txt )
  ```

  - Si «esperan en total» no da `0`, **no encender**: Tesorería mira antes cuántas son y por cuánto en cada moneda.
  - Si alguna fila que empieza con «mal» no da `0`, **parar** y avisar a la orquestadora: ya hay algo que no cuadra.
- `socios=false`: **ponerla en `true` en Coolify antes de desplegar.** La versión nueva no arranca con `false` y los asientos encendidos (condición 30, a propósito). Con el código nuevo y `false`, el servicio de dinero
  no arranca. Avisar a la orquestadora que estaba apagada: hay compras y retiros de negocios sin asiento. Contarlos así, antes y un día después del
  pase; si después del pase quedan, avisar a E15:

  <!-- pase: preparar | info -->
  ```bash
  sql <<'Q'
SELECT t.tipo, count(*) FROM nucleo_financiero.transaccion_billetera t
 WHERE t.asiento_contable_id IS NULL AND t.estado IN ('APLICADA','REVERSADA')
   AND EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m JOIN nucleo_financiero.cuenta_billetera b ON b.id = m.cuenta_billetera_id
                WHERE m.transaccion_id = t.id AND b.tipo = 'SOCIO_COMERCIAL')
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_id = t.id) GROUP BY 1;
Q
  ```

  Los reversos pueden aparecer aunque estén bien.
- Menos de 2 personas de contabilidad: seguir y avisar. Una sola no puede crear y aprobar una orden de compra.

**Administradores y altas del personal:**

<!-- pase: preparar | juez=admins -->
```bash
sql <<'Q'
SELECT r.codigo AS rol, count(DISTINCT u.id) AS personas_activas, count(DISTINCT u.id) FILTER (WHERE a.otorgada_en > now() - interval '30 days') AS altas_de_30_dias
  FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id JOIN identidad.usuario u ON u.id = a.usuario_id
 WHERE a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND u.estado = 'ACTIVO' AND a.ambito = 'GLOBAL' GROUP BY 1 ORDER BY 1;
Q
```

- **Hacen falta al menos 2 administradores activos.** Con uno solo, después del pase no se podrán dar roles de riesgo alto. **Parar** y avisar.
- Una persona de Sistemas revisa la lista: cada rol alto tiene que ser de alguien conocido. Si alguno no lo es, **parar** y avisar, sin escribir nombres en un chat.

**Grupos con plata que ya se entregó.** Guardar el resultado antes del pase. Incluye las coberturas del fondo:

<!-- pase: preparar | info -->
```bash
( umask 077; texto pase despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql | sql -X > respaldos/grupos-antes-del-pase.txt ); grep -c . respaldos/grupos-antes-del-pase.txt; tail -3 respaldos/grupos-antes-del-pase.txt
```

Tiene que salir: tres listas, cada una con su cantidad de filas, y `ROLLBACK` al final. Si hay filas, seguir y avisar **cuántas**. No copiar el
archivo a un chat ni al repositorio: tiene importes. Contabilidad lo revisa después del pase (paso 8-B).

**Participantes con la cuenta suspendida** (condición 70). Solo cuenta, sin decir quiénes:

<!-- pase: preparar | juez=uno -->
```bash
sql -tAc "SELECT count(*) FROM identidad.usuario u WHERE u.estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD') AND u.eliminado_en IS NULL AND u.codigo_publico NOT LIKE 'SVC%' AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id)"
```

Tiene que dar `0`, o `1` si es la persona de prueba de T2. Si hay más, el pase sigue, pero avisar cuántas a la orquestadora y a E17. Y cuántas personas tienen hoy el rol que las suspende:

<!-- pase: preparar | juez=uno -->
```bash
sql -tAc "SELECT count(DISTINCT a.usuario_id) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE r.codigo = 'FRAUD_ANALYST' AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())"
```

Se espera `0`, o `1` con la persona de prueba de T2. Si hay más, avisar a la orquestadora; no quitar el rol sin su respuesta.

**Compras con el plazo cumplido** (condición 250). **Ningún pase a TEST sale sin la 250** (R1), porque el marketplace nuevo (#1178) la necesita. Al desplegar, las reservas de saldo vencidas se liberan solas y la plata vuelve a estar disponible para quien compró. No mueve plata entre cuentas ni crea asientos. Dos cuentas, solo lectura:

<!-- pase: preparar | seguir | reservado -->
```bash
de_d1() { texto guia "consultas/$1.sql" | sql -X "${@:2}"; }
vencidas() { de_d1 compras-con-plazo-cumplido "$@"; }
sin_pagar() { de_d1 entregas-sin-pagar "$@"; }
vencidas | tee respaldos/compras-vencidas-antes.txt; sin_pagar | tee respaldos/entregas-sin-pagar-antes.txt
n=$(vencidas -tA -F'|' | awk -F'|' '$1 == 1 {v=1} $2 == "t" {n += $6} END {print v ? n+0 : "sin leer"}'); m=$(sin_pagar -tA -F'|' | awk -F'|' '$1 == 1 {v=1; n += $4} END {print v ? n+0 : "sin leer"}')
echo "se van a liberar: $n · entregadas sin pagar: $m"
if [ "$n" = 'sin leer' ] || [ "$m" = 'sin leer' ]; then echo PARAR; else echo SEGUIR; fi
```

- Las dos cantidades se anotan y se avisan a la orquestadora, a E1 y a E3. `se_suelta` en `t`: las libera el sistema, hasta 200 por minuto. En `f`: quedan para que las mire una persona.
- **Siempre se despliega apagado** (condición de R7), aunque las dos den `0`. Antes de desplegar, cargar en Coolify `APORTAYA_RETENCION_VENCIMIENTO_CRON` con el valor `-`. Se enciende en el paso 7, y **el pase no se cierra con eso apagado**.
- **Error de división por cero, o `PARAR`:** el usuario de la base no ve todas las filas. No sirve: volver al paso 2-B.
- No copiar los archivos a un chat: tienen importes.

**Descargos ya aceptados** (condición 261). Al desplegar, el sistema también los trata. Solo lee, y da error si el rol no ve todas las filas:

<!-- pase: preparar | seguir -->
```bash
descargos() { texto pase despliegue/diagnosticos/recargos_de_descargos_aceptados.sql | sql -X "$@"; }
( umask 077; descargos > respaldos/descargos-antes-del-pase.txt 2>&1 ); grep -q '^ROLLBACK' respaldos/descargos-antes-del-pase.txt && echo SEGUIR || echo "PARAR: no se pudo leer"
```

Mirar el archivo y anotar las cantidades de `SE_ANULA`, `PARA_TESORERIA` y `ESPERA_UN_PAGO`; si no aparecen, son cero. **No copiarlo a un chat:** tiene importes.

**Inversiones vivas** (condición 270). Con el pase, **invertir de nuevo** se rechaza hasta que Contabilidad defina la cuenta. **Rescatar sigue funcionando** (ADR-094). Cuenta lo que quedó sin terminar; solo lee:

<!-- pase: preparar | seguir -->
```bash
v=$(de_d1 inversiones-vivas -tA -F'|' | awk -F'|' '$1 == 1 {print $2 + $3 + $4; v=1} END {if (!v) print "sin leer"}'); case "$v" in 0) echo SEGUIR;; 'sin leer') echo "PARAR: no se pudo leer";; *) echo "AVISAR Y SEGUIR: $v";; esac
```

Con `AVISAR Y SEGUIR`, avisar la cantidad **antes del pase** a la orquestadora, a E15 y a E11. **No se toca ninguna.** Con `PARAR`, el usuario de la base no ve todas las filas: volver al paso 2-B.

**Administradores sin ficha de personal** (E13). Lo que pida uno de ellos no lo podría aprobar nadie. Solo lee, y no muestra personas:

<!-- pase: preparar,abrir | seguir -->
```bash
siembra_de_administradores() { docker exec coolify php artisan tinker --execute='$v=(string)(\App\Models\Application::find(13)?->environment_variables()->where("is_preview",false)->where("key","IDENTIDAD_SIEMBRA_OPERADORES")->first()?->value); echo (str_contains($v,"SUPER_ADMIN=") && str_contains($v,"ADMIN_PLATAFORMA=")) ? "CARGADA" : "FALTA";' < /dev/null 2>/dev/null | grep -q CARGADA; }
fichas() { local v; v=$(de_d1 administradores-sin-ficha -tA -F'|' | tail -1); case "$v" in [1-9]*'|0') echo "SEGUIR ($v)";; '6|4') echo "SEGUIR: 6|4, los dos nuevos tienen ficha; las cuatro viejas quedan asi por decision del dueno (30/12)";; [1-9]*'|'[1-9]*) if [ "${v%|*}" = "${v#*|}" ] && [ ! -e pase/estado/base-tocada ] && siembra_de_administradores; then echo "SEGUIR: $v sin ficha; las dos cuentas nuevas nacen con el despliegue. En «abrir» se vuelve a exigir"; return; fi; echo "PARAR: administradores|sin ficha = $v$([ "${v%|*}" = "${v#*|}" ] && echo ", NINGUNO TIENE")";; *) echo "PARAR: no se pudo leer";; esac; }
fichas
```

Decisión del dueño (2026-12-30): se instala y se crean dos administradores nuevos con la siembra. Antes de tocar la base, `SEGUIR` si `IDENTIDAD_SIEMBRA_OPERADORES` ya trae los dos; en `abrir` tienen que existir con su ficha.

Desde el primer pase los dos nuevos existen con su ficha: `6|4` es el estado aceptado (las cuatro cuentas viejas siguen igual hasta comprobar que los nuevos entran). Cualquier otra cantidad sin ficha frena.

Con `PARAR`, avisar a la orquestadora y a E13 **antes** del pase. **No se carga la fila a mano en la base.** Una cuenta que ya existe no se completa desde ninguna pantalla: esa persona se da de alta de nuevo en «Usuarios internos», con otro correo y otro teléfono; otra persona aprueba su cargo; y **recién después** se le revoca el rol a la cuenta vieja. Nunca al último administrador.

**Si no hay ningún administrador con ficha** (los dos números son iguales), nadie puede aprobar el alta y por pantalla no hay salida. En TEST la da la siembra: agregar a `IDENTIDAD_SIEMBRA_OPERADORES` **dos** cargos de administrador, `SUPER_ADMIN` y `ADMIN_PLATAFORMA`, con correos que no tengan cuenta, y redesplegar `identidad`. Crea las dos cuentas con su ficha y su cargo, sin pedir aprobación, y les manda la invitación. Si el registro dice `CORREO_NO_SALIO`, arreglar el correo, esperar cinco minutos y reiniciar `identidad`: la vuelve a mandar. Cuando las dos entraron (paso 7-C), una aprueba lo que pide la otra, y recién ahí se revocan las viejas. Ensayado con el servicio real. En producción la siembra no corre: ver `RIESGOS-MAIN.md`, sección 29.

**Expedientes de medidas sobre cuentas, abiertos.** Solo lee, y da cantidades:

<!-- pase: preparar | seguir -->
```bash
expedientes() { local v; v=$(de_d1 expedientes-de-medida-abiertos -tA -F'|' | grep '|'); echo "$v"; case "$v" in 'total|0'*) echo SEGUIR;; 'total|'[1-9]*) echo "PARAR: avisar a la orquestadora";; *) echo "PARAR: no se pudo leer";; esac; }
expedientes
```

Con `PARAR`, avisar la cantidad a la orquestadora **antes de seguir**. No tocar ninguno.

**Catálogo de impuestos** (condición 303). Solo lee. Lo corre `preparar`, a la mañana.

<!-- pase: preparar | sin=PARAR -->
```bash
impuestos() { # antes <ref del pase>, o despues
  local arregla=0
  [ "$1" = antes ] && git -C repo cat-file -e "$2:sql/15_infra/correccion_303_semillas_sin_repetidos.sql" 2>/dev/null && arregla=1
  texto guia consultas/impuestos-vigentes.sql | sql -qtA -F'|' | awk -F'|' -v arregla=$arregla '{print} /^vigentes/ {n++; if ($2<1 || ($2>1 && !arregla)) m++; else if ($2>1) a++} /^codigos distintos/ {d++; if ($2!=0) m++} /por revisar/ {c++; if ($2!=0) a++} END {print (!n || d!=1 || c!=2 || m) ? "PARAR" : a ? "AVISAR" : "SEGUIR"}'
}
impuestos antes "$PASE" | tee respaldos/impuestos-antes.txt
```

Se espera `1` en cada `vigentes`, y `0` en `codigos distintos a la vez` y en las dos `por revisar`. `sin comprobar` se anota.

- **`PARAR`:** no empezar ni cerrar ningún día. Avisar a F1, a E13 y a Contabilidad, con lo que muestra. Si `codigos distintos a la vez` no da `0`, Contabilidad contesta por escrito antes de cerrar TEST.
- **`AVISAR`:** se puede seguir, sin cerrar ningún día. Pasarle las cantidades a la orquestadora y a Contabilidad.
- **Nadie corrige nada a mano.** Guardar las dos salidas: se comparan después.

En el paso 7-I se repite, antes de cerrar días.

**Control previo del libro** (condición 270). Solo lee, y da cantidades. Los dos guiones de E15 esperan el visto de R1 y R7: **sin ese visto, no empezar**.

<!-- pase: preparar | juez=libro -->
```bash
libro() { texto pase "docs/operacion/control-previo-del-libro$1.sql" | sql -X 2>&1; }
libro | tee respaldos/libro-antes-del-pase.txt
```

| Línea | Qué hacer |
|---|---|
| `por_agregar` | Anotarla. La completa el paso 7-I |
| `inversiones_y_rescates` | Si no da `0`, avisar antes del pase y no tocar nada. No es un error: espera la cuenta de Contabilidad |
| `compras_a_negocios`, `los_demas` | Tienen que dar `0`. La única excepción es `los_demas` en `13` con los datos de demostración, si abajo también sale `13`. Con cualquier otro número, **PARAR** y pasárselo a E15. Excepción del dueño (2026-12-30): `los_demas` en `1`, solo si es la recarga de prueba del 8 de diciembre; se instala, y **no se cierra ningún día contable** hasta que Contabilidad la regularice |

```bash
sql -tAc "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia LIKE 'demo-%' AND asiento_contable_id IS NULL AND estado IN ('APLICADA', 'REVERSADA') AND tipo IN ('APORTE_A_GRUPO', 'COBERTURA_GARANTIA', 'ENTREGA_DE_FONDO')"
```

**Días ya cerrados** (condición 238). Solo lee, y separa los de la semilla de demostración de los que cerró una persona:

<!-- pase: preparar | seguir -->
```bash
v=$(de_d1 dias-cerrados -tA -F'|' | tail -1); echo "de la semilla|de una persona = $v"; case "$v" in [0-9]*'|0') echo SEGUIR;; [0-9]*'|'*) echo PARAR;; *) echo "PARAR: no se pudo leer";; esac
```

Con `PARAR`, avisar a la orquestadora y a E15 cuántos son, antes de tocar el esquema. No borrarlos. Los de la semilla se anotan: `12|0` es lo normal en una base con datos de demostración, y el paso 8-C-bis sigue desde el día siguiente al último cerrado.

**Reembolsos que figuran pagados y no volvieron a ninguna billetera:**

<!-- pase: preparar | dice=ROLLBACK -->
```bash
( umask 077; texto guia consultas/reembolsos_ejecutados_sin_devolver.sql | sql -X > respaldos/reembolsos-antes-del-pase.txt ); tail -4 respaldos/reembolsos-antes-del-pase.txt
```

Tiene que salir: `(0 rows)` y `ROLLBACK`. Si hay filas, el pase sigue, pero **avisar cuántas son, sin importes**: el código nuevo no las arregla solo y E15
prepara cómo devolverlas. Un reembolso de los últimos minutos puede estar en camino. Este archivo tampoco se copia.

**Reversos de cuotas que entraron por QR** (condición 38). Una cantidad, que se compara después del pase:

<!-- pase: preparar | dice=ROLLBACK -->
```bash
( umask 077; texto guia consultas/reversos-de-cuotas-por-qr.sql | sql -X > respaldos/reversos-qr-antes.txt ); cat respaldos/reversos-qr-antes.txt
```

Tiene que terminar en `ROLLBACK`. Si no es `0`, el pase sigue; avisar la cantidad.

**Personas que pidieron irse de un grupo y siguen activas** (consulta de T1):

<!-- pase: preparar | info -->
```bash
git -C repo fetch -q origin "$GUIA"
texto guia consultas/retiros-que-siguen-activos.sql | sql -X
```

`participantes_visibles` tiene que ser mayor que 0; si da 0, faltan permisos y el resto no sirve. Si `participantes_afectados` da 0, no hay nada que
hacer. Si no, **el pase sigue**, pero hay que guardar la lista y avisar: cada caso lo decide una persona. Repetir el pedido de retiro no sirve,
y no se corrige a mano en la base.

**Cuentas con datos de registro inválidos** (consulta de E17):

<!-- pase: preparar | info -->
```bash
( umask 077; texto pase despliegue/diagnosticos/altas_con_datos_invalidos.sql | sql -X > respaldos/altas-invalidas.txt ); sed '/identificadores internos/,$d' respaldos/altas-invalidas.txt; tail -1 respaldos/altas-invalidas.txt
```

Tiene que salir: `ROLLBACK` al final. Muestra solo cantidades; la lista queda en el servidor y no se copia. Si hay cantidades, el pase sigue: avisar a Cumplimiento
**cuántas** y de qué tipo.

**Grupos terminados, retiros y devoluciones** (consultas de E11):

<!-- pase: preparar | info -->
```bash
( umask 077; texto pase docs/trabajo/2026-12-25-e11-ciclo-termina/evidencia/antes-de-desplegar.sql | sql -X > respaldos/grupos-terminados-antes.txt ); grep -cE '^\(0 (rows|filas)\)' respaldos/grupos-terminados-antes.txt; tail -3 respaldos/grupos-terminados-antes.txt
```

Son ocho consultas. **El pase sigue en todos los casos**; lo que cambia es qué no se hace después:

| Consulta con filas | Qué hacer |
|---|---|
| 1, 2 y 7 | Es lo esperado. Se corrige en el paso 8-C |
| 3 | No hacer el paso 8-C, y avisar a E11 |
| 4 | Esas personas ya cobraron: no pagarles la devolución que se les anunció. Avisar a E11 |
| 5 | No pagar a mano. Guardar la lista |
| 6 | Se calcularon mal. Avisar a E11: se revisan una por una |
| 8 | No cobrarles ni sancionarlos por esas cuotas |

**Pago automático ya activado** (E1):

<!-- pase: preparar | info -->
```bash
sql -tAc "SELECT count(*) FROM aportes.preferencia_pago_automatico WHERE activo"
```

Si no da `0`, avisar cuántas. Hoy figura encendido y no cobra nada. Con #1040 se apaga solo a las 00:30; ese día hay que correr la segunda consulta de
`docs/operacion/pago-automatico-apagado.md`, que muestra si alguna quedó debiendo. **A esas personas hay que avisarles por otro medio.**

**Entregas ya pagadas sin fecha ni monto** (condición 304). El pase las completa solo, al aplicar el esquema, con los datos de su orden de pago confirmada. No toca las demás. Solo lee, y da cantidades:

<!-- pase: preparar | juez=entregas304 -->
```bash
( de_d1 entregas-pagadas-sin-datos | tee respaldos/entregas-304-antes.txt ) 2>&1
```

| Dice | Qué hacer |
|---|---|
| `se completan solas` | Nada. Es la cantidad que va a cambiar |
| `ya tienen fecha y monto` | Nada |
| `quedan como estan: avisar` | No tienen un pago confirmado. El pase no las toca: pasarle la cantidad a la orquestadora y a Tesorería |
| `el proveedor pago y la entrega dice otra cosa` | Lo mismo: la mira una persona |
| `PARAR` | **Parar** y avisar: hay más de un pago confirmado para la misma entrega |

**Movimientos repetidos.** El pase impide que una entrega o una cobertura salga dos veces. Si ya hay alguna repetida, el cambio de la base falla a mitad:

<!-- pase: preparar | dice=[(]0 rows[)] -->
```bash
sql -X <<'Q' | tee respaldos/repetidos-antes-del-pase.txt
SET row_security = off;
SELECT tipo, count(*) AS origenes_repetidos, sum(n) AS movimientos, string_agg(origen_id::text, ' ' ORDER BY origen_id) AS origenes
  FROM (SELECT tipo, origen_id, count(*) AS n FROM nucleo_financiero.transaccion_billetera
         WHERE tipo IN ('ENTREGA_DE_FONDO', 'COBERTURA_GARANTIA') AND origen_id IS NOT NULL
         GROUP BY 1, 2 HAVING count(*) > 1) r GROUP BY 1 ORDER BY 1;
Q
```

Tiene que salir `(0 rows)`. Si hay filas, **parar**: no borrar ni corregir nada a mano. Se avisa a la orquestadora con esta salida. Un contra-asiento corrige la plata pero no
alcanza para seguir: E15 tiene que preparar un cambio antes. Si da error de permisos, quien consulta no ve todas las filas: resolver primero el paso 2-B.

**Transferencias viejas a un grupo.** Antes se podía transferir a un grupo sin decir qué cuota se pagaba. Es una lista para Tesorería y no frena el pase. Tiene importes:
queda en el servidor.

<!-- pase: preparar | info -->
```bash
( umask 077; sql -X <<'Q' > respaldos/transferencias-a-grupos.txt
SET row_security = off;
SELECT t.id AS transferencia_id, t.transaccion_id, d.grupo_id, d.tipo AS billetera_que_recibio, t.cuenta_billetera_origen_id,
       t.obligacion_id AS cuota_que_decia_pagar, t.monto, t.moneda, t.estado, t.ejecutada_en
  FROM nucleo_financiero.transferencia_p2p t JOIN nucleo_financiero.cuenta_billetera d ON d.id = t.cuenta_billetera_destino_id
 WHERE d.grupo_id IS NOT NULL ORDER BY t.ejecutada_en, t.id;
Q
); tail -2 respaldos/transferencias-a-grupos.txt
```

Muestra solo cuántas hay. Avisar la cantidad a Tesorería.

**Retiros sin terminar.** Hasta ahora nadie los mandaba a pagar y el saldo quedaba retenido:

<!-- pase: preparar | juez=retiros -->
```bash
sql -X <<'Q' | tee respaldos/retiros-antes-del-pase.txt
SELECT o.estado, c.tipo AS billetera, o.moneda, count(*) AS cuantos, min(o.solicitada_en)::date AS desde,
       count(*) FILTER (WHERE o.retencion_id IS NULL) AS sin_retencion
  FROM nucleo_financiero.orden_retiro o JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
 WHERE o.estado IN ('AUTORIZADA', 'EN_PROCESO') GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;
Q
```

- Con `RETIRO_DESEMBOLSO_MODO=prueba`, a los 30 segundos de arrancar los de billetera `USUARIO` pasan solos a `EN_PROCESO` y esperan que alguien
  marque el pago simulado. No sale plata de verdad. Si hay alguno, avisar a quién pertenece **antes** del pase.
- `sin_retencion` tiene que ser `0`. Si no, **parar** y avisar.

**Expedientes de mora.** Hoy el plazo corre aunque no conste que la persona recibió el aviso. Antes del pase no existe ninguna constancia, así que
todos los firmes quedaron firmes sin ella:

<!-- pase: preparar | info -->
```bash
sql -X <<'Q' | tee respaldos/expedientes-antes-del-pase.txt
WITH e AS (
  SELECT r.id, r.fecha_limite_subsanacion AS limite, d.estado AS descargo, d.resuelto_en, a.estado AS apelacion,
         coalesce((SELECT h.estado_nuevo FROM garantia.historial_estado_incumplimiento h WHERE h.registro_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), r.estado) AS estado
    FROM garantia.registro_incumplimiento r
    LEFT JOIN LATERAL (SELECT estado, resuelto_en FROM garantia.descargo_participante WHERE registro_id = r.id ORDER BY presentado_en DESC LIMIT 1) d ON true
    LEFT JOIN LATERAL (SELECT x.estado FROM garantia.apelacion_sancion x JOIN garantia.sancion s ON s.id = x.sancion_id WHERE s.registro_id = r.id ORDER BY x.presentada_en DESC LIMIT 1) a ON true
), f AS (
  SELECT id, CASE
      WHEN estado IN ('SUBSANADO','CASTIGADO_INCOBRABLE','ANULADO_POR_ERROR','PRESCRITO') OR apelacion = 'ACEPTADA' THEN 'cerrado'
      WHEN apelacion = 'RECHAZADA' THEN 'FIRME'
      WHEN apelacion IN ('PRESENTADA','ADMITIDA','EN_REVISION') THEN 'abierto'
      WHEN descargo IS NULL THEN CASE WHEN now() > limite THEN 'FIRME' ELSE 'abierto' END
      WHEN descargo = 'ACEPTADO' THEN 'cerrado'
      WHEN descargo = 'RECHAZADO' THEN CASE WHEN now() > resuelto_en + interval '5 days' THEN 'FIRME' ELSE 'abierto' END
      ELSE 'abierto' END AS situacion
    FROM e)
SELECT situacion, count(*), CASE WHEN situacion = 'FIRME' THEN string_agg(id::text, ' ' ORDER BY id) END AS expedientes FROM f GROUP BY 1 ORDER BY 1;
Q
```

- `abierto`: anotar cuántos son. Después del pase reciben aviso y plazo nuevo (cuando entren los arreglos de E12 y E4).
- `FIRME`: pasarle la lista a Riesgos. **No sancionar, cobrar ni restringir a nadie por esos expedientes hasta que los revise.** La lista tiene
  solo identificadores.

**Tipo de cambio.** Dos cotizaciones, para dos cosas distintas:

<!-- pase: preparar | sin=PARAR -->
```bash
sql -X <<'Q' | tee respaldos/tipo-de-cambio-antes-del-pase.txt
WITH c(origen, destino, para, dias) AS (VALUES ('BOB', 'USD', 'toda operacion en bolivianos', NULL::int), ('USD', 'BOB', 'comisiones con tarifa en dolares', 5)),
u AS (SELECT c.*, t.fecha, t.fuente, t.tipo_cambio FROM c LEFT JOIN LATERAL (SELECT * FROM catalogo.tipo_cambio x
        WHERE x.moneda_origen = c.origen AND x.moneda_destino = c.destino AND x.fecha <= (now() AT TIME ZONE 'America/La_Paz')::date AND (c.dias IS NULL OR x.fuente = 'BCB')
        ORDER BY x.fecha DESC LIMIT 1) t ON true)
SELECT origen || ' a ' || destino AS par, para, tipo_cambio AS valor, fuente, fecha, CASE WHEN dias IS NULL THEN 'no vence sola' ELSE (fecha + dias)::text END AS vale_hasta,
       CASE WHEN fecha IS NULL AND dias IS NULL THEN 'PARAR: no hay ninguna'
            WHEN fecha IS NULL OR fecha + dias < (now() AT TIME ZONE 'America/La_Paz')::date THEN 'AVISAR: no hay vigente'
            WHEN fecha + dias <= (now() AT TIME ZONE 'America/La_Paz')::date + 1 THEN 'AVISAR: vence hoy o manana'
            ELSE 'SEGUIR' END AS que
  FROM u ORDER BY 1;
Q
```

- **`BOB a USD`** la usa el control de umbrales en cada movimiento de plata. Si dice `PARAR`, nadie podría mover plata. En TEST es un valor sintético, de fuente `MANUAL`, que se carga con
  `despliegue/ensayos/tipo_cambio_test.sh` (`despliegue/TEST.md`). **En producción ese guion no se usa**: va la cotización real, con su fuente (condición 102).
- **`USD a BOB`** la baja sola `tarifas` de la página del Banco Central, a las 8 y a las 12. Vale cinco días. Si dice `AVISAR`, el pase puede seguir, pero no se cobran comisiones con
  tarifa en dólares hasta que se cargue: avisar a quien opera `tarifas`.

**Ancho de las columnas de avisos.** Con menos de 255, hay teléfonos que no podrían recibir avisos:

<!-- pase: preparar | info -->
```bash
sql -tAc "SELECT table_name || '.' || column_name || ': ' || coalesce(character_maximum_length::text, 'sin tope') FROM information_schema.columns WHERE table_schema = 'notificaciones' AND (table_name, column_name) IN (('canal_vinculado', 'identificador'), ('envio_notificacion', 'destinatario'), ('lista_supresion', 'identificador')) ORDER BY 1" | tee respaldos/anchos-antes-del-pase.txt
```

Tienen que salir las tres, y se anota cuánto dicen. Si dicen `150` no frena: el esquema nuevo las ensancha. El paso 3-B compara **todas** las columnas de la base, y después del paso 6
las tres tienen que decir `255`.

**Retiros de grupos y reembolsos, si el pase trae el paquete de E11.** Solo leen. Van antes del esquema:

<!-- pase: preparar | juez=sin_aporte | reservado -->
```bash
texto pase docs/trabajo/2026-12-25-e11-retiro-con-cuota-vencida/evidencia/antes-de-desplegar.sql | sql -X | tee respaldos/devoluciones-antes.txt
texto pase docs/trabajo/2026-12-25-e11-reparto-del-cierre/evidencia/antes-de-desplegar.sql | sql -X | tee respaldos/reparto-antes.txt
```

- `reembolsos_sin_aporte` tiene que dar `0`. Si no, **parar** y avisar a E11.
- La segunda tabla es lo ya devuelto de más, por moneda. Sin filas, no hay nada. Con filas no frena: la lista va a Tesorería y lo resuelve una persona; nada se corrige solo.
- La tercera trae todos los turnos cobrados de antes. Importan solo las filas con `retirados` mayor que 0: esos grupos no se reparten solos, y los mira una persona.

**Avisar a Finanzas que no apruebe devoluciones durante el pase** (condición 135). Mientras el esquema es nuevo y `nucleo-financiero` todavía es el viejo, los reembolsos y los reversos se rechazan enteros, sin mover nada. Un reembolso ya aprobado que llegue en ese rato se reintenta un minuto y
queda apartado: **no se paga hasta reprocesarlo**, en el paso 7.

**Saldos contables, si el pase trae #1094.** Solo lee. No tiene que devolver filas; si devuelve, **parar** y avisar a E6 y a Contabilidad.

<!-- pase: preparar | dice=[(]0 rows[)] -->
```bash
texto pase despliegue/diagnosticos/saldos_contables_distintos_del_mayor.sql | sql -X
```

**Topes de retiro, si el pase trae #1095.** Desde el pase, **quien ya superó su tope no puede retirar hasta el día o el mes siguiente**. Correr la consulta «Contar antes» de `docs/operacion/cupo-de-retiros.md`
(la versión del pase) y guardar la salida en `respaldos/`. Si da más de cero, avisar a quien atiende reclamos antes de reabrir: no es
una falla. La persona ve `AP-CU40-02` (importe) o `AP-CU40-03` (cantidad), y el tope se renueva a la medianoche de La Paz.

**Tamaño de las tablas**, para E10. Son conteos aproximados, sin datos de nadie:

<!-- pase: preparar | info -->
```bash
sql -c "SELECT schemaname, relname, n_live_tup FROM pg_stat_user_tables WHERE n_live_tup > 1000 ORDER BY n_live_tup DESC LIMIT 60" | tee respaldos/tamanos.txt
```

**Gasto de publicidad pasado de su tope, si el pase trae #998.** Correr la consulta del punto 3 de `docs/operacion/facturacion-de-publicidad.md` (la versión del pase) con `sql -X`, y guardar la salida en
`respaldos/`, nunca en el repositorio: tiene importes. Va a Contabilidad. Si dice `query would be affected by row-level security`, **parar**: es el mismo permiso del paso 2-B.

**Nivel de identidad que se le pide al representante de un negocio, si el pase trae #977.** Lo decidió el usuario para TEST; sin esto nadie puede representar a un negocio:

<!-- pase: preparar | seguir -->
```bash
echo "el codigo del pase ya no lee SOCIOS_KYB_NIVEL_KYC_MINIMO: SEGUIR"
```

**Control de listas.** `CRIBADO_DOBLE_DISPONIBLE` queda en **`true`** en TEST: en `false`, la fuente aparece caída y nadie puede aprobar el alta de un negocio (leído en el código). `CRIBADO_DOBLE_REGISTROS` y las demás quedan como estén. `preparar` y `cerrar` frenan si no está en `true`. Los valores se anotan:

<!-- pase: preparar | info -->
```bash
grep -E '^CRIBADO_' respaldos/valores-de-test.txt | tee respaldos/cribado-antes.txt; echo SEGUIR
```

**`CRIBADO_LISTAS_SIMULADAS=true` sí se carga, solo en TEST:** el código la trae en `false`, y sin ella ningún alta de negocio termina. En producción, ninguna, nunca.

**Personas restringidas sin aviso, para Cobranzas, si el pase trae #1065.** Antes del pase la tabla de avisos puede no existir, así que se cuenta después (paso 7). Avisarle a Cobranzas: desde esta versión nadie queda restringido
por un expediente sin constancia de aviso. Quien ya lo estaba sigue así hasta que se le avise o abra su caso en la app; ahí empieza su plazo y la restricción se levanta sola, con motivo `R-GAR-21` y sin nombre
de nadie. No es un error.

**Mensajes apartados por error.** Las colas nunca se achican: lo que se compara es cuántos hay antes y después. Definir esto en la terminal, que se usa también en el paso 7:

<!-- pase: preparar | juez=colas -->
```bash
kaf() { docker exec aportaya-kafka "$@" --bootstrap-server kafka:9092 2>/dev/null; }
colas() { kaf kafka-get-offsets --topic 'aportaya\..*\.DLT' | awk -F: '{s[$1]+=$3} END {for (t in s) print t, s[t]}' | sort; }
sin_reprocesar() { local fin leido; fin=$(kaf kafka-get-offsets --topic "$1.DLT" | awk -F: 'NF==3 {s+=$3; n++} END {if (n) print s}'); leido=$(kaf kafka-consumer-groups --describe --group "reproceso-$1" | awk -v t="$1.DLT" '$2==t {s+=$4} END {print s+0}'); [ -n "$fin" ] && echo $((fin - leido)) || echo "PARAR: no pude leer la cola"; }
colas > respaldos/colas-antes.txt; wc -l < respaldos/colas-antes.txt; awk '$2 > 0' respaldos/colas-antes.txt; sin_reprocesar aportaya.aportes.reembolso_ejecutado; sin_reprocesar aportaya.tarifas.comision_devengada
```

Las dos últimas líneas son los reembolsos y las comisiones apartados que nadie reprocesó. Si la primera no es `0`, avisar a E11 antes de seguir. La segunda se anota: se reprocesa en el paso 6-C.

**Cuotas pagadas cuya plata ya volvió** (condición 172, de E11). Solo lee, y corre sobre lo que hoy tiene TEST. Repetirla después del pase:

<!-- pase: preparar | info | reservado -->
```bash
( umask 077; texto pase docs/trabajo/2026-12-25-e11-retiro-con-cuota-vencida/evidencia/cuotas-pagadas-con-la-plata-devuelta.sql | sql -X | tee respaldos/cuotas-172-antes.txt )
```

Con filas no frena: es plata que le falta a un grupo, y la resuelve Tesorería. Nada se corrige solo.

**Reversos de cuotas que ya se deshicieron** (condición 178, de E11). También solo lee, y se repite después del pase:

<!-- pase: preparar | info | reservado -->
```bash
( umask 077; texto pase docs/trabajo/2026-12-25-e11-reversar-un-reverso/evidencia/reversos-de-cuotas-deshechos.sql | sql -X | tee respaldos/reversos-178-antes.txt )
```

Sin filas, no hay ninguno. Con filas no frena el despliegue: avisar a Tesorería y a E11, para que una persona mire cada caso.

**Reversos deshechos, de cualquier movimiento** (de R5; incluye los de cuotas). Solo lee y da cantidades. Se corre antes del pase:

<!-- pase: preparar | info | reservado -->
```bash
git -C repo fetch -q origin "$GUIA"
( umask 077; texto guia consultas/reversos-deshechos.sql | sql -X | tee respaldos/reversos-deshechos-antes.txt )
```

Sin filas, nada que hacer. Con filas no frena el pase: van a Contabilidad, y nada se corrige a mano. Si `mayor_no_se_entero` es mayor que `0`, avisarle que hay que comparar esa billetera con el mayor. Si el movimiento es
un aporte o una devolución, revisar también la cuota, aunque esa columna dé `0`.

**Cuotas que figuran pagadas y cuyo cobro el libro rechazó o no tiene** (condición 179). Son solo cantidades. La función se usa también en el paso 7:

<!-- pase: preparar | info -->
```bash
cuotas_sin_cobro() { sql -tA <<'Q'
WITH libro AS (SELECT clave_idempotencia FROM nucleo_financiero.transaccion_billetera WHERE estado IN ('APLICADA', 'REVERSADA') AND clave_idempotencia LIKE 'aporte-cobrado:%'),
rechazo AS (SELECT DISTINCT payload->>'pagoId' AS pago FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.aporte_no_aplicado'),
cobro AS (SELECT p.id, p.obligacion_id, p.canal IN ('BILLETERA_MOVIL', 'QR_INTEROPERABLE') AS por_libro, r.pago IS NOT NULL AS rechazado
  FROM aportes.pago p LEFT JOIN rechazo r ON r.pago = p.id::text
 WHERE p.estado = 'ACREDITADO' AND NOT EXISTS (SELECT 1 FROM libro l WHERE l.clave_idempotencia = 'aporte-cobrado:' || p.id)),
cuota AS (SELECT id, monto_pagado FROM aportes.obligacion_aporte WHERE estado IN ('PAGADO', 'PAGADO_PARCIAL'))
SELECT 'cuotas pagadas, cobro rechazado por el libro' AS que, count(DISTINCT q.id) FROM cuota q JOIN cobro c ON c.obligacion_id = q.id WHERE c.rechazado
UNION ALL SELECT 'cuotas pagadas, cobro que el libro no tiene', count(DISTINCT q.id) FROM cuota q JOIN cobro c ON c.obligacion_id = q.id WHERE c.por_libro AND NOT c.rechazado
UNION ALL SELECT 'cuotas pagadas, sin pagos que alcancen', count(*) FROM cuota q WHERE q.monto_pagado > (SELECT COALESCE(sum(p.monto), 0) FROM aportes.pago p WHERE p.obligacion_id = q.id AND p.estado = 'ACREDITADO')
UNION ALL SELECT 'solo informa: pagadas por un canal que no pasa por el libro', count(DISTINCT q.id) FROM cuota q JOIN cobro c ON c.obligacion_id = q.id WHERE NOT c.por_libro AND NOT c.rechazado;
Q
}
cuotas_sin_cobro | tee respaldos/cuotas-sin-cobro-antes.txt
```

Con TEST andando, un pago recién hecho puede aparecer unos segundos: si no da `0`, repetir al minuto. Las tres primeras filas que sigan sin dar `0` **no frenan el despliegue ni el cierre si ya estaban antes de cerrar, pero siguen siendo dinero sin explicar**:
avisar ya a la orquestadora y a E11, que las resuelven por su camino normal. **Nunca a mano en la base.** La cuarta solo informa: esos canales entran por la conciliación.

**Cuáles son, una por una.** Cuotas pagadas sin su cobro y entregas sin su asiento, con su identificador. Lo que ya está así hoy se avisa ahora y no frena `confirmar`; lo que aparezca **después de cerrar**, sí:

<!-- pase: preparar | juez=dinero_antes | reservado -->
```bash
dinero() { texto guia consultas/dinero-que-no-cuadra.sql | sql -qXtA; }
( umask 077; dinero > respaldos/dinero-antes.txt ); cat respaldos/dinero-antes.txt
```

**Superusuarios que no recibirían los avisos de seguridad.** `confirmar` no termina hasta que todos tengan su correo confirmado, así que se mira a la mañana:

<!-- pase: preparar | juez=correos -->
```bash
super_sin_correo() { sql -X <<'Q'
SET row_security = off;
SELECT count(*) AS superusuarios_sin_correo_confirmado, string_agg(u.codigo_publico, ' ' ORDER BY u.codigo_publico) AS quienes
  FROM identidad.usuario u
 WHERE u.estado NOT IN ('ELIMINADO', 'BAJA_LABORAL', 'BAJA_VOLUNTARIA')
   AND EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND a.revocada_en IS NULL
                AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND r.codigo = 'SUPER_ADMIN')
   AND (coalesce(btrim(u.correo), '') = '' OR NOT EXISTS (SELECT 1 FROM identidad.token_verificacion t WHERE t.usuario_id = u.id AND t.estado = 'CONSUMIDO'
                AND t.proposito IN ('VERIFICACION_CORREO', 'INVITACION_OPERADOR', 'RECUPERACION_OPERADOR_CLAVE', 'REINSCRIPCION_FACTOR')));
Q
}
super_sin_correo
```

**Fondos de garantía.** Tiene que decir `SEGUIR`; con `PARAR`, no empezar y avisar a F1 y a R7:

<!-- pase: preparar | seguir -->
```bash
[ "$(sql -tAc 'SELECT count(*) FROM garantia.fondo_garantia')" = 0 ] && echo SEGUIR || echo PARAR
```

**Eventos que no salieron.** Cantidades por servicio, dos veces, con cinco minutos en el medio:

<!-- pase: preparar | seguir -->
```bash
sin_publicar() { texto guia consultas/eventos-sin-publicar.sql | sql -XtA | grep '|'; }
bajando() { awk -F'|' 'NR==FNR {a[$1]=$2; next} {n++; if ($2>0 && !($1 in a && $2<a[$1])) {print "no baja: " $1 ", " $2; m=1}} END {print (n>=15 && !m) ? "SEGUIR" : "PARAR"}' "$1" "$2"; }
sin_publicar | tee respaldos/eventos-antes-1.txt; sleep 300; sin_publicar > respaldos/eventos-antes-2.txt; bajando respaldos/eventos-antes-1.txt respaldos/eventos-antes-2.txt
```

`SEGUIR` es que cada servicio está en `0` o bajó. Con `PARAR`, repetir una vez, porque con TEST andando entran eventos nuevos. Si sigue, **no empezar el pase** y avisar: esos eventos saldrían todos juntos con el código nuevo.

**Porcentajes de tarifas e impuestos, si el pase trae #1158.** Con un valor fuera de rango, el esquema nuevo frena:

<!-- pase: preparar | dice=[(]0 rows[)] -->
```bash
sql -c "SELECT 'concepto' AS que, id FROM tarifas.concepto_tarifa WHERE valor_porcentual NOT BETWEEN 0 AND 1 UNION ALL SELECT 'regla', id FROM tarifas.regla_tarifa WHERE valor_porcentual NOT BETWEEN 0 AND 1 UNION ALL SELECT 'impuesto', id FROM catalogo.impuesto WHERE alicuota NOT BETWEEN 0 AND 1"
```

Tiene que salir `(0 rows)`. Si hay filas, **parar** y avisar a E1: el valor lo corrige quien lleva las tarifas, no se toca a mano.

**Medidas sobre cuentas sin aviso registrado** (condición 199). Solo lee; da identificadores internos, sin nombres ni motivos:

<!-- pase: preparar | info -->
```bash
git -C repo fetch -q origin "$GUIA"
( umask 077; texto guia consultas/medidas-de-cuenta-sin-aviso.sql | sql -X | tee respaldos/medidas-sin-aviso-antes.txt )
```

Con `(0 rows)`, seguir. Si hay filas, **no frenan el pase**: van a Cumplimiento, que las resuelve por su camino normal, nunca a mano en la base.

| Caso | Qué quiere decir |
|---|---|
| `CAUTELAR_SIN_AVISO` | La cuenta ya está frenada y falta registrar el aviso. Es lo primero que se atiende |
| `PROPUESTA_SIN_AVISO` | La cuenta sigue andando y la medida espera el aviso |
| `SIN_EXPEDIENTE` | La cuenta está frenada y ningún expediente abierto lo explica. No se sabe desde cuándo |

`dias_para_prescribir` dice cuáles apuran. Las cuentas suspendidas del personal no salen acá: las muestra el paso 1-C.

**Disoluciones, reemplazos y traspasos ya iniciados** (condiciones 185 y 187). Solo cantidades:

<!-- pase: preparar | info -->
```bash
git -C repo fetch -q origin "$GUIA"
texto guia consultas/salidas-de-grupo-iniciadas.sql | sql -X | tee respaldos/salidas-de-grupo-antes.txt
```

Si alguna no da `0`, avisar a la orquestadora y a E12. Después del pase esos trámites quedan quietos: ningún trabajo automático los sigue. **Los de la fila 9 los revisa una persona antes de pagar ese turno.** Lo que hay en curso se
cierra **después de instalar**, con la sesión de quien administra el grupo:

| Qué | Cómo se cierra |
|---|---|
| Disolución en curso | `POST /garantia/disoluciones/{id}/cancelacion`. No movió plata: no hay nada que devolver |
| Reemplazo en curso | `POST /garantia/reemplazos/{id}/cancelacion` |
| Votación abierta | `POST /acuerdos/{id}/cancelacion`, con `Idempotency-Key`. También puede quien la propuso |
| Votación aprobada | No se cancela, y no hace nada mientras esté apagado |
| Disolución hecha, o traspaso hecho | **No se toca.** Revisión a mano |

Si una disolución se aprobó justo antes del corte, su aviso puede quedar apartado en la cola de error de `garantia`. **No reenviarlo.**

**Personas aprobadas con la cuenta trabada** (condición 165, de T1). Son solo cantidades; pasárselas a T1:

<!-- pase: preparar | info -->
```bash
sql <<'Q'
SELECT u.estado, count(*) AS personas, min(v.resuelta_en) AS desde FROM identidad.usuario u
  JOIN LATERAL (SELECT max(k.resuelta_en) AS resuelta_en FROM kyc.verificacion_kyc k WHERE k.usuario_id = u.id AND k.estado = 'APROBADA') v ON v.resuelta_en IS NOT NULL
 WHERE u.estado IN ('INCOMPLETO_KYC', 'PENDIENTE_VERIFICACION') AND v.resuelta_en < now() - interval '15 minutes' GROUP BY u.estado;
Q
```

Sin filas, no hay nadie trabado. Si hay, después del pase se sigue `docs/operacion/alarmas/ALR-41-aprobada-sin-activar.md` (#1140): primero contar, y aplicar solo con el visto bueno de la orquestadora.

**Personas con funciones incompatibles.** Con la consulta que trae el pase.

<!-- pase: preparar | juez=incompatibles -->
```bash
texto pase despliegue/diagnosticos/personas_con_permisos_incompatibles.sql | sql -X | tee respaldos/funciones-incompatibles.nueva # pasa a ser la lista solo si el juicio la acepta
```

- `S1`: personas que reúnen dos funciones incompatibles. No frena, pero se corrige **ahora** desde el backoffice, quitando uno de los dos roles con su motivo.
- `S2`: tiene que salir vacía. Si no, **parar**: hay un rol mal armado.
- `S3`: al menos **dos** personas que administran accesos. Con menos, sumar otra antes de seguir: desde este pase, los roles de riesgo alto necesitan a una segunda.
- `S4`: tiene que decir `t`. Si dice `f`, falta el permiso del paso 2-B.
- Si el archivo no existe, esa parte no entró en el pase: avisar a la orquestadora.

**Cuentas de servicio y fondo de garantía:**

<!-- pase: preparar | juez=modelo -->
```bash
for s in aportes cumplimiento entregas erp garantia grupos inversiones kyc nucleo-financiero publicidad transparencia; do
  c=$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1); v=$(echo "$s" | tr a-z- A-Z_)_SERVICIO
  [ -n "$c" ] || [ ! -e pase/estado/caido ] || continue # sin contenedor no hay que mirar; lo que manda es el paso 1-B
  for x in TELEFONO CLAVE TOTP_SEMILLA; do [ -n "$(docker exec "$c" printenv "${v}_$x")" ] || echo "FALTA ${v}_$x"; done
done
echo "modelo A: $(docker exec "$(docker ps --format '{{.Names}}' | grep ^garantia- | head -1)" printenv MODELO_A_HABILITADO 2>/dev/null)"
```

- Mira lo que corre hoy, no lo cargado en Coolify: una línea `FALTA` es normal si esa cuenta se cargó para este pase. Lo que manda es el paso 1-B, que lee Coolify. No muestra valores. Si se corta a mitad, `EXIGIR_CUENTA_DE_SERVICIO=false`
  deja arrancar como antes.
- `modelo A` tiene que estar vacío o en `false`, y también en Coolify. Con `true`, `garantia` no arranca: borrar la variable en Coolify.

## Paso 3-D · Consultas previas de las tandas cuatro y cinco (no cambian nada)

Se miran con el rol dueño, antes de tocar el esquema. Las que dicen `PARAR` no se corrigen a mano en la base: se avisa.

**Cuentas de cobro rechazadas sin decisión de un operador.** Se guarda para comparar después; tiene identificadores internos:

<!-- pase: preparar | info | reservado -->
```bash
( umask 077; texto pase despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql | sql -X > respaldos/cuentas-rechazadas-antes.txt ) && cat respaldos/cuentas-rechazadas-antes.txt
```

**Topes de recargo** (R-GRP-24): las dos consultas tienen que volver vacías, o el esquema no aplica:

<!-- pase: preparar | juez=vacias | reservado -->
```bash
texto pase despliegue/diagnosticos/topes_de_recargo_fuera_del_maximo.sql | sql -X
```

**Porcentajes y tarifario** (las dos tienen que decir `SEGUIR`):

<!-- pase: preparar | seguir -->
```bash
texto pase despliegue/diagnosticos/porcentajes_fuera_de_rango.sql | sql -X
```

<!-- pase: preparar | seguir -->
```bash
texto pase despliegue/diagnosticos/tarifario_antes_del_esquema.sql | sql -X
```

**Que toda operación tenga su tarifa.** Antes del esquema puede faltar solo `COMPRA_A_ALIADO` en la versión 1: la cargan los datos iniciales del pase y se vuelve a mirar al desplegar. Si una tarifa de recarga, retiro o compra no es gratuita, sale `PARAR` con un código: una persona mira los valores y repite la etapa con `TARIFA_CONFIRMADA=<código> bash pase/pase.sh preparar`.

<!-- pase: preparar | juez=tarifario_antes -->
```bash
texto pase despliegue/diagnosticos/tarifario_vigente_incompleto.sql | sql -X -v confirmado="${TARIFA_CONFIRMADA:-}"
```

**Frenos de votación repetidos** (R-GRP-25): con filas, el esquema no aplica. Si la tabla todavía no existe, no hay qué mirar:

<!-- pase: preparar | seguir -->
```bash
frenos_repetidos() {
  local n; [ "$(sql -tAc "SELECT to_regclass('grupos.freno_acuerdo') IS NOT NULL")" = t ] || { echo "la tabla todavia no existe: SEGUIR"; return; }
  n=$(sql -tAc "SELECT set_config('app.rol','sistema',false)" -c "SELECT count(*) FROM (SELECT 1 FROM grupos.freno_acuerdo GROUP BY acuerdo_id HAVING count(*) > 1) x" | tail -1)
  [ "$n" = 0 ] && echo SEGUIR || echo "PARAR: hay votaciones con el freno repetido, ver docs/operacion/frenos-repetidos.md"
}
frenos_repetidos
```

## Paso 3-E · Lo nuevo de dos personas (no cambia nada)

**Que haya dos personas para cada operación que ahora pide dos.** Con una sola, lo que esa persona pida nadie lo puede aprobar. No frena el pase: avisar, y Accesos decide. Muestra solo códigos y cantidades:

<!-- pase: preparar | info -->
```bash
sql -tAc "SELECT CASE WHEN count(DISTINCT u.id) >= 2 THEN '' ELSE 'AVISAR: ' END || p.codigo || ': ' || count(DISTINCT u.id) || ' personas' FROM identidad.permiso p LEFT JOIN identidad.rol_permiso rp ON rp.permiso_id = p.id AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now()) LEFT JOIN identidad.asignacion_rol a ON a.rol_id = rp.rol_id AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) LEFT JOIN identidad.usuario u ON u.id = a.usuario_id AND u.estado = 'ACTIVO' AND u.eliminado_en IS NULL WHERE p.codigo IN ('PROVEEDOR_PAGO_REGISTRAR', 'INVERSIONES_PROCESAR', 'GRUPO_ADMINISTRADOR_SUSTITUIR') GROUP BY p.codigo ORDER BY 1"
```

**Cómo queda el proveedor de prueba por QR.** Si está activo, sigue activo. Si está apagado, solo se puede volver a activar con las dos cuentas sintéticas. **Nunca correr `proveedor_qr_test.sh --retirar`.**

<!-- pase: preparar | info -->
```bash
sql -tAc "SELECT coalesce((SELECT CASE WHEN p.activo THEN 'QR_INTEROP activo' WHEN (SELECT count(*) FROM identidad.usuario WHERE codigo_publico IN ('USR000007', 'USR000008')) = 2 THEN 'QR_INTEROP apagado; estan las dos cuentas para activarlo' ELSE 'AVISAR: QR_INTEROP apagado y sin las dos cuentas: no se podra activar' END FROM aportes.proveedor_pago p WHERE p.codigo = 'QR_INTEROP'), 'AVISAR: no hay un proveedor QR_INTEROP')"
```

**La guarda D-1** (#1297), antes de tocar la base. Solo lee y da cantidades: si ya está aplicada (1), y cuántas personas hay en Seguridad con el cargo sin vencimiento y en Tesorería:

<!-- pase: preparar | info -->
```bash
sql -tAc "SELECT 'D-1 aplicada: ' || (SELECT count(*) FROM identidad.decision_de_acceso WHERE codigo = 'D-1') || ' · Seguridad sin vencimiento: ' || count(DISTINCT a.usuario_id) FILTER (WHERE r.codigo = 'RESPONSABLE_SEGURIDAD' AND a.vigente_hasta IS NULL) || ' · Tesoreria: ' || count(DISTINCT a.usuario_id) FILTER (WHERE r.codigo = 'TESORERIA' AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id JOIN identidad.usuario u ON u.id = a.usuario_id WHERE a.revocada_en IS NULL AND u.estado = 'ACTIVO'"
```

Con `D-1 aplicada: 0`, el pase la aplica solo si hay 2 o más en Seguridad y 1 o más en Tesorería, y entonces los administradores generales pierden las tareas de mover plata y restablecer claves. Avisar a la orquestadora cuál de los dos casos es. Aplicada no se deshace sola.

## Paso 3-B · Ensayar el esquema sobre una copia (TEST sigue andando)

Prueba con los datos reales todas las restricciones que trae el pase, sin tocar la base. De paso muestra que el respaldo restaura y cuánto va a tardar el cambio.


<!-- pase: preparar | dice=^SEGUIR$ -->
```bash
ya_ensayado() { # el mismo codigo, hace menos de 3 horas, con TEST caido y sin ningun servicio andando que pueda escribir
  local p s; [ -e pase/estado/caido ] && [ ! -e pase/estado/base-tocada ] && read -r p s < respaldos/ensayo-bueno.txt 2>/dev/null && [ "$p" = "$PASE" ] \
    && [ $(($(date +%s) - s)) -lt 10800 ] && ! docker ps --format '{{.Names}}' | grep -qE "^(gateway|$(ls repo/servicios | paste -sd'|'))-n3"
}
if ya_ensayado; then sed 1d respaldos/ensayo-bueno.txt; else
E=/opt/aportaya/ensayo-$(date -u +%Y%m%dT%H%M%SZ); mkdir "$E" && git -C repo archive "$PASE" sql despliegue | tar -x -C "$E"
# La copia, con las mismas conexiones y candados que la base viva: con los de fabrica tiene un tercio y puede dar «out of shared memory» sin que la base lo vaya a dar.
MC=$(sql -tAc 'show max_connections'); ML=$(sql -tAc 'show max_locks_per_transaction'); echo "base viva: max_connections=${MC:-?} max_locks_per_transaction=${ML:-?}"
sed -i "s|\"\$PG\")\" >/dev/null|\"\$PG\")\" -c max_connections=${MC:-100} -c max_locks_per_transaction=${ML:-64} >/dev/null|" "$E/despliegue/host/ensayar-en-copia.sh"
bash "$E/despliegue/host/ensayar-en-copia.sh" $PG pasanaku "$E" | tee respaldos/ensayo-en-copia.txt
tail -1 respaldos/ensayo-en-copia.txt | grep -qx SEGUIR && { echo "$PASE $(date +%s)"; cat respaldos/ensayo-en-copia.txt; } > respaldos/ensayo-bueno.txt
fi
```

El 30/12 la copia falló dos veces de cuatro al pasar los datos de un contenedor al otro («could not read from input file»), con el servidor cargado; las otras dos dio `SEGUIR` con el mismo código y la misma base. La causa no está demostrada. Por eso un ensayo bueno vale tres horas, y solo con TEST caído y sin servicios que escriban.

Tiene que terminar en `SEGUIR`. Muestra solo nombres de tablas y restricciones, y cantidades; la copia se borra sola. Si se corta la luz o
alguien lo mata a la fuerza, la copia queda, con datos reales: al volver a correrlo dice cómo borrarla. Mirar la lista de lo que «se quita a proposito» y la de tipos ensanchados. Si dice `PARAR`, **no hacer el corte** y pasar esa salida a la orquestadora: TEST sigue andando igual. Si el paso 4 se hace otro día, repetir este.

**Si la línea `ERROR` dice `out of shared memory`**, el cambio de base no entra en los candados del servidor: el despliegue se detendría igual. No cerrar, y pasar la línea `base viva:` a la orquestadora.

**Si la línea `ERROR` dice `R-TAR-32`** (condición 303), el despliegue se detendría en el mismo lugar. Tiene que quedar resuelto **antes del corte**:

1. No se hace el corte. TEST sigue andando igual: esto corrió sobre una copia.
2. Mandar a la orquestadora la línea de error, que nombra el código, y la salida de `impuestos` (paso 3).
3. **Decide Contabilidad**, por escrito, qué valor rige y desde qué día. La orquestadora le pasa la decisión a E13 y a R7, que preparan la corrección y dicen quién la corre.
4. **Quien opera el servidor no cambia ningún valor por su cuenta**, aunque el mensaje diga «cerrar a mano».
5. Con la corrección hecha, repetir `impuestos` y este paso. Recién con `SEGUIR` se puede cortar.

Lo corre `preparar`, a la mañana. **Si a las 10:00 no está resuelto, no se cierra TEST; y si a las 12:00 tampoco, el pase se posterga.**

## Paso 3-C · Crear los canales nuevos (TEST sigue andando)

**Se hace en la preparación**, antes de las 10:00. Crea solo los que faltan, vacíos, y no toca los que ya existen. Este pase agrega dos (`aportaya.aportes.proveedor_dado_de_alta` y `aportaya.aportes.proveedor_rechazado`); la versión de hoy no los nombra. Si después no se hace el pase, quedan vacíos y no molestan. Si faltan más de dos, no es un error: se crean igual, y se anota.

Pegar la función, que se usa también en el paso 5-B:

<!-- pase: preparar | juez=memoria_kafka -->
```bash
canales() { # <ref del pase> [-crear]
  local d falta k=aportaya-kafka
  d=$(mktemp -d /tmp/canales.XXXXXX); git -C repo archive "$1" | tar -x -C "$d" || { echo "PARAR: no se pudo leer $1"; return; }
  { python3 -B "$d/scripts/listar_topicos.py"; echo aportaya.identidad.revocacion; } | sort -u > respaldos/canales-esperados.txt; rm -rf "$d"
  existen() { docker exec "$k" kafka-topics --bootstrap-server kafka:9092 --list | sort -u > respaldos/canales-existentes.txt; comm -23 respaldos/canales-esperados.txt respaldos/canales-existentes.txt > respaldos/canales-que-faltan.txt; }
  existen; [ "$(wc -l < respaldos/canales-esperados.txt)" -gt 100 ] && [ -s respaldos/canales-existentes.txt ] || { echo "PARAR: no se pudo leer la lista"; return; }
  grep -qx aportaya.identidad.revocacion respaldos/canales-que-faltan.txt && { echo "PARAR: falta el de revocacion, que lleva configuracion propia: avisar"; return; }
  if [ "$2" = -crear ] && [ -s respaldos/canales-que-faltan.txt ]; then
    echo "se crean: $(wc -l < respaldos/canales-que-faltan.txt)"
    docker exec -i -e KAFKA_HEAP_OPTS="-Xmx64m -Xms32m" "$k" sh -c 'xargs -P 1 -I{} kafka-topics --bootstrap-server kafka:9092 --create --if-not-exists --topic {} --partitions 1 --replication-factor 1 >/dev/null' < respaldos/canales-que-faltan.txt; existen
  fi
  falta=$(wc -l < respaldos/canales-que-faltan.txt); echo "esperados: $(wc -l < respaldos/canales-esperados.txt), faltan: $falta"; head -5 respaldos/canales-que-faltan.txt
  [ "$falta" = 0 ] && echo SEGUIR || echo PARAR
}
docker inspect -f '{{.HostConfig.Memory}}' aportaya-kafka   # 1610612736 o más; si dice menos, PARAR
```

Primero solo mirar:

<!-- pase: preparar | info -->
```bash
canales "$PASE" | sed "s/^PARAR$/se crean con: bash pase\/pase.sh canales/"
```

Crearlos va en su propia etapa, `bash pase/pase.sh canales`, que solo corre si `preparar` terminó sin ningún `PARAR` (se admite uno, el de la corrida del CI; para `cerrar`, ninguno):

<!-- pase: canales | juez=memoria_kafka -->
```bash
docker inspect -f '{{.HostConfig.Memory}}' aportaya-kafka
```

<!-- pase: canales | seguir -->
```bash
canales "$PASE" -crear
docker inspect -f 'oom={{.State.OOMKilled}} reinicios={{.RestartCount}}' aportaya-kafka
```

Tiene que terminar en `SEGUIR`. Si se corta, o si Kafka se reinicia, esperar a que vuelva y repetir: sigue desde donde quedó.

## Paso 4 · Cerrar la entrada y hacer el respaldo

**La hora** (hora de Bolivia, no la del servidor):

<!-- pase: cerrar | seguir -->
```bash
a_tiempo() { [ "$(TZ=America/La_Paz date +%-H)" -lt "$1" ] && echo SEGUIR || echo "PARAR: son las $(TZ=America/La_Paz date +%H:%M) en Bolivia"; }
# si un intento anterior ya cerro la entrada, terminarlo no se frena a las 12
[ -n "$(docker ps -q --filter name='^gateway-')" ] && a_tiempo 12 || a_tiempo 16
```

Con `PARAR`, no hay pase hoy. No se cierra desde las 12:00: con 6 horas se llega a las 18:00, y quedan 2 para volver atrás. **Ese límite no se corre con el horario:** desde las 20:00 no se cargan datos iniciales, y a esa hora Coolify borra las imágenes sin uso. Si TEST ya quedó cerrado por un intento anterior, repetir `cerrar` se puede hasta las 16:00.

Última comprobación antes de cortar. Si no dice `SEGUIR`, **no pasar de acá**:

<!-- pase: preparar,cerrar | seguir -->
```bash
[ "$(sql -tAc 'SELECT rolsuper OR (rolbypassrls AND rolcreatedb) FROM pg_roles WHERE rolname = current_user')" = t ] && echo SEGUIR || echo "PARAR: falta BYPASSRLS o CREATEDB, ver paso 2-B"
```

Y que `test` ya contenga el código del pase y que lo demás sean documentos. **En este pase la orquestadora fusiona en `test` antes de `preparar`, y solo con el despliegue automático ya pausado** (y «Auto Deploy» apagado en Coolify en `aportaya-api`, `aportaya-backoffice`, `aportaya-web` y `aportaya-movil`): si no, se desplegaría solo, sin respaldo ni canales. El paso 5 lo vuelve a comprobar:

<!-- pase: preparar,cerrar | seguir -->
```bash
# «test» tiene que contener el commit del pase, y encima de el solo documentos. Con el repositorio recortado se trae mas historia.
lleva_el_pase() {
  git -C repo fetch -q origin test || return 1
  [ "$(git -C repo rev-parse --is-shallow-repository)" = false ] || git -C repo fetch -q --unshallow origin test || return 1
  git -C repo merge-base --is-ancestor "$PASE" FETCH_HEAD && git -C repo diff --quiet "$PASE" FETCH_HEAD -- . ':!docs'
}
lleva_el_pase && echo SEGUIR || echo "PARAR: test no contiene el codigo del pase, o trae algo mas que documentos: avisar"
```

El despliegue también se corta solo, sin escribir nada, si falta ese permiso. Se mira antes para no descubrirlo con TEST ya cerrado.

Desde acá TEST queda sin servicio.

<!-- pase: cerrar | seguir -->
```bash
docker ps -q --filter name='^gateway-' | xargs -r docker stop
[ -z "$(docker ps -q --filter name='^gateway-')" ] && echo SEGUIR || echo "PARAR: la entrada sigue abierta"
```

**Dejar que termine lo que quedó en camino**, con la entrada ya cerrada: un pago recién hecho puede estar esperando al otro servicio. Con las funciones del paso 3:

<!-- pase: cerrar | seguir -->
```bash
for i in $(seq 20); do P=$(sin_publicar | awk -F'|' '{s+=$2; n++} END {print (n>=15) ? s+0 : "sin leer"}'); echo "pendientes: $P"; { [ "$P" = 0 ] || [ -e pase/estado/caido ]; } && break; sleep 15; done; if [ "$P" = 0 ]; then echo SEGUIR; elif [ -e pase/estado/caido ] && [ "$P" != "sin leer" ]; then echo "AVISAR: TEST estaba caido y quedan $P mensajes sin publicar: van dentro del respaldo y salen solos al arrancar"; echo SEGUIR; else echo PARAR; fi
```

Con `PARAR`, no respaldar todavía: ver qué servicio no baja, con `sin_publicar`, y avisar. Reabrir con `docker start` del gateway si se va a demorar. Se vuelven a contar los mensajes apartados, ya con todo quieto: volver atrás restaura la base, no Kafka, y así se sabe cuáles son del pase:

<!-- pase: cerrar | seguir -->
```bash
colas > respaldos/colas-antes.txt; [ -s respaldos/colas-antes.txt ] && echo SEGUIR || echo "PARAR: Kafka no contesta, no se pudieron contar los mensajes apartados"; echo "colas con mensajes apartados: $(awk '$2 > 0' respaldos/colas-antes.txt | wc -l) de $(grep -c . respaldos/colas-antes.txt)"
```

Las filas de dinero que ya no cuadraban, con todo quieto y antes de respaldar. Es contra esto que compara `confirmar`:

<!-- pase: cerrar | juez=dinero_al_cerrar | reservado -->
```bash
( umask 077; dinero > respaldos/dinero-al-cerrar.txt ); cat respaldos/dinero-al-cerrar.txt
```

Después, el respaldo, con el conteo de lo que lleva adentro:

```bash
contar() { sql -tAc "SELECT 'personas', '', count(*) FROM identidad.usuario UNION ALL SELECT 'movimientos', moneda::text, count(*) FROM nucleo_financiero.transaccion_billetera GROUP BY 2 UNION ALL SELECT 'importe', moneda::text, sum(monto_total) FROM nucleo_financiero.transaccion_billetera GROUP BY 2 ORDER BY 1, 2"; }
```


<!-- pase: cerrar | dice=^RESPALDO HECHO$ -->
```bash
D=/opt/aportaya/respaldos/antes-del-pase-$(date -u +%Y%m%dT%H%M%SZ).dump; mkdir -p respaldos
VIEJO=$(cat ultimo-construido); contar > respaldos/conteo-del-respaldo.txt
( umask 077; docker exec $PG pg_dump -U "$ADMIN" -Fc pasanaku > "$D" ) && ls -lh "$D" && echo "$D $VIEJO" | tee respaldos/pase-en-curso.txt && echo RESPALDO HECHO
```

Ahora **probar** el respaldo. Un respaldo que no se restauró no cuenta:

<!-- pase: cerrar | juez=respaldo -->
```bash
docker exec $PG dropdb -U "$ADMIN" --if-exists prueba_respaldo; docker exec $PG createdb -U "$ADMIN" -T template0 prueba_respaldo
docker exec -i $PG pg_restore -U "$ADMIN" -d prueba_respaldo --exit-on-error < "$D" && echo RESTAURA BIEN
for b in pasanaku prueba_respaldo; do docker exec $PG psql -U "$ADMIN" -d $b -tAc "select '$b', (select count(*) from identidad.usuario), (select count(*) from nucleo_financiero.movimiento_contable), (select coalesce(sum(debe),0) from nucleo_financiero.movimiento_contable)"; done
docker exec $PG dropdb -U "$ADMIN" prueba_respaldo
```

Tiene que salir: `RESTAURA BIEN` y dos líneas con los mismos tres números. Si no, parar: `docker start` del gateway y avisar.

## Paso 4-B · Proteger PostgreSQL contra reinicios (mismo corte)

Se hace acá porque el respaldo ya está probado y todavía no se tocó nada. Si en el paso 2-B `init` ya decía `true`, saltear.

**Se edita el archivo que ya está en el servidor. No se reemplaza por el del repositorio:** ese no se leyó del servidor y, con otro nombre de
volumen, PostgreSQL arrancaría con una base vacía. El comando agrega una sola línea, `init: true`, dentro del servicio de PostgreSQL; guarda antes una copia; si el archivo cambió desde que se levantó la base, no toca nada y avisa; comprueba que siga siendo la misma base; y si no lo es, vuelve solo al archivo anterior.

<!-- pase: cerrar | seguir -->
```bash
ver_pg() { docker inspect -f '{{range .Mounts}}{{println .Name .Source}}{{end}}' $PG | grep . | sort; sql -tAc "select count(*) from identidad.usuario" -c "select count(*), coalesce(sum(debe),0) from nucleo_financiero.movimiento_contable"; }
# tras un corte a medio recrear, Docker puede dejar la base con su nombre provisorio («<codigo>_aportaya-postgres»): es ella, con su volumen
nombrar_pg() { docker inspect $PG > /dev/null 2>&1 && return; local c; c=$(docker ps -a --format '{{.Names}}' | grep -E "^[0-9a-f]+_$PG$"); [ "$(grep -c . <<< "$c")" != 1 ] || docker rename "$c" $PG; }
levantar_pg() { ( cd "$(dirname "$F")" && docker compose -p "$PR" -f "$F" config -q && docker compose -p "$PR" -f "$F" up -d --no-deps "$SV" ); nombrar_pg; for i in $(seq 60); do docker exec $PG pg_isready -q && break; sleep 1; done; sleep 2; }
poner_init() ( # agrega «init: true» debajo de «image:» o «build:», solo en ese servicio
  python3 - "$F" "$SV" <<'Q'
import re, sys
f, sv = sys.argv[1:]; l = open(f).read().split("\n")
i = next(n for n, x in enumerate(l) if re.match(r"services:\s*(#.*)?$", x))
i = next(n for n in range(i + 1, len(l)) if re.match(r"\s+[\"']?%s[\"']?:\s*(#.*)?$" % re.escape(sv), l[n]))
margen = len(l[i]) - len(l[i].lstrip())
for n in range(i + 1, len(l)):
    if l[n].strip() and not l[n].lstrip().startswith("#") and len(l[n]) - len(l[n].lstrip()) <= margen: sys.exit("no encuentro image")
    m = re.match(r"(\s+)(image|build):\s*\S", l[n])
    if m: l.insert(n + 1, m[1] + "init: true"); open(f, "w").write("\n".join(l)); break
Q
)
# La base ya protegida se compara con lo anotado al protegerla. El volumen no puede cambiar nunca, aunque lo anotado sea de un pase
# anterior. Las cantidades solo valen para este codigo y si TEST no se volvio a abrir desde entonces (la entrada conserva la hora en
# que se detuvo), y solo frena que falten: las tareas pueden sumar.
cerrado_desde() { docker ps -aq --filter name='^gateway-' | head -1 | xargs -r docker inspect -f '{{.State.FinishedAt}}'; }
como_antes() {
  local a c; [ -s respaldos/pg-antes.txt ] || return 0
  a=$(ver_pg)
  [ "$(grep ' ' <<< "$a")" = "$(grep ' ' respaldos/pg-antes.txt)" ] || { echo "PARAR: la base esta protegida, pero no usa el mismo volumen que antes. No seguir y avisar"; return 1; }
  c=$(cerrado_desde); [ -n "$c" ] && [ "$(cat respaldos/pg-antes.clave 2> /dev/null)" = "$PASE $c" ] || return 0
  awk -F'|' 'NR == FNR {for (i = 1; i <= NF; i++) A[i] = $i; n = NF; next} {if (NF != n) exit 1; for (i = 1; i <= n; i++) if ($i == "" || $i + 0 < A[i] + 0) exit 1}' \
    <(grep -v ' ' respaldos/pg-antes.txt | paste -sd'|' -) <(grep -v ' ' <<< "$a" | paste -sd'|' -) || { echo "PARAR: la base tiene menos datos que al protegerla, con TEST cerrado desde entonces. No seguir y avisar"; return 1; }
}
proteger_pg() {
  local etiqueta='{{index .Config.Labels "com.docker.compose.'
  [ "$(docker inspect -f '{{.HostConfig.Init}}' $PG)" = true ] && { como_antes && echo "ya estaba protegida: SEGUIR"; return; }
  F=$(docker inspect -f "${etiqueta}project.config_files\"}}" $PG); SV=$(docker inspect -f "${etiqueta}service\"}}" $PG); PR=$(docker inspect -f "${etiqueta}project\"}}" $PG)
  echo "archivo=$F servicio=$SV proyecto=$PR"
  { [ -f "$F" ] && [ -n "$SV" ] && [ -n "$PR" ]; } || { echo "AVISAR: no se encuentra un solo archivo; la base queda como estaba. SEGUIR"; return; }
  echo "cd $(dirname "$F") && docker compose -p $PR -f $F up -d --no-deps $SV" > respaldos/levantar-la-base.txt
  coincide() { [ "$(cd "$(dirname "$F")" && docker compose -p "$PR" -f "$1" config --hash "$SV" 2>/dev/null | awk '{print $2}')" = "$(docker inspect -f "${etiqueta}config-hash\"}}" $PG)" ]; }
  coincide "$F" || { [ -f "$F.antes-del-pase" ] && coincide "$F.antes-del-pase" && cp -a "$F.antes-del-pase" "$F"; } \
    || { echo "AVISAR: el archivo no es el que esta corriendo; no se toca la base. SEGUIR"; return; }
  ver_pg > respaldos/pg-antes.txt; echo "$PASE $(cerrado_desde)" > respaldos/pg-antes.clave; cp -a "$F" "$F.antes-del-pase"
  poner_init && ( cd "$(dirname "$F")" && docker compose -p "$PR" -f "$F" config -q ) && levantar_pg
  if [ "$(docker inspect -f '{{.HostConfig.Init}}' $PG)" = true ] && ver_pg | diff respaldos/pg-antes.txt - ; then echo "MISMA BASE: SEGUIR"; return; fi
  cp -a "$F.antes-del-pase" "$F"; levantar_pg
  ver_pg | diff respaldos/pg-antes.txt - && echo "AVISAR: no se pudo proteger; se volvio al archivo anterior, con la misma base. SEGUIR" || echo "PARAR: no es la misma base. No seguir y avisar"
}
proteger_pg
```

Tiene que decir `MISMA BASE` o `ya estaba protegida`.

**En este tercer pase lo esperado es `ya estaba protegida`:** el 2027-01-01 la base de TEST ya decía `init=true` (consulta de solo
lectura). En el servidor sigue `respaldos/pg-antes.txt` del segundo pase (30/12), con cantidades viejas. Antes de decir `SEGUIR`, el comando
compara el volumen con el anotado en ese archivo (si difiere, `PARAR`). Las cantidades de un archivo de otro pase no se miran; las de un
intento cortado de este mismo pase, solo mientras TEST no se haya vuelto a abrir, y solo frena que falten. Con `AVISAR`, el pase sigue y se avisa: queda el riesgo de que PostgreSQL se reinicie solo si la base se bloquea unos segundos. **Con `PARAR`, no seguir**: los datos están en su volumen y en el respaldo recién probado.

## Paso 4-C · Instalar los guiones del pase, antes de fusionar

No se instalan solos, a propósito. Lo automático sigue frenado desde el paso 2, así que instalarlos no despliega nada.

<!-- pase: cerrar | juez=guiones -->
```bash
GUIONES="reconstruir-si-cambio.sh imagenes.sh volver-a.sh vigia.sh kafka_estado.py registrar-operacion.sh"
systemctl is-active aportaya-autodespliegue.timer
G=$(mktemp -d) && git -C repo archive "$PASE" despliegue/host | tar -x -C "$G"
B=bin-antes-$(date -u +%Y%m%dT%H%M%SZ); cp -a bin "$B"; [ -s respaldos/bin-antes.txt ] || echo "$B" > respaldos/bin-antes.txt
for g in $GUIONES; do install -m 755 "$G/despliegue/host/$g" bin/$g && cmp "$G/despliegue/host/$g" bin/$g && echo "igual $g"; done
grep -c '^revisar_cuentas()' bin/reconstruir-si-cambio.sh
mirar_cuentas repo "$PASE"
```

Tiene que salir: `inactive`, seis líneas `igual`, un `1` y `SEGUIR`. **Con cualquier otra cosa no se fusiona.** 

Si después de esto se decide no hacer el pase: `bash pase/pase.sh reabrir`. Vuelve los guiones de antes y abre la entrada.

## Paso 5 · Avisar que se puede fusionar

La orquestadora fusiona el PR del pase en `test`. Nadie más. Esperar su confirmación.

**El mensaje de la fusión no puede decir `[skip ci]`, tampoco si viene del título del PR:** la app no se construiría, y sin ella no se puede seguir. La app tampoco se construye sola si una fusión no toca la app ni los contratos; por eso no hay una para `a1cea2507`, y no fue una falla. Si después de fusionar no aparece la construcción «APK de prueba (Android)», la orquestadora la lanza a mano sobre `test`.

`pase.sh desplegar` se puede correr enseguida: espera hasta una hora a que `test` tenga el código del pase, y comprueba que sea ese y no otro. Solo pueden diferir documentos:

<!-- pase: desplegar | seguir | esperar=60 -->
```bash
git -C repo fetch -q origin test && git -C repo merge-base --is-ancestor "$PASE" FETCH_HEAD && git -C repo diff --quiet "$PASE" FETCH_HEAD -- . ':!docs' && echo SEGUIR || echo "PARAR: test todavia no tiene el codigo del pase"
```

Con el código ya en `test` y antes de construir, repetir la consulta de funciones incompatibles (no cambia nada):

<!-- pase: desplegar | juez=cargos -->
```bash
texto pase despliegue/diagnosticos/personas_con_permisos_incompatibles.sql | sql -X | diff respaldos/funciones-incompatibles.txt - && echo IGUAL
```

Tiene que salir `IGUAL`. Si no, alguien cambió un cargo después de `preparar`. La salida, con TEST cerrado y la fusión ya hecha: repetir `bash pase/pase.sh preparar`, que vuelve a tomar la lista y revisa que siga bien, y con `SEGUIR` repetir `bash pase/pase.sh desplegar`. `desplegar` no sigue si esa última `preparar` no terminó en `SEGUIR`. Si dice `PARAR`, avisar: el backoffice ya está cerrado y no se puede corregir desde ahí.

**Esperar la app nueva antes de construir.** Se compila sola al fusionar y tarda unos 20 minutos; mientras, el paso 5-B se puede ir haciendo. El despliegue del paso 6 vuelve a abrir la entrada, así que la app
tiene que estar publicada antes:

<!-- pase: desplegar | seguir | esperar=60 -->
```bash
app_lista() { curl -sf "https://api.github.com/repos/PabloArauzCaballero/PasanakuBackend/releases?per_page=30" | awk -v c="$1" -F'"' '/"target_commitish"/ {ok = ($4 == c)} ok && /"browser_download_url".*\.apk"/ {print $4; n++} END {print n ? "SEGUIR" : "PARAR: la app de este codigo todavia no esta"}'; }
git -C repo fetch -q origin test && app_lista "$(git -C repo rev-parse FETCH_HEAD)"
```

**Este es el paso que garantiza que la app nueva se pueda bajar ANTES de abrir TEST.** Al desplegar, la entrada nueva pide la versión «3» de la app y las demás ven «Hay una versión nueva»: tiene que haber qué instalar. Comprobar también que la descarga responda:

<!-- pase: desplegar | seguir -->
```bash
A=$(app_lista "$(git -C repo rev-parse FETCH_HEAD)" | grep '\.apk$' | head -1); [ -n "$A" ] && [ "$(curl -fsL -r 0-1 "$A")" = PK ] && echo SEGUIR || echo "PARAR: la app no se puede bajar"
```

**Sin los dos `SEGUIR` no se hace el paso 6**, que abre la entrada solo.

Con `PARAR`, repetir a los 5 minutos. Si alguien fusionó otra cosa en `test` después del pase, tampoco va a dar `SEGUIR`: avisar. Si pasó una hora, o la compilación falló, **no construir**: avisar a la orquestadora, con TEST todavía cerrado. Con `SEGUIR`, bajar esa app en el teléfono de prueba.

## Paso 5-B · Crear los canales de mensajes nuevos

**Ya se crearon en el paso 3-C. Acá se confirma, con el código que quedó en `test`, y se crea lo que falte.** Ni Coolify ni el guion de construir los crean. Van **antes** de los servicios: si falta un canal, el servicio que lo usa deja de publicar también todo lo demás; si falta su cola de error, un solo mensaje ilegible lo deja detenido.

<!-- pase: desplegar | seguir -->
```bash
rm -rf /opt/aportaya/pase-nuevo && mkdir /opt/aportaya/pase-nuevo
git -C /opt/aportaya/repo fetch -q origin test
git -C /opt/aportaya/repo archive FETCH_HEAD | tar -x -C /opt/aportaya/pase-nuevo
canales "$PASE" -crear
```

Si se cerró la terminal, volver a pegar la función del paso 3-C. **Freno, antes de levantar un solo servicio** (condición 144): tiene que terminar en `SEGUIR`. Compara nombre por nombre, incluidas todas las colas de error. Con todo creado tarda segundos.

**Si dice que falta el de revocación**, usar el guion completo, que tarda unos 9 minutos, y repetir `canales test`:

```bash
KAFKA_TOPICOS_PARALELO=1 bash /opt/aportaya/pase-nuevo/despliegue/host/crear-topicos.sh aportaya-kafka
```

Se crean de a uno, porque corre dentro del contenedor de Kafka: con poca memoria, T1 vio que el sistema lo mataba. Si pasa, Kafka vuelve solo; repetir el paso.

## Paso 6 · Construir y desplegar

**Antes de lanzarlo**, porque al terminar de construir carga los datos iniciales solo:

<!-- pase: desplegar | seguir -->
```bash
a_tiempo 18
[ "$(TZ=America/La_Paz date +%-H)" -lt 14 ] || echo "AVISAR: son las $(TZ=America/La_Paz date +%H:%M). Si sale mal, puede no alcanzar para volver atras antes de las 20:00: avisar a la orquestadora"
```

Desde las 14:00 avisa y sigue: TEST ya está cerrado. Son 4 horas hasta terminar `confirmar` y 2 para volver atrás.

Con `PARAR`, no lanzarlo: avisar a la orquestadora, que decide si TEST espera cerrado hasta después de las 00:00 o vuelve a la versión anterior. Si se cerró la terminal, volver a pegar la función del paso 4.

Que los guiones instalados en el paso 4-C sean los del código que quedó en `test`:

<!-- pase: desplegar | juez=seis -->
```bash
for g in $GUIONES; do cmp pase-nuevo/despliegue/host/$g bin/$g && echo "igual $g"; done
```

Tiene que salir: seis líneas `igual`. Si alguna difiere, repetir el paso 4-C con lo que hay en `test`.

**Que las imágenes viejas queden guardadas**, antes de detener nada (T1). El guion guarda solo lo que está corriendo; sin esto, volver atrás puede obligar a construir todo otra vez. Solo lee:

<!-- pase: preparar,desplegar | seguir -->
```bash
guardadas() {
  local v mal=0 s c
  v=$(cut -c1-12 ultimo-construido); [ ${#v} = 12 ] || { echo "PARAR: no se lee ultimo-construido"; return; }
  for s in $(ls repo/servicios); do
    c=$(docker ps -a --format '{{.Names}}' | grep "^$s-" | head -1)
    if [ -z "$c" ] && [ -e pase/estado/caido ]; then # sin contenedor, vale que la imagen con su etiqueta exista
      docker image inspect "aportaya/$s:sha-$v" >/dev/null 2>&1 || { echo "$s: no hay imagen de $v"; mal=1; }; continue; fi
    [ -n "$c" ] || { echo "$s: no encuentro su contenedor"; mal=1; continue; }
    [ "$(docker image inspect -f '{{.Id}}' "aportaya/$s:sha-$v" 2>/dev/null)" = "$(docker inspect -f '{{.Image}}' "$c")" ] || { echo "$s: falta guardar su imagen"; mal=1; }
  done
  docker image inspect "aportaya/kong:sha-$v" >/dev/null 2>&1 || { echo "kong: falta guardar su imagen"; mal=1; }
  tail -n 2 desplegados 2>/dev/null | cut -c1-12 | grep -qx "$v" || { echo "$v no figura entre los dos ultimos desplegados: se podria borrar al terminar"; mal=1; }
  [ $mal = 0 ] && echo SEGUIR || echo PARAR
}
[ -e pase/estado/base-tocada ] && echo "se guardaron antes de empezar: SEGUIR" || guardadas
```

Con `PARAR`, no detener los servicios: avisar a la orquestadora y a T1 con lo que muestra. Lo probó T1 en su ensayo: `SEGUIR` con todo guardado, y `PARAR` al quitar una imagen. No se probó en el servidor.

**Detener los servicios viejos.** Con la entrada cerrada siguen haciendo sus trabajos programados, y uno puede chocar con el cambio de la base (`deadlock detected`, lo vio T1). El despliegue los reemplaza por los nuevos:

<!-- pase: desplegar | seguir -->
```bash
los_17() { docker ps --format '{{.Names}}' | grep -E "^($(ls repo/servicios | paste -sd'|'))-"; }
ya_desplegado() { [ "$(cat ultimo-construido)" = "$(git -C repo ls-remote origin refs/heads/test | cut -f1)" ]; }
detener() {
  ya_desplegado && { echo "ya esta desplegado, no se detiene nada: SEGUIR"; return; }
  [ -e pase/estado/base-tocada ] || [ "$(los_17 | wc -l)" != 17 ] || los_17 > respaldos/servicios-detenidos.txt
  # con TEST caido (paso 0) no hay 17 que anotar: se detiene lo que ande, y queda anotado para «reabrir»
  [ ! -e pase/estado/caido ] || [ -e pase/estado/base-tocada ] || los_17 > respaldos/servicios-detenidos.txt
  [ -e pase/estado/caido ] || [ "$(cat respaldos/servicios-detenidos.txt 2>/dev/null | wc -l)" = 17 ] || { echo "PARAR: no son 17"; return; }
  los_17 | xargs -r docker stop | wc -l
  [ "$(los_17 | wc -l)" = 0 ] && echo SEGUIR || echo "PARAR: alguno sigue andando"
}
detener
```

Tiene que salir `SEGUIR`. Se puede repetir: si el despliegue quedó a la mitad, detiene lo que haya andando; si ya terminó, no detiene nada. La base, Kafka y Coolify siguen andando.

**No se saltea ningún aviso en Kafka.** El salto del grupo de `notificaciones` fue de una sola vez, en un pase anterior; repetirlo perdería avisos de seguridad.

Después, construir:

<!-- pase: desplegar | juez=desplegado | toca-la-base -->
```bash
rm -f ultimo-fallido ultimo-fallido.reintento # repetir a mano no espera los minutos del reintento automatico
/opt/aportaya/bin/reconstruir-si-cambio.sh; tail -n 60 logs/autodespliegue.log
```

**Se construye en el servidor.** Hoy TEST no puede usar imágenes hechas por el CI: ningún trabajo las publica y el compose las pide con `pull_policy: never`. El guion ya construye de a un servicio por vez.

Tarda: construye los 17 servicios y los sitios, de a uno. Tiene que terminar en `listo en <código>`. El orden entre servicios
ya lo pone el despliegue, no hay que hacer nada. Por eso no importa que cada cambio pida su propio orden: el esquema va siempre primero y los
servicios se reemplazan todos juntos, con la entrada cerrada. **No desplegar servicios sueltos a mano desde Coolify**: ahí sí el orden importa
(`entregas` antes que `nucleo-financiero`; `identidad` antes que `nucleo-financiero`, `cumplimiento` antes que `publicidad`, `garantia` antes que el backoffice, `grupos`, después `aportes` y después `nucleo-financiero` (condiciones 219, 227 y 228; sin `grupos` primero no se puede aprobar ningún reembolso de cuota; si `nucleo-financiero` sube antes que `aportes`, no se rompe nada, pero la app no muestra el comprometido y no se cierran billeteras hasta que suba); con la 286, la app publicada antes que `nucleo-financiero`; con la 302, que entra en este pase, `identidad` y `notificaciones` antes que `grupos`, y mientras convivan dos versiones, invitar por número puede dar `503`: se reintenta y no queda nada a medias; con la 102, `tarifas` antes que `cumplimiento`; y `publicidad` al final; todo después del esquema).

Si dice `SIN DESPLEGAR` y `faltan en Coolify variables de cuentas de servicio`, no se tocó nada: cargar en Coolify las que nombra y repetir el comando.
Si no se puede resolver en el momento, reabrir como estaba: primero los servicios, `xargs docker start < respaldos/servicios-detenidos.txt`; cuando estén sanos, `docker start $(docker ps -aq --filter name='^gateway-' | head -1)`; y seguir con el paso 8 para volver a
prender lo automático **solo después** de que la orquestadora deshaga la fusión en `test`. Sirve únicamente con ese mensaje: con cualquier otro, ver abajo.

El guion nuevo repite solo si aparece `deadlock detected` (299). Si igual termina en `esquema: FRENADO`, la base quedó como estaba: repetir `bash pase/pase.sh desplegar`.

Con cualquier otro `SIN DESPLEGAR`: **no abrir el gateway**. La base ya puede tener el esquema nuevo y el código viejo falla con él. Corregir
la causa y repetir, o volver atrás.

Después, otra vez la comparación de grupos contra el libro. Tiene importes: se guarda en el servidor y no se copia a ningún lado.

<!-- pase: desplegar | juez=grupos -->
```bash
( umask 077; texto pase despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql | sql -X > respaldos/grupos-despues-del-pase.txt ); tail -3 respaldos/grupos-despues-del-pase.txt
```

Tiene que dar las mismas filas que antes del pase, o menos. Si hay más, avisar a E15.

El tarifario, ya con los datos iniciales cargados: no puede faltar ninguna tarifa. Si dice `AVISAR` por una tarifa que cobra, mostrarla a quien decide antes de abrir:

<!-- pase: desplegar | juez=tarifario_despues -->
```bash
texto pase despliegue/diagnosticos/tarifario_vigente_incompleto.sql | sql -X -v confirmado="${TARIFA_CONFIRMADA:-}"
```

Y la consulta de fondos de garantía, que no cambia nada:

<!-- pase: desplegar | juez=filas -->
```bash
texto pase despliegue/diagnosticos/fondos_con_recargo_ya_devuelto.sql | sql -X
```

Tiene que salir: `(0 rows)`. Si hay filas, seguir y avisar: cada una se corrige con un ajuste aprobado por una persona.

Y las entregas pagadas (condición 304): ya no puede quedar ninguna en `se completan solas`. Las que decían `quedan como estan` siguen igual:

<!-- pase: desplegar | sin=se completan solas|PARAR|ERROR -->
```bash
( de_d1 entregas-pagadas-sin-datos | tee respaldos/entregas-304-despues.txt ) 2>&1
```

**Cuántas veces se reinició cada contenedor**, para comparar en `confirmar`. Lo que se reinició mientras se desplegaba se avisa acá:

<!-- pase: desplegar | seguir -->
```bash
rm -f respaldos/reinicios-vistos.txt; reinicios > respaldos/reinicios-base.txt; reinicios_nuevos respaldos/reinicios-antes.txt respaldos/reinicios-base.txt | grep ' se reinicio ' | sed 's/^PARAR/AVISAR/'
[ -s respaldos/reinicios-base.txt ] && echo SEGUIR || echo "PARAR: no se pudo leer cuantas veces se reinicio cada contenedor"
```

### La configuración de Prometheus, a mano

Coolify no actualiza solo el `prometheus.yml` de la carpeta de la aplicación: lo cambia el repositorio y el servidor sigue con el de antes. Este paso lo compara con el del código del pase y, **solo si difiere**, guarda una copia en `respaldos/`, lo valida, lo copia y reinicia Prometheus. Si no vuelve a quedar listo, repone el de antes.

<!-- pase: desplegar | seguir -->
```bash
copiar_prometheus() {
  local c f n r i
  c=$(docker ps -a --format '{{.Names}}' | grep '^prometheus-' | head -1); [ -n "$c" ] || { echo "PARAR: no encuentro el contenedor de prometheus"; return; }
  f=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/etc/prometheus/prometheus.yml"}}{{.Source}}{{end}}{{end}}' "$c")
  [ -n "$f" ] && [ -f "$f" ] || { echo "PARAR: la configuracion que monta prometheus no es un archivo: «$f». Avisar"; return; }
  n=$(mktemp); git -C repo show "$PASE:despliegue/observabilidad/prometheus.yml" > "$n" && [ -s "$n" ] || { rm -f "$n"; echo "PARAR: no se pudo leer el del codigo del pase"; return; }
  if cmp -s "$n" "$f"; then rm -f "$n"; echo "prometheus.yml ya es el del repositorio: SEGUIR"; return; fi
  docker exec -i "$c" sh -c 'cat > /tmp/nuevo.yml && promtool check config /tmp/nuevo.yml' < "$n" > /dev/null || { rm -f "$n"; echo "PARAR: el prometheus.yml del repositorio no es valido. No se cambio nada"; return; }
  r=respaldos/prometheus-$(date -u +%Y%m%dT%H%M%SZ).yml; cp -p "$f" "$r" || { rm -f "$n"; echo "PARAR: no se pudo guardar el de hoy. No se cambio nada"; return; }
  echo "el de antes quedo en $r"
  # se escribe encima, sin reemplazar el archivo: el contenedor monta ese mismo
  cat "$n" > "$f" && docker restart "$c" > /dev/null; rm -f "$n"
  for i in $(seq 30); do docker exec "$c" wget -q -O /dev/null http://127.0.0.1:9090/-/ready 2> /dev/null && { echo "copiado y prometheus listo: SEGUIR"; return; }; sleep "${PASE_PAUSA:-2}"; done
  cat "$r" > "$f"; docker restart "$c" > /dev/null
  echo "PARAR: prometheus no quedo listo con el archivo nuevo; se repuso el de antes. Avisar"
}
copiar_prometheus
```

## Paso 6-B · El portal del proveedor (solo la primera vez)

Sin el portal, el negocio no puede confirmar entregas ni contestar el chat.

1. Construir la imagen:

   ```bash
   cd /opt/aportaya/repo && /opt/aportaya/bin/generar-clientes.sh
   docker build -f apps/portal-socios/docker/Dockerfile.portal-socios \
     --build-arg CONF_NGINX=apps/portal-socios/docker/nginx.desplegado.conf -t aportaya/portal-socios:test .
   cd /opt/aportaya
   ```

2. En Coolify: *New Resource* → *Docker Compose*, del mismo repositorio, rama `test`. Nombre `aportaya-portal-socios`, archivo
   `despliegue/coolify/portal-socios.yml`.
3. En el servicio `portal-socios`, poner el dominio, con `https://`. **No llenar el campo `fqdn` general.** Tiene que ser el mismo
   valor que `PORTAL_SOCIOS_URL` del paso 1. Dominio sugerido: `https://socios.aportaya.161.97.85.216.sslip.io`.
4. Desplegar esa aplicación y comprobar:

   ```bash
   P=https://socios.${DOMINIO_DE_TEST:?falta la direccion de TEST}
   curl -s -o /dev/null -w '%{http_code} portal\n' $P/; curl -s -o /dev/null -w '%{http_code} sin sesion\n' $P/api/v1/socios/mios
   ```

   Tiene que salir: `200` y `401`.

## Paso 6-C · Sellado de los grupos que quedaron pendientes

Los sellos que fallaron antes del pase quedaron apartados. Se reprocesan una sola vez, cuando `nucleo-financiero` y `transparencia` estén sanos. Definir esto en la terminal; se usa también en el paso 7:

```bash
reprocesar() ( # servicio en marcha · canal: usa su misma imagen, su red y su configuracion. No muestra ninguna variable.
  c=$(docker ps --format '{{.Names}}' | grep -E "^$1-[a-z0-9]{20,}"); [ "$(grep -c . <<< "$c")" = 1 ] || { echo "PARAR: esperaba un contenedor de $1"; exit 9; }
  case $2 in aportaya.*.*) ;; *) echo "PARAR: falta el canal"; exit 9 ;; esac
  umask 077; f=$(mktemp); trap ': > "$f"' EXIT; docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' | grep -E '^[A-Za-z_][A-Za-z0-9_]*=' > "$f"
  redes=$(docker inspect "$c" --format '{{range $r, $_ := .NetworkSettings.Networks}}{{println $r}}{{end}}' | grep .)
  n="reproceso-$(date +%s)"; docker create --name "$n" --network "$(head -1 <<< "$redes")" --memory 768m --env-file "$f" -e APORTAYA_KAFKA_REPROCESO_TOPICO="$2" -e SERVER_PORT=-1 \
    -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false -e APORTAYA_OUTBOX_HABILITADO=false "$(docker inspect "$c" --format '{{.Image}}')" > /dev/null || exit 9
  for r in $(tail -n +2 <<< "$redes"); do docker network connect "$r" "$n"; done
  timeout 300 docker start -a "$n" 2>&1 | grep -oE 'reproceso de cola muerta terminado.*|APPLICATION FAILED TO START'; s=$(docker inspect "$n" --format '{{.State.ExitCode}}'); echo "salida $s"; exit "$s"
)
```

Primero **con una cola vacía, como freno**: si no da `salida 0`, avisar y no dar el pase por bueno. Después, la de los sellos: `SERVICIO` es uno que está corriendo y lee ese canal.

```bash
sin_reprocesar aportaya.aportes.aporte_cobrado; reprocesar nucleo-financiero aportaya.aportes.aporte_cobrado
SERVICIO=CAMBIAR CANAL=aportaya.CAMBIAR.CAMBIAR
sin_reprocesar "$CANAL"; reprocesar "$SERVICIO" "$CANAL"; sleep 15; sin_reprocesar "$CANAL"
```

Después, si en el paso 3 había comisiones apartadas (rechazadas antes de la condición 28):

```bash
sin_reprocesar aportaya.tarifas.comision_devengada; reprocesar nucleo-financiero aportaya.tarifas.comision_devengada; sleep 15; sin_reprocesar aportaya.tarifas.comision_devengada
```

Tiene que terminar en `salida 0` y `0`. Si vuelve a subir, **no insistir**: cada mensaje tiene tres intentos. Avisar a E15.

Si la primera línea de los sellos no es `0`, esa cola no está vacía: avisar antes de reprocesar. Con `salida 3` quedaron mensajes que ya se intentaron tres veces y los mira una persona. Usa hasta 768 MB mientras corre, y deja un contenedor detenido llamado `reproceso-…`
con las variables del servicio: borrarlo al terminar el pase. Lo ensayé así con `nucleo-financiero`; con otros servicios, no. El guion de E10 (#995) lo reemplaza cuando entre y se ensaye.

## Paso 7 · Comprobar

<!-- pase: comprobar | juez=paginas | esperar=10 -->
```bash
docker ps --format '{{.Names}} {{.Status}}' | grep -E 'unhealthy|starting|Restarting'
B=${DOMINIO_DE_TEST:-falta-la-direccion.invalid} # la da quien corre el comando (hoja corta); sin ella, ninguna pagina contesta y es PARAR
for u in https://$B/ https://backoffice.$B/ https://app.$B/ https://api.$B/api/v1/version; do curl -s -o /dev/null -w "%{http_code} $u\n" $u; done
curl -s -o /dev/null -w '%{http_code} sin sesion\n' https://api.$B/api/v1/usuarios/yo/perfil
```

Tiene que salir: nada en la primera línea (esperar hasta 10 minutos), cuatro `200` y un `401`. Única excepción: `alarmas` figura sin salud hasta tener su cuenta, más abajo. Tiene que estar sana antes del paso 8, que vuelve a prender el vigía del servidor: si no, la reiniciaría sin necesidad.

Si algo da `502` o `503` y el servicio figura sano, esperar un minuto y repetir: el gateway tarda hasta ese tiempo en ver un servicio recreado.

Las cuentas rechazadas, otra vez (comparar en el servidor con la de antes):

<!-- pase: comprobar | info | reservado -->
```bash
( umask 077; texto pase despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql | sql -X > respaldos/cuentas-rechazadas-despues.txt ) && cat respaldos/cuentas-rechazadas-despues.txt
```

Y que ningún canal se quede sin cola de error:

<!-- pase: comprobar | juez=dos_ceros -->
```bash
for s in conversaciones notificaciones; do docker logs "$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1)" 2>&1 | grep -c 'cola(s) muerta(s)'; done
```

Tiene que salir: `0` dos veces.

**La primera alta de un grupo** (#1165). `grupos` se prepara solo al arrancar, para que esa alta no se corte por demora:

<!-- pase: comprobar | juez=precalentamiento -->
```bash
docker logs "$(docker ps --format '{{.Names}}' | grep '^grupos-' | head -1)" 2>&1 | grep -i 'precalentamiento del alta' | tail -1
```

Tiene que decir `listo en el intento`. Si dice `sin completar`, no frena, pero o la credencial de `grupos` o `transparencia` no están respondiendo: mirar el freno 2.

### Lo que agrega este pase en la base

Solo lee. Las columnas, restricciones y disparadores del reenvío; que nadie haya usado el reenvío, que está apagado; y que los meses de 2028 existan y empiecen donde termina 2027:

<!-- pase: comprobar | seguir -->
```bash
lo_nuevo() {
  sql -tA <<'Q'
WITH t(x) AS (VALUES ('aportes.webhook_pasarela'), ('comun.bitacora_evento'), ('comun.registro_acceso_datos')),
r AS (SELECT
  (SELECT count(*) FROM information_schema.columns WHERE table_schema = 'entregas' AND table_name = 'orden_desembolso' AND column_name ~ '^(constancia_|reenvio_)') AS columnas,
  (SELECT count(*) FROM pg_constraint WHERE conrelid = 'entregas.orden_desembolso'::regclass AND conname IN ('ck_orden_desembolso_constancia', 'ck_orden_desembolso_reenvio')) AS restricciones,
  (SELECT count(*) FROM pg_trigger WHERE tgrelid = 'entregas.orden_desembolso'::regclass AND tgname ~ '^tg_orden_desembolso_(firma_(alta|constancia|pide|aprueba)|reenvio_aprobado|pedido_alta|pedido_nuevo|anula_pedido)$') AS disparadores,
  (SELECT count(*) FROM entregas.orden_desembolso o WHERE to_jsonb(o) ->> 'constancia_referencia' IS NOT NULL OR to_jsonb(o) ->> 'reenvio_pedido' IS NOT NULL) AS usados,
  (SELECT count(*) FROM t, generate_series(1, 12) m WHERE to_regclass(x || '_2028' || lpad(m::text, 2, '0')) IS NOT NULL) AS meses,
  (SELECT count(*) FROM t WHERE substring(pg_get_expr((SELECT relpartbound FROM pg_class WHERE oid = to_regclass(x || '_202712')), to_regclass(x || '_202712')) FROM 'TO \(''([^'']+)') =
       substring(pg_get_expr((SELECT relpartbound FROM pg_class WHERE oid = to_regclass(x || '_202801')), to_regclass(x || '_202801')) FROM 'FROM \(''([^'']+)')) AS sin_hueco)
SELECT format('columnas %s/10 · restricciones %s/2 · disparadores %s/8 · reenvios %s · meses de 2028 %s/36 · sin hueco %s/3', columnas, restricciones, disparadores, usados, meses, sin_hueco)
    || CASE WHEN (columnas, restricciones, disparadores, usados, meses, sin_hueco) = (10, 2, 8, 0, 36, 3) THEN E'\nSEGUIR' ELSE E'\nPARAR' END FROM r;
Q
}
lo_nuevo
```

Con `PARAR`, no abrir: avisar a la orquestadora con la línea de cantidades.

### Que el gateway encuentre a todos

Un servicio sano no alcanza: el gateway tarda uno o dos minutos en encontrar a uno recreado (130 segundos en el ensayo de T1), y mientras tanto contesta `503` (`AP-BOR-02`). Un pase bueno parecería malo. **Antes de los frenos:**

<!-- pase: comprobar | seguir -->
```bash
gateway_ve() {
  docker exec "$1" bash -c '
    mal=0 n=0; f=/opt/aportaya/kong.yml
    pedir() { exec 3<>"/dev/tcp/$1/$2" && printf "GET %s HTTP/1.0\r\nHost: localhost\r\n\r\n" "$3" >&3 && timeout 5 cat <&3; exec 3>&-; }
    if grep -qE "^ *host: [a-z-]+\.upstream" $f; then
      for u in $(grep -oE "[a-z-]+\.upstream" $f | sort -u); do n=$((n+1))
        pedir 127.0.0.1 8001 "/upstreams/$u/health?balancer_health=1" 2>/dev/null | grep -qE "\"health\":\"HEALTHY\"" || { echo "no lo ve: ${u%.upstream}"; mal=1; }; done
    else
      for h in $(sed -nE "s/^  host: ([a-z-]+)$/\1/p" $f | sort -u); do n=$((n+1))
        pedir "$h" 8080 /actuator/health/readiness 2>/dev/null | head -1 | grep -q " 200" || { echo "no contesta: $h"; mal=1; }; done
    fi; [ "$n" -ge 17 ] && [ $mal = 0 ] && echo SEGUIR || echo ESPERAR'
}
for i in $(seq 30); do V=$(gateway_ve "$(docker ps --format '{{.Names}}' | grep '^gateway-' | head -1)"); [ "$(tail -1 <<<"$V")" = SEGUIR ] && break; sleep 10; done; sleep 60; gateway_ve "$(docker ps --format '{{.Names}}' | grep '^gateway-' | head -1)"
```

Tiene que decir `SEGUIR`. Si a los cinco minutos dice `ESPERAR`, nombra a quién no encuentra: mirar ese servicio. El minuto del final es a propósito: si un servicio se reinició varias veces seguidas, el gateway puede contestar `503` unos 30 segundos más, ya con todo sano.

**En cualquier comprobación de este paso, ante un `503`: esperar un minuto y repetirla una vez.** Si se repite, es una falla. Vale también antes y durante el pase, mientras corre el Kong anterior (R4).

**Crear un grupo de prueba**, con una persona de prueba, antes de abrir. Si falla, los circuitos de `grupos` pueden haber quedado abiertos mientras arrancaban los demás (R4, #1165): cargar `GRUPOS_PRECALENTAMIENTO_HABILITADO=false`, redesplegar `grupos` y repetir.

### Seis frenos, antes de avisar que TEST volvió

El paso 6 ya abrió la entrada. **Si uno dice `PARAR`, cerrarla en el momento** con `docker stop $(docker ps -q --filter name='^gateway-')`, resolver y repetir `comprobar`: vuelve a abrir la entrada solo, y mira todo otra vez.

**1 · Ningún canal sin crear.** La misma comparación del paso 5-B, ahora con todo arriba:

<!-- pase: comprobar | seguir -->
```bash
docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list | sort -u > respaldos/canales-existentes.txt
[ "$(wc -l < respaldos/canales-esperados.txt)" -gt 100 ] && [ -z "$(comm -23 respaldos/canales-esperados.txt respaldos/canales-existentes.txt)" ] && echo SEGUIR || { comm -23 respaldos/canales-esperados.txt respaldos/canales-existentes.txt | head -20; echo PARAR; }
```

Con `PARAR`, repetir `crear-topicos.sh`.

**2 · Las cuentas de servicio entran.** Es «Un token por cada cuenta de servicio», más abajo: hacerlo ahora. Si alguna falla, se resincroniza como dice el paso 1. **Que todo esté sano no prueba nada:** con las variables cargadas y la cuenta sin crear en la base, los 18 quedan sanos y la persona lee un error que manda a buscar por otro lado (T1 lo ensayó). Además:

<!-- pase: comprobar | dice=^fin$ | sin=: [1-9] -->
```bash
for c in $(docker ps --format '{{.Names}}'); do n=$(docker logs "$c" 2>&1 | grep -c 'sin credencial de servicio'); [ "$n" = 0 ] || echo "$c: $n"; done; echo fin
```

Tiene que salir solo `fin`. Si nombra a alguien, repetir al minuto: si el número sube, su cuenta no está creada o tiene otra clave, **`PARAR`**. Ese aviso sale recién cuando alguien usa la función, así que `fin` solo no reemplaza el control de los tokens.

**3 · Los eventos salen.** Con las funciones del paso 3:

<!-- pase: comprobar | seguir -->
```bash
sin_publicar | tee respaldos/eventos-despues-1.txt; sleep 300; sin_publicar > respaldos/eventos-despues-2.txt; bajando respaldos/eventos-despues-1.txt respaldos/eventos-despues-2.txt
```

Con `PARAR`, repetir una vez. Si el mismo servicio no baja, seguir `docs/operacion/alarmas/ALR-03-cola-detenida.md`. **Nunca marcar eventos como publicados a mano.** Antes de cerrar el pase tienen que estar todos en `0`.

**Cuando el 3 dé `SEGUIR`, mirar lo que quedó sin asentar** (no es un freno): `atrasados | tee respaldos/asientos-atrasados-despues.txt`. Con `(0 rows)`, no hay nada que hacer. Si quedan filas, esperar diez minutos y repetir. Las que sigan se resuelven **otro día**, con el visto de Contabilidad, con la herramienta de #1172 (T1), que **no va en este pase**: acá solo se anotan. Puede contar de más algún hecho ya asentado; reenviarlo no lo duplica. **Nunca cargarlos a mano:** quedarían dos veces.

**4 · Los retiros de negocios, apagados** (condición 206). No alcanza con el valor por omisión: se mira el servicio ya levantado, lo que recibió y lo que leyó. Con la función `apagados` del paso 1-D:

<!-- pase: comprobar | seguir=2 -->
```bash
apagados
c=$(docker ps --format '{{.Names}}' | grep '^nucleo-financiero-' | head -1); [ -n "$c" ] && [ "$(docker logs "$c" 2>&1 | grep -oE 'interruptor aportaya\.socios\.retiros\.habilitados=[a-z]*' | tail -1)" = 'interruptor aportaya.socios.retiros.habilitados=false' ] && echo SEGUIR || echo PARAR
```

Tiene que decir `SEGUIR` dos veces. Después, en el portal del proveedor, con quien administra un negocio de prueba: el menú no muestra «Retirar», y al abrir a mano la dirección `/retirar` no se puede cargar un importe. Si aparece un aviso, dice «Los retiros todavía no están habilitados». El servidor rechaza el pedido directo con `AP-CU149-01`; ese intento se hace en el ensayo final. **No se encienden sin el visto de R7**, aunque sus arreglos ya estén en `dev`.

Y las devoluciones por QR, también apagadas (#1174, condición de R7):

<!-- pase: comprobar | seguir -->
```bash
for c in $(docker ps --format '{{.Names}}'); do docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' | grep -E '^(REVERSO_DE_(PAGO|CUOTA)_CON_QR|REEMBOLSO_DE_OTROS_CANALES)_HABILITADO=' | grep -vE '=(false)?$'; done | grep . && echo PARAR || echo SEGUIR
```

Reembolsos de cuotas (condición 38): el servidor rechaza con `AP-CU19-20` pedir o aprobar los que no salieron de la billetera; T2 lo prueba en el ensayo final. Además, repetir la consulta de solo lectura del paso 3: tiene que dar las mismas filas que antes del pase, ninguna más.

<!-- pase: comprobar | seguir=2 -->
```bash
( umask 077; texto guia consultas/reembolsos_ejecutados_sin_devolver.sql | sql -X > respaldos/reembolsos-despues-del-pase.txt )
[ -s respaldos/reembolsos-antes-del-pase.txt ] && grep -q ROLLBACK respaldos/reembolsos-despues-del-pase.txt && cmp -s respaldos/reembolsos-antes-del-pase.txt respaldos/reembolsos-despues-del-pase.txt && echo SEGUIR || echo PARAR
( umask 077; texto guia consultas/reversos-de-cuotas-por-qr.sql | sql -X > respaldos/reversos-qr-despues.txt )
grep -q ROLLBACK respaldos/reversos-qr-antes.txt && cmp -s respaldos/reversos-qr-antes.txt respaldos/reversos-qr-despues.txt && echo SEGUIR || echo PARAR
```

**5 · El teléfono de un integrante no se comparte** (condiciones 210 y 211). `CONTACTO_EN_GRUPO_HABILITADO` no se carga:

<!-- pase: comprobar | seguir -->
```bash
c=$(docker ps --format '{{.Names}}' | grep '^identidad-' | head -1); v=$(docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^CONTACTO_EN_GRUPO_HABILITADO=//p'); [ -n "$c" ] && [ "${v:-false}" = false ] && echo SEGUIR || echo PARAR
```

En la app, el detalle de un integrante muestra su reputación, y no su teléfono.

**6 · Ninguna entrega apartada** (E15). Si las dos versiones de `nucleo-financiero` se cruzan unos segundos, una entrega adelantada puede quedar en la cola de error:

<!-- pase: comprobar | dice=^0$ -->
```bash
sin_reprocesar aportaya.entregas.desembolso_acreditado
```

Tiene que dar `0`. Si no: `reprocesar nucleo-financiero aportaya.entregas.desembolso_acreditado; sleep 15`, y repetir. No la asienta dos veces.

### Las alarmas andan

El evaluador es el servicio `alarmas` del compose, y viene con #1164 (E6). Revisa las reglas cada 60 segundos. Sin ese PR nadie las revisa: **no se abre TEST**.

1. Con el esquema nuevo ya aplicado, se crea su cuenta, y la de `notificaciones`. Repetirlo no cambia nada:

<!-- pase: comprobar | juez=cuentas_nuevas -->
```bash
bash pase/cuentas.sh notificaciones alarmas 2>&1 | grep -v '^\[aviso\]' | tail -20
for s in notificaciones alarmas; do [ -s /opt/aportaya/secretos/$s-cuenta-servicio-test.env ] && echo "archivo $s" || echo "SIN ARCHIVO $s"; done
```

   Usa los valores de los archivos preparados en el paso 1, que ya están en Coolify: no hay que cargar nada ni redesplegar por esto. `ALARMAS_BD_CLAVE` 🔒, de 24 caracteres o más, va desde el paso 1.
2. Comprobar que está sano, que tarda hasta tres minutos, y pedir la alarma de prueba:

<!-- pase: confirmar | juez=alarma -->
```bash
A=$(docker ps --format '{{.Names}}' | grep '^alarmas-' | head -1); docker inspect -f '{{.State.Health.Status}}' "$A"
docker exec "$A" python3 -B /alertas/evaluar_alarmas.py --prueba; sleep 120
sql -c "SELECT rol_destinatario, creado_en, leido_en IS NOT NULL AS vista FROM notificaciones.aviso_interno WHERE titulo = 'Alarma: prueba de alarmas' AND creado_en > now() - interval '15 minutes' ORDER BY creado_en DESC"
```

**Antes de mirar la campana, cerrar sesión en el backoffice y volver a entrar.** El pase les pone departamento a los cargos de sistema, y la sesión abierta de antes no lo toma: la campana puede verse vacía.

Tiene que decir `healthy`, y una persona de Sistemas tiene que **verla en la campana y marcarla como leída**: al menos una fila con `vista` en `t`. Si en cinco minutos no llegó, las demás tampoco llegan: cerrar la entrada y avisar a E6.

3. **El correo**, recién con la campana comprobada (`POST /identidad/avisos/superusuarios` ya está en `dev`): `ALARMAS_CORREO_HABILITADO=true`, redesplegar `alarmas`, repetir la prueba y confirmar que llegó a la casilla. Sin esa operación queda en `false`, y se anota que las alarmas llegan solo a la campana.
4. **Si el evaluador se calla:** `notificaciones` avisa a los 10 minutos (ALR-44). Con `ALARMAS_VIGIA_HABILITADO` sin cargar, queda encendido. Si se caen los dos a la vez, el vigía del servidor los levanta y lo anota en su bitácora, pero **no le avisa a nadie**: el día del pase, una persona mira esa bitácora.
5. **ALR-60, accesos de negocio sin avisar** (nueva): al arrancar, `publicidad` tiene que avisar a los chats quién atiende cada negocio, y hasta entonces cuenta filas viejas. Avisa hasta 200 por segundo, así que baja sola en segundos, y la alarma necesita 5 minutos seguidos para sonar. `confirmar` no la mira: busca solo la alarma de prueba, por su título. Si suena, es una falla: seguir `docs/operacion/alarmas/ALR-60-accesos-de-negocio-sin-avisar.md`.
6. Una cola detenida (ALR-03) suena entre 16 y 18 minutos después de trabarse. Por eso el freno 3 no se reemplaza con la alarma.

### Entre comprobar y confirmar

**Este pase no pide ningún redespliegue en Coolify ni cambiar variables.** Con `comprobar` en `SEGUIR`, las personas de prueba hacen la lista de abajo. **Quince minutos después de que terminó `desplegar`**, `bash pase/pase.sh confirmar`; alguien de Sistemas tiene que mirar la campana y marcar la alarma como leída. **«Sistemas»** es quien tiene el cargo `SYSTEMS_ADMIN` (Administrador técnico de servicios); si nadie lo tiene, el aviso le llega a `ADMIN_PLATAFORMA`.

**Probar las tres operaciones de dos personas**, con datos inventados: una pide y otra distinta aprueba, en el backoffice. Quien pidió no puede aprobar. No cambiar el administrador de un grupo real de quienes prueban.

**Que el gateway vea a todos:**

<!-- pase: confirmar | seguir | esperar=10 -->
```bash
gateway_ve "$(docker ps --format '{{.Names}}' | grep '^gateway-' | head -1)"
```

**Descargos aceptados** (condición 261; freno para cerrar el pase). Quince minutos después de tener arriba `garantia`, que publica, y `aportes`, que aplica, correr `descargos` (paso 3) otra vez:

<!-- pase: confirmar | juez=descargos | reservado -->
```bash
( umask 077; descargos > respaldos/descargos-despues-del-pase.txt 2>&1 ); cat respaldos/descargos-despues-del-pase.txt
```

- `SE_ANULA`: sin filas.
- `ESPERA_UN_PAGO`: sin filas. Es un pago ya mandado cuyo débito todavía no contestó, y dura segundos. No frena el pase. Si sigue, mirar que `nucleo-financiero` esté arriba y su cola.
- `PARA_TESORERIA`: la misma cantidad que muestra el backoffice en Operación → Pagos sin aplicar → Recargos por devolver. Los devuelven dos personas, por pantalla.

Si `SE_ANULA` sigue con filas, **PARAR**: mirar en Sistemas → Eventos y reprocesar el aviso. Repetirlo no hace el efecto dos veces (E6). Nadie corrige datos a mano.

**Compras con el plazo cumplido** (condición 250; freno para cerrar el pase). Quedaron encendidas en el segundo pase; acá se comprueba que sigan corriendo:

1. Con el pase desplegado y `publicidad` sano, volver a contar las entregas sin pagar:

<!-- pase: comprobar | seguir -->
```bash
m=$(sin_pagar -tA -F'|' | awk -F'|' '$1 == 1 {v=1; n += $4} END {print v ? n+0 : "sin leer"}'); [ "$m" = 0 ] && echo SEGUIR || echo "PARAR: $m"
```

   Con `PARAR`, avisar a la orquestadora, a E1 y a E3 con la cantidad. **Nadie corrige datos a mano.** El pase queda sin cerrar hasta que diga `SEGUIR`.

2. Comprobar que sigue encendido y que corre:

<!-- pase: confirmar | seguir=2 | reservado | esperar=6 -->
```bash
plazos_andan() {
  local c v p t mal=0
  c=$(docker ps --format '{{.Names}}' | grep '^nucleo-financiero-' | head -1)
  v=$(docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^APORTAYA_RETENCION_VENCIMIENTO_CRON=//p')
  case "$v" in ''|-) echo "apagado, o la variable no llega al servicio"; mal=1;; *) echo "encendido";; esac
  p=$(docker ps --format '{{.Names}}' | grep '^prometheus-' | head -1)
  t=$(docker exec "$p" wget -qO- 'http://127.0.0.1:9090/api/v1/query?query=time()-max(retenciones_vencidas_ultima_corrida)' | sed -nE 's/.*"value":\[[0-9.]+,"(-?[0-9]+)[^"]*"\].*/\1/p')
  if [ -n "$t" ] && [ "$t" -ge -60 ] && [ "$t" -le 300 ]; then echo "ultima corrida hace $t segundos"; else echo "sin corridas en los ultimos 5 minutos: ${t:-sin dato}"; mal=1; fi
  [ $mal = 0 ] && echo SEGUIR || echo PARAR
}
plazos_andan
vencidas | tee respaldos/compras-vencidas-despues.txt; n=$(vencidas -tA -F'|' | awk -F'|' '$1 == 1 {v=1} $2 == "t" {n += $6} END {print v ? n+0 : "sin leer"}'); [ "$n" = 0 ] && echo SEGUIR || echo "PARAR: $n"
```

Tienen que salir dos `SEGUIR`. Con `PARAR`, esperar un minuto y repetir una vez: puede haber vencido otra. Si se repite, avisar a E1.

**Si más adelante TEST está caído cerca de un día o más**, antes de levantarlo se repiten los tres pasos: apagado, contar, encender.

**Listas simuladas** (condición 216) y **revisión del poder del representante** (condición 116): entran en este pase. `preparar` pide `CRIBADO_LISTAS_SIMULADAS=true` y `CRIBADO_DOBLE_DISPONIBLE=true`, y comprueba el perfil del servicio. El poder y los documentos sueltos de un negocio los abre solo Cumplimiento, escribiendo el motivo; a Publicidad se los niega.

**Alta de un negocio, con plaza y rubro** (#1178). Hacen falta **dos personas distintas con `OPERADOR_PUBLICIDAD`**: una lo carga y otra lo aprueba. Contar cuántas hay:

<!-- pase: preparar | juez=dos -->
```bash
sql -tAc "SELECT count(DISTINCT a.usuario_id) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id JOIN identidad.usuario u ON u.id = a.usuario_id WHERE r.codigo = 'OPERADOR_PUBLICIDAD' AND u.estado = 'ACTIVO' AND u.eliminado_en IS NULL AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())"
```

Tiene que dar `2` o más. Si falta, se invita como dice el paso 7-C. Con un negocio inventado: cargarlo, aprobarlo con la otra persona y ver que aparezca. **Sin negocios reales.** Si no se puede aprobar porque falta el control de listas, no es una falla: anotarlo y avisar.

**Anuncios en la app** (#1178). Nadie carga una campaña real en TEST. Una campaña de prueba la carga una persona y la aprueba otra: quien la hizo no puede aprobarla. Tiene que verse en la app, con la marca de publicidad, y en ninguna pantalla donde se confirma un pago.

**Apelaciones** (condición 214), si el pase la trae: para probarla en TEST hacen falta **dos oficiales de Cumplimiento distintos**, porque quien rechazó el descargo no puede resolver la apelación.

**Avisar a todo el personal, apenas se reabre:** cerrar sesión en el backoffice y volver a entrar. Quien siga con la sesión de antes va a ver rechazos
en algunas pantallas hasta que se renueve sola, hasta 14 minutos. No es una falla del pase.

Desde ahora, asignar los roles `ANALISTA_CUMPLIMIENTO` o `COMPLIANCE_ANALYST` pide la aprobación de **otra persona**.

Avisar además a estas áreas, si el pase trae esos cambios de E13. Rige con la sesión nueva:

| Área | Qué cambia |
|---|---|
| Tesorería | **Deja de conciliar la custodia** (#1082). Avisarle antes del pase |
| Contabilidad | Concilia la custodia (#1082) |
| Gerencia de finanzas | Puede acreditar recargas (#1082) |
| Cumplimiento | Responder un requerimiento de la autoridad lleva dos personas: una prepara y otra aprueba (`-h10`) |

**Interruptores.** El valor que cada servicio leyó de verdad, no el que dice Coolify:

<!-- pase: confirmar | juez=interruptores -->
```bash
for c in $(docker ps --format '{{.Names}}'); do docker logs "$c" 2>&1 | grep -oE 'interruptor aportaya[^ ]+|interruptor cumplimiento[^ ]+' | tail -n 40 | sort -u | sed "s/^/$c /"; done | tee respaldos/interruptores-despues-del-pase.txt
grep -E 'segundo-factor|consumo-de-|modelo-a|dinero-real|retiros.habilitados|doble-local|entrega-reenvio' respaldos/interruptores-despues-del-pase.txt
```

Tiene que decir `true` en los `exigir-segundo-factor` y en los `consumo-de-…`, y `false` en `modelo-a`, `dinero-real`, `retiros.habilitados`,
`doble-local` y `entrega-reenvio`. Si un servicio no arranca y su registro dice `Interruptores con un valor que no es exactamente true o false`, corregir en Coolify la variable que
nombra: sin espacios, mayúsculas ni comillas.

**Que todo esté en verde no alcanza.** Con las cuentas de prueba `SINT-E2E-*`, desde la app y el backoffice:

- [ ] Entrar, y ver el saldo.
- [ ] Transferir entre las dos cuentas y comprar en la tienda: tiene que pedir el código las dos veces.
- [ ] Intentar transferir y comprar **sin código**: tiene que rechazarlo y el saldo no cambia. Ya se ensayó en Docker con la rama de #1037; en TEST se comprueba con una app sin actualizar.
- [ ] **`fichas`** (paso 3) dice `SEGUIR`. Con `PARAR`, TEST no se abre.
- [ ] **Antes de avisar que TEST volvió**, avisar a quienes prueban: **«actualizá la app antes de entrar»**, con la dirección del APK nuevo: `https://github.com/PabloArauzCaballero/PasanakuBackend/releases`. El texto está en [AVISO-A-QUIENES-PRUEBAN.md](./AVISO-A-QUIENES-PRUEBAN.md). No contar con que la app vieja avise sola: falta que T1 lo compruebe.
- [ ] Avisarles también que, en el backoffice, entrar a una pantalla que no es de su cargo los devuelve al Tablero sin explicación. Es lo esperado: el aviso llega después de TEST.
- [ ] Y que, después de varios intentos con la contraseña actual equivocada, **cambiarla pide esperar**, hasta una hora (condición 258). No es una falla. Quien no pueda cambiarla usa «Olvidé mi contraseña»: no espera, y cierra todas las sesiones, también la de un teléfono que quedó abierto.
- [ ] Iniciar un grupo.
- [ ] **Bandeja de avisos** (#1202): abrir los avisos en la app, ver uno, marcarlo como leído, y que la cantidad sin leer baje. La otra cuenta de prueba no ve los avisos de la primera.
- [ ] **Anular una invitación** (312): invitar por número y anularla desde la app. El enlace anulado ya no sirve. Después, invitar a otro número sin cerrar la app (311): tiene que salir otra invitación.
- [ ] **Invitación de otra persona** (309): abrir el enlace con una cuenta que no es la invitada. La app explica qué pasa, sin mostrar el número.
- [ ] **Entrega pagada** (304): si hay una entrega pagada de prueba, se ve con su fecha y su monto.
- [ ] **Ticket vencido** (306): un ticket sin tomar que pasa su plazo aparece en la campana de quien atiende, y no en la de otros cargos.
- [ ] **Invitar por número, de verdad** (R6; freno, antes de mandar el aviso). Quien creó un grupo de prueba invita al número de la otra cuenta de prueba: tiene que aparecer el enlace en pantalla, y la otra persona tiene que poder abrirlo. Si dice «probá en un minuto», esperar un minuto y repetir. Si vuelve a pasar, revisar la cuenta de servicio de `grupos`: `bash pase/cuentas.sh --comprobar`. **No avisar a quienes prueban hasta que salga.**
- [ ] Activar un autenticador, con el código que llega por correo.
- [ ] En el backoffice, **con una sesión nueva**: entrar y abrir el libro de asientos.
- [ ] Pedir y descargar un extracto desde la app. Si responde 503, falta la cuenta de servicio de `nucleo-financiero`.
- [ ] **Extracto de un solo día**, de una cuenta de prueba con movimientos hechos **entre las 20:00 y las 24:00 de Bolivia**: sale, con todos los movimientos de ese día y ninguno del siguiente. Si ninguna cuenta de prueba operó a esa hora, hacer una transferencia esa noche y pedirlo al día siguiente.
- [ ] **Alta de un cliente nuevo, completa:** registrarse en la app con datos inventados, subir el documento y las fotos, aprobarlo desde Cumplimiento,
      y volver a entrar. Tiene que quedar activo y con su billetera.
- [ ] **Requerimientos de la UIF**, si el pase trae la doble firma de E13: hay dos personas distintas, una con el permiso de gestionar y otra con el de aprobar. Una prepara la respuesta y la
      otra la aprueba. Hacerlo con el backoffice nuevo y la sesión renovada: con una pestaña vieja la respuesta quedaría preparada y sin entregar.
- [ ] **Dar un rol** a una persona de prueba del personal desde el backoffice. Si es un rol de riesgo alto, tiene que pedir una segunda persona.

- [ ] Registrar o cambiar la cuenta para retirar: la app pide el código y la guarda. Con un código equivocado, **no guarda nada**. El mismo número con otro banco, tipo o moneda se rechaza (`AP-CU18-19`). Para retirar a esa cuenta hay que esperar un día (7-B).
- [ ] **Dos transferencias iguales** (286), a la misma persona y en menos de 5 minutos: la segunda avisa (`AP-CU12-25`) y no mueve plata hasta confirmar que es otra. Con la app sin actualizar, la segunda no se puede mandar.
- [ ] **Dos retiros iguales** (condición 205): pedir uno, y enseguida otro con el mismo importe a la misma cuenta. El segundo se rechaza, el saldo no baja de nuevo, y la app dice por qué. Si muestra «Algo salió mal de nuestro lado», avisar a la orquestadora. Si en TEST no hay quien conteste por el proveedor de prueba, el primero queda en camino y sigue frenando otro igual.
- [ ] **Reintentos** (condiciones 284 y 181; su app entra en este pase). Con el teléfono: transferir, retirar y comprar, cortando la red apenas se confirma; cerrar la app, volver a abrirla y reintentar. Cada vez tiene que quedar **un solo movimiento** y el saldo bajar una vez.
- [ ] **Tres intentos que tienen que ser rechazados** (condición 185), con la sesión de quien administra un grupo de prueba. Los tres dan `422` y «Todavía no está disponible», y el grupo queda igual. Un `404` no sirve de prueba: es que el grupo no es de esa persona.
      - Disolver: `POST /garantia/grupos/{grupoId}/disolucion` con `{"causal":"CAUSA_GRAVE","motivo":"prueba de instalación"}` → `AP-CU67-07`.
      - Votar una disolución: `POST /acuerdos`, con la cabecera `Idempotency-Key`, y `{"grupoId":"…","tipo":"DISOLUCION","descripcion":"prueba de instalación","diasVotacion":7}` → `AP-CU63-07`.
      - Traspasar un cupo: lo mismo con `"tipo":"TRASPASO_CUPO"`, `"referenciaAfectadaId"` (un cupo) y `"usuarioEntranteId"` (otro integrante) → `AP-CU63-09`.
      - Reemplazar: `POST /incumplimientos/{expedienteId}/reemplazo` → `AP-CU66-09`. Necesita un expediente de mora; si no hay, alcanza con el registro de arranque, abajo.
      - Si alguno avanza, **parar** y avisar: no se da TEST por abierto.

Ninguna puede mostrar un error inesperado. Por último, repetir tres consultas del paso 3: asientos descuadrados en `0`; tipo de cambio, con `BOB a USD` en `SEGUIR`; y ancho de las columnas de avisos, en `255`.

**Cuotas pagadas con su cobro en el libro, y los tres interruptores apagados.** En la misma terminal del paso 3 (si se cerró, volver a pegar las dos funciones, de los pasos 1-D y 3):

<!-- pase: confirmar | seguir=2 -->
```bash
cuotas_sin_cobro | tee respaldos/cuotas-sin-cobro-despues.txt | awk -F'|' '{print} !/^solo informa/ {n++; if ($2!="0") m++} END {if (m) print "AVISAR: hay cuotas sin cobro; cuales son nuevas lo dice el comando que sigue"; print (n==3) ? "SEGUIR" : "PARAR"}'
apagados
```

<!-- pase: confirmar | juez=dinero | reservado -->
```bash
( umask 077; dinero > respaldos/dinero-despues.txt ); cat respaldos/dinero-despues.txt
```

El segundo compara fila por fila con lo anotado al cerrar, también las entregas sin asiento. **Una sola fila nueva es `PARAR`, aunque la cantidad sea la misma: el pase no se da por cerrado.** Las que ya estaban salen como `AVISAR`: siguen sin explicar, y van a la orquestadora, a Contabilidad y a E11. Los identificadores quedan en el servidor, en `respaldos/dinero-nuevo.txt` y `respaldos/dinero-viejo.txt`. Repetirla también al terminar el paso 8, con todo prendido de nuevo.

**Permisos de la base** (condición 131). Solo lee:

<!-- pase: confirmar | seguir -->
```bash
git -C repo fetch -q origin "$GUIA"
texto guia consultas/permisos-de-la-base.sql | sql -XtA
```

Tiene que decir `SEGUIR`. **No correr en su lugar la prueba de humo del esquema (`prueba_humo.sql`) sobre esta base:** siembra operaciones de prueba y las deja guardadas.

**Registros de los sitios** (condición 191). Los de antes del pase se van con sus contenedores. Comprobar que no quede ninguno viejo, ni una copia en otro lado. Solo lee, y no muestra el contenido de los registros:

<!-- pase: confirmar | info -->
```bash
docker ps -a --format '{{.Names}} {{.Image}} {{.CreatedAt}}' | grep -E 'aportaya/(web|movil-web|backoffice|portal-socios)'
docker ps -a --format '{{.Names}} {{.Image}}' | grep -iE 'loki|promtail|alloy|vector|fluent' || echo "sin copiador de registros"
docker ps -q | xargs docker inspect --format '{{.HostConfig.LogConfig.Type}}' | sort | uniq -c
docker inspect coolify-proxy --format '{{json .Config.Cmd}}' | grep -oiE 'accesslog[^", ]*' || echo "proxy sin registro de accesos en su arranque"
docker ps -q --filter ancestor=aportaya/kong:test | head -1 | xargs -r docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' | grep '^KONG_LOG_LEVEL=' || echo "gateway sin nivel de registro"
```

- Un contenedor de los sitios creado antes del pase guarda registros viejos, aunque esté detenido: avisar, con su nombre.
- Tiene que decir `sin copiador de registros` y todo en `json-file` o `local`. Con `journald`, `syslog` u otro, los registros también quedan fuera del contenedor: avisar.
- El gateway tiene que decir `KONG_LOG_LEVEL=crit`. Con ese nivel, un servicio caído se busca en su registro de accesos: `502` o `503`, con la dirección a la que llamó y el rid. La ruta no aparece en esas líneas: se encuentra con el rid en el registro del servicio, si llegó.
- **Solo si hace falta para un diagnóstico**, el nivel del gateway se sube un rato. **Mientras dure, vuelve a escribir la consulta de los pedidos**: bajarlo apenas se termina. No reinicia el contenedor ni corta los ingresos, y si no tiene las claves de identidad no hace nada. Recrear el contenedor también lo deja en `crit`.

```bash
nivel_gateway() {
  docker exec -e KONG_LOG_LEVEL="$1" "$(docker ps -q --filter ancestor=aportaya/kong:test | head -1)" bash -c '
    cd /tmp/kong-aportaya
    for f in kong.sincronizada.json kong.json; do grep -q "BEGIN PUBLIC KEY" "$f" 2>/dev/null && break; f=; done
    [ -n "$f" ] || { echo "PARAR: no hay claves de identidad a mano; no se cambia nada"; exit 1; }
    cp "$f" kong.nivel.json && KONG_DECLARATIVE_CONFIG=$PWD/kong.nivel.json kong reload && : > claves.huella'
}
# para subirlo:  nivel_gateway error        para bajarlo:  nivel_gateway crit
```

- Si el proxy muestra `accesslog`, avisar: por omisión escribe la dirección entera. Mirar también en Coolify, Servers > Proxy > Configuration, por si está en un archivo aparte.

**Devoluciones, una sola vez y cuadradas.** Con la función del paso 3:

<!-- pase: confirmar | seguir | reservado -->
```bash
devoluciones | tee respaldos/devoluciones-despues.txt
awk -F'|' '$1+0>=3 {n++; if ($4+0!=0) m++} END {print (n==4 && !m) ? "SEGUIR" : "PARAR"}' respaldos/devoluciones-despues.txt
```

Tiene que decir `SEGUIR`: nada espera, cada persona recibió su parte una vez y por su importe, y el mayor da lo mismo. Tarda unos segundos; si sigue en `PARAR` a los cinco minutos, avisar a Tesorería y no cerrar el pase.

**Cada entrega con su asiento.** Repetirla después de la entrega de prueba, y al día siguiente:

<!-- pase: confirmar | dice=^entregas sin asiento: [0-9]+$ | info -->
```bash
sql -tAc "SELECT 'entregas sin asiento: ' || count(*) FROM entregas.entrega_fondo e WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA') AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = e.id)" | tee -a respaldos/entregas-sin-asiento.txt
```

Lo esperado es `0`; el asiento tarda unos segundos. Acá solo se anota la cantidad: si hay una entrega **nueva** sin asiento, frena la comparación de arriba. Las viejas se avisan a la orquestadora, porque hace falta la herramienta de T1. No cargar asientos a mano. Si hay nuevas, mirar el interruptor, que
tiene que decir `SEGUIR`:

<!-- pase: confirmar | seguir -->
```bash
docker logs "$(docker ps --format '{{.Names}}' | grep '^nucleo-financiero-' | head -1)" 2>&1 | grep -q 'interruptor aportaya.contabilidad.consumo-de-asientos.habilitado=true' && echo SEGUIR || echo "PARAR: poner CONSUMO_DE_ASIENTOS_HABILITADO=true en Coolify y redesplegar"
```

 Con eso apagado las entregas no bajan del libro ni de la billetera del grupo.

**`identidad` y su memoria van juntas, también para volver atrás.** Con 512 MB, la versión nueva no arranca y dice por qué. No cambiar una sin la otra.

**Topes de cada contenedor.** Ninguno puede quedar por debajo de lo que tenía en vivo, ni reiniciarse ahora, ni estar sin salud:

<!-- pase: confirmar | juez=topes -->
```bash
docker ps --format '{{.Names}}' | xargs docker inspect --format '{{.Name}} cpu={{.HostConfig.NanoCpus}} memoria={{.HostConfig.Memory}} reinicios={{.RestartCount}}' | sort > respaldos/topes-despues.txt
grep '^/identidad-' respaldos/topes-despues.txt; reinicios > respaldos/reinicios-ahora.txt
```

`identidad` tiene que decir `cpu=2000000000 memoria=1073741824`. Los reinicios se comparan con la cuenta tomada al terminar `desplegar`: los viejos no frenan. El «Redeploy» crea los contenedores de nuevo, y esos empiezan de cero. Si uno se reinició, dice `PARAR` con su nombre. Al repetir `confirmar`, si no se volvió a reiniciar y está sano, sigue, pero queda siempre como `AVISAR` en el resumen. **Con dos reinicios del mismo servicio es `PARAR`, y no se borra repitiendo:** hay que encontrar la causa. Resuelta, y solo si la orquestadora lo dice, se empieza la cuenta de nuevo con `rm respaldos/reinicios-vistos.txt`. También frena un servicio detenido sin otro igual andando. Lo de otros proyectos de la máquina se avisa y no frena.

**Avisos y expedientes viejos.** En el primer arranque, los oyentes nuevos (#1102) procesan también lo que quedó guardado en Kafka. Puede verse un pico de avisos o expedientes: no es una falla.

**Confirmación para transferir y comprar, y el rechazo al cambiar la cuenta donde se cobra** (freno, antes de avisar que TEST volvió). Lo que recibió cada contenedor; una variable vieja en `false` gana aunque el código nuevo pida confirmar:

<!-- pase: confirmar | seguir -->
```bash
seg() { grep -hE '^(TRANSFERENCIA|COMPRA|CUOTA|CUENTA_DESTINO)_EXIGIR_SEGUNDO_FACTOR=' | sort -u; }
for c in $(docker ps --format '{{.Names}}'); do docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}'; done | seg | tee /dev/stderr | awk -F= '/^CUOTA_/ {if ($2!="") c++; next} $2=="true"{b++} $2!="true"{m++} END{print (b==3 && !m && !c) ? "SEGUIR" : "PARAR"}'
```

Tienen que salir tres en `true`: transferir, comprar y cuenta destino. Si dice `PARAR` por transferir o comprar, ponerla en `true` en Coolify, redesplegar y repetir. Si es por `CUOTA`, borrarla. Si es por cuenta destino, no cambiarla: avisar a la orquestadora.

Van en `true` **desde la instalación**, no después: TEST no se abre hasta que esté publicada la app del mismo commit. Lo comprueba quien opera el pase, antes de avisar que TEST volvió, con dos personas de prueba y la app nueva. **Transferir y comprar, dos veces cada una: sin código se rechaza, con código sale.**

| Operación | Sin código | Con código |
|---|---|---|
| Pagar una cuota con saldo | **Se paga como hoy, sin código** | Todavía no |
| Transferir | No sale plata | Llega, y se ve a quién |
| Comprar en el mercado | No se aparta plata | Queda la compra |
| Registrar la cuenta donde se cobra | No queda registrada | Todavía no |

Con una sola que no cumpla, **PARAR**: cerrar la entrada y avisar.

**Reemplazo, disolución y traspaso, apagados** (condición 185; freno, antes de avisar que TEST volvió):

<!-- pase: confirmar | seguir -->
```bash
sin_encender() { local mal=0 c l; for l in garantia grupos; do docker ps --format '{{.Names}}' | grep -q "^$l-" || { echo "$l: no lo encuentro"; mal=1; }; done
  for c in $(docker ps --format '{{.Names}}'); do while IFS= read -r l; do case "$l" in REEMPLAZO_Y_DISOLUCION_HABILITADO=*|TRASPASO_DE_CUPO_HABILITADO=*) case "${l#*=}" in ''|false) ;; *) echo "$c: ${l%%=*} no esta apagado"; mal=1;; esac;; esac
  done < <(docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}'); done; [ $mal = 0 ] && echo SEGUIR || echo PARAR; }
sin_encender
```

Y lo que cada servicio leyó al arrancar. Si uno solo está prendido, o no aparece, **no se abre**:

<!-- pase: confirmar | seguir -->
```bash
al_arrancar() { local mal=0 l s i c; for l in garantia:garantia.reemplazo-y-disolucion grupos:grupos.reemplazo-y-disolucion grupos:grupos.traspaso-de-cupo; do s=${l%%:*} i=aportaya.${l#*:}.habilitado; c=$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1)
  if [ -n "$c" ] && [ "$(docker logs "$c" 2>&1 | grep -oE "interruptor $i=[a-z]*" | tail -1)" = "interruptor $i=false" ]; then echo "$i: apagado"; else echo "$i: prendido, o no figura"; mal=1; fi; done; [ $mal = 0 ] && echo SEGUIR || echo PARAR; }
al_arrancar
```

Con `PARAR`, borrar la variable en Coolify, redesplegar y repetir. Además se prueban los intentos rechazados de la lista de arriba: esto solo mira la configuración.

**Lo que se inició antes no cambió:** correr otra vez la consulta de salidas de grupo del paso 3, a `respaldos/salidas-de-grupo-despues.txt`. Recién instalado tiene que dar lo mismo que antes; con lo en curso ya cancelado, las filas 1, 3, 4 y 6 en `0`.

**Un token por cada cuenta de servicio** (freno, antes de reabrir). Con lo que recibió cada contenedor:

<!-- pase: confirmar | dice=^SEGUIR: 13 cuentas -->
```bash
bash pase/cuentas.sh --comprobar
```

Tiene que terminar en `SEGUIR: 13 cuentas con token`: las once de antes, `notificaciones` y `alarmas`. Si faltan esas dos, primero crearlas y cargarlas. Que los contenedores estén sanos no alcanza: un servicio con la clave vieja arranca igual, y falla recién cuando la necesita.

**Funciones y roles de la base** (condición 131). Solo lee:

<!-- pase: confirmar | seguir=2 -->
```bash
sql -tAc "SELECT CASE WHEN count(*) > 0 AND bool_and(coalesce(array_to_string(proconfig, '|') ~ 'search_path=(.*, )?pg_temp(\||$)', false)) THEN 'SEGUIR' ELSE 'PARAR' END FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace WHERE prosecdef AND nspname !~ '^pg_' AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e')" -c "SELECT CASE WHEN bool_or(has_database_privilege(rolname, current_database(), 'TEMP')) THEN 'PARAR' ELSE 'SEGUIR' END FROM pg_roles WHERE rolname LIKE 'svc\_%'"
```

Tiene que salir `SEGUIR` dos veces.

**Restricciones sin aviso, si el pase trae #1065.** Pasarle los dos números a Cobranzas; los casos se ven en el backoffice, «Expedientes sin aviso»:

<!-- pase: confirmar | info -->
```bash
sql -c "SELECT count(DISTINCT l.usuario_id) AS personas, count(*) AS restricciones FROM garantia.lista_restriccion_interna l WHERE l.retirado_en IS NULL AND (l.vigente_hasta IS NULL OR l.vigente_hasta > now()) AND l.registro_origen_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM garantia.constancia_aviso_expediente c WHERE c.registro_id = l.registro_origen_id)"
```

**Reembolsos apartados durante el corte, si el pase trae el paquete de E11** (condición 135). Es un freno: al cerrar el pase, la última línea tiene que decir `0`:

<!-- pase: confirmar | juez=ultimo_cero -->
```bash
sin_reprocesar aportaya.aportes.reembolso_ejecutado
reprocesar nucleo-financiero aportaya.aportes.reembolso_ejecutado; sleep 15
sin_reprocesar aportaya.aportes.reembolso_ejecutado
```

`salida 0` es todo republicado. Repetirlo no paga dos veces: lo ensayé tres veces seguidas, y se pagó una. El comando de `docs/operacion/reproceso-cola-muerta.md` no arranca hasta que entre #1140.

**Otras colas que crecieron.** Cada línea es un canal con mensajes apartados nuevos: avisar a quien lo lleva.

<!-- pase: confirmar | sin=PARAR | info -->
```bash
colas > respaldos/colas-despues.txt; [ -s respaldos/colas-despues.txt ] || echo "PARAR: Kafka no contesta"; diff respaldos/colas-antes.txt respaldos/colas-despues.txt | grep '^>' || echo ninguna
```

**Devoluciones de más, si el pase trae el paquete de E11** (condición 135). Tiene que coincidir con la segunda tabla de `respaldos/devoluciones-antes.txt`; sin casos, `0`. Son para una persona de Tesorería:

<!-- pase: confirmar | info | reservado -->
```bash
sql -tAc 'SELECT aportes.fn_ops_devoluciones_de_mas()'
```

**Para Tesorería, si el pase trae el paquete de E11:** antes de saldar a mano una restitución, mirar que esa cuota no se haya reembolsado; si no, la persona cobra dos veces. Quien se fue de un grupo y volvió antes del pase tiene aportes
que no dicen con cuál participación fueron: al terminar el grupo aparecen en «Grupos por revisar».

**Pagos y cobros propios de la empresa, si el pase trae la condición 121.** Quedan esperando a propósito hasta que Contabilidad confirme cuál es el banco propio. No es una falla y no se pierde nada. Responsable: Contabilidad.

**Avisos de seguridad por correo.** Que los dos servicios tengan la misma llave (muestra un resumen, no la llave) y que ningún superusuario quede sin aviso:

<!-- pase: confirmar | juez=llaves -->
```bash
for s in identidad notificaciones; do docker exec "$(docker ps --format '{{.Names}}' | grep "^$s-" | head -1)" sh -c '[ -n "$CONTACTO_LLAVES" ] && [ -n "$CONTACTO_LLAVE_VIGENTE" ] && printf "%s|%s" "$CONTACTO_LLAVES" "$CONTACTO_LLAVE_VIGENTE" | sha256sum | cut -c1-12 || echo "PARAR: falta"'; done
super_sin_correo
```

Tienen que salir dos resúmenes **iguales** y la cantidad en `0`. Si no, no avisar que TEST volvió.

**Si el pase trae la condición 225**, avisar a quien mire los tableros: los indicadores de grupos y de volumen comprometido **suben de golpe** al desplegar. Es una corrección (ahora cuentan los grupos ya iniciados), no crecimiento.

## Paso 7-B · Cargar la espera de la cuenta destino

El usuario decidió **1 día** entre que alguien cambia su cuenta y puede retirar. Sin este dato nadie puede verificar una cuenta ni retirar. **Ya se cargó en un pase anterior: no hay que proponer nada.** El bloque de abajo lo comprueba; solo si dice `PARAR` se carga con los pasos que siguen.
En el backoffice, menú **Plataforma → Configuración → Parámetros financieros**. Piden el permiso `TARIFARIO_ADMINISTRAR` (cargos `SUPER_ADMIN`, `ADMIN_PLATAFORMA` o `COMERCIAL`).

1. Una persona busca `ENFRIAMIENTO_DE_CUENTA_DESTINO`, aprieta «Proponer cambio», escribe `1` (son días), la fuente de la decisión y su fecha, y aprieta «Registrar propuesta».
2. **Otra distinta**, con su propia sesión, entra a la misma pantalla y, en «Pendientes de mi aprobación», aprieta «Aprobar».

Comprobar que quedó **vigente**. Cada persona que cargue una cuenta para cobrar la necesita:

<!-- pase: confirmar,abrir | seguir -->
```bash
sql -X <<'Q'
SELECT CASE WHEN count(*) = 0 THEN 'PARAR: no hay ninguna vigente' WHEN max(v.valor) = 1 THEN 'SEGUIR' ELSE 'PARAR: vale ' || max(v.valor) || ', tenia que ser 1' END AS espera_de_cuenta_destino
  FROM (SELECT v.valor FROM tarifas.version_parametro v JOIN tarifas.parametro_financiero p ON p.id = v.parametro_id
         WHERE p.codigo = 'ENFRIAMIENTO_DE_CUENTA_DESTINO' AND v.estado = 'APROBADA' AND v.vigente_desde <= now() ORDER BY v.vigente_desde DESC, v.id DESC LIMIT 1) v;
Q
```

Tiene que salir `SEGUIR`. **Sin eso no se avisa que TEST volvió.**

- [ ] **Más adelante**, porque ahora la app no puede cambiar la cuenta. Un retiro de prueba a una cuenta recién cambiada: tiene que rechazarlo por la espera, y el saldo no cambia.

## Paso 7-C · Entran los administradores, y se invita al personal

**Primero, los dos administradores reales entran al backoffice**, cada uno con su autenticador. Hasta que entren los dos, no avisar que TEST volvió, no pasar al paso 8 y no
cargar datos: volver atrás todavía no pierde nada. Si alguno no puede, ver la sección 5 de `docs/operacion/ingreso-al-backoffice.md`; si no se resuelve, volver atrás.

Los pasos están en `docs/operacion/ingreso-al-backoffice.md` (secciones 4 y 5). Lo que cambia por hacerlo dentro de este pase:

- **El guion `politica_invitacion_test.sh` no hace falta**: el paso 6 ya cargó esa política. Comprobar:

  <!-- pase: confirmar | dice=^t$ -->
  ```bash
  sql -tAc "SELECT count(*) > 0 FROM identidad.politica_token WHERE proposito = 'ENROLAMIENTO_FACTOR'"
  ```

  Tiene que salir `t`. Si sale `f`, nadie puede activar su primer autenticador: **parar** y avisar.
- `docker logs` de identidad tiene que mostrar `siembra de operadores:` con `CORREO_NO_SALIO=0`. No muestra correos.
- [ ] Hay **dos personas activas o más** que pueden restablecer accesos (`SUPER_ADMIN`, `ADMIN_PLATAFORMA` o `RESPONSABLE_SEGURIDAD`), cada una con sus códigos de
      respaldo guardados. Con una sola, si pierde el teléfono queda afuera.
- [ ] Hay **al menos una persona en Tesorería y otra distinta en Contabilidad**. Con una sola en los dos lados, hay operaciones que nadie puede terminar.
- [ ] **Quien va a probar activa su autenticador antes de empezar.** Sin él, cada código sale por correo, y la casilla de TEST tiene un tope diario: alcanza para unos 7 grupos completos de 4 personas por día (28 códigos cada uno; contado por
      E17 en el código, no medido). Con autenticador no se gasta ningún correo.
- [ ] **Un aviso real a cada superusuario:** cada uno entra una vez con un código de respaldo y confirma que le llegó el aviso a su correo (mirar también correo no deseado). Ese
      código queda gastado. Si a uno no le llega, no pasar al paso 8.

## Paso 7-D · Facturas de publicidad viejas (no cambia nada, si el pase trae #998)

Pasarle a Contabilidad cuántas facturas ya guardadas no se aceptarían hoy. Cuenta cantidades, sin importes ni nombres:

<!-- pase: confirmar | info -->
```bash
texto pase docs/trabajo/2026-12-25-e14-liquidacion-publicidad/evidencia/contar-datos-viejos.sql | sql -X | tee respaldos/facturas-publicidad-viejas.txt
```

No frena el pase. Si el archivo no existe, esa parte no entró.

## Paso 7-E · Límites aprobados antes del pase (una sola vez, si el pase trae #1081)

Quien tenía aprobado un límite mayor todavía no lo tiene en su billetera. Con `nucleo-financiero` y `cumplimiento` sanos, seguir `docs/operacion/puesta-al-dia-diligencias.md`:

1. Contar con las dos consultas de ese archivo y guardar el resultado en `respaldos/`.
2. **Cumplimiento confirma por escrito que se puede encender**: publica la última diligencia aprobada aunque hoy la persona tenga un caso abierto. Sin esa confirmación, no seguir.
   Después, en Coolify, `DILIGENCIAS_REPUBLICAR_AL_ARRANCAR=true`, y redesplegar `cumplimiento`. Su registro dice cuántas publicó.
3. Contar de nuevo: `con_decision` tiene que sumar lo mismo que la primera consulta. Si falta alguna, avisar a E1: no se corrige a mano.
4. **Volver la variable a `false`** y redesplegar.

## Paso 7-F · Poner al día los topes de retiro (una sola vez, si el pase trae #1095)

1. En Coolify, `RETIROS_CUPO_PONER_AL_DIA=true`, y redesplegar `nucleo-financiero`. Su registro dice en cuántas billeteras lo escribió.
2. Repetir la consulta del paso 3: tiene que dar lo mismo, salvo por los retiros nuevos.
3. **Volver la variable a `false`** y redesplegar.

## Paso 7-H · Pagar una cuota (freno para cerrar el pase)

1. Desde la app nueva, pagar una cuota con saldo: se paga **sin pedir código**, una sola vez, y el saldo baja una vez.
2. **Si no da así, el pase no está cerrado.** Avisar a la orquestadora.

## Paso 7-I · Regularizar el libro (condición 270)

**Primero, `impuestos despues | tee respaldos/impuestos-despues.txt`** (la función está en el paso 3). Cada `vigentes` tiene que dar `1` exacto.

- `PARAR`: no seguir con este paso ni cerrar ningún día, y avisar a F1 y a E13.
- `AVISAR`: seguir con este paso, sin cerrar días. Si es por `cotizaciones en uso`, repetir hasta que dé `0`. Si es por `comisiones`, espera a Contabilidad.
- **Si antes del pase algún `vigentes` daba más de 1**, tampoco se cierran días sin la respuesta de Contabilidad, aunque ahora diga `SEGUIR`.

Con el pase desplegado y **antes de cerrar ningún día** (paso 8-C-bis). Con el administrador de la base, y la entrada cerrada: mientras corre, las operaciones que usan esas cuentas esperan. Solo agrega asientos, con la fecha de hoy; no cambia ni borra ninguno, y es todo o nada.

1. `libro` otra vez (la función está en el paso 3). `por_agregar` puede dar más que antes del pase, si alguien operó en el medio; las otras tres líneas, lo mismo.
2. `libro -agregar`. Tiene que terminar en `agregados: N, quedan sin asiento: 0`, con la misma N.
3. `libro`: `por_agregar` tiene que dar `0`.
4. `libro -agregar` por segunda vez: `agregados: 0`.
5. Asientos descuadrados del paso 3: `0`.

Con un `ERROR`, no agregó nada. Si algo no da así, **PARAR**: no cerrar días y avisar a E15 con las cantidades, sin importes.

**El esquema y `nucleo-financiero` nuevo van juntos**, con la entrada cerrada: con la base nueva y el servicio viejo, las transferencias se rechazan. No se mueve plata.

**Grupos con tope de recargo y sin política propia.** Los servicios los completan solos en unos minutos; después no puede quedar ninguno:

<!-- pase: confirmar | juez=vacias | esperar=10 | reservado -->
```bash
texto pase despliegue/diagnosticos/grupos_con_tope_sin_politica_propia.sql | sql -X
```

## Paso 8 · Volver a prender lo automático

<!-- pase: abrir | dice=autodespliegue -->
```bash
prender() { systemctl enable --now "aportaya-$1.timer" 2>/dev/null || systemctl start "aportaya-$1.timer"; }
rm -f vigia/mantenimiento respaldos/servicios-detenidos.txt respaldos/bin-antes.txt
[ ! -e secretos/almacen-test.env ] || shred -u secretos/almacen-test.env # las claves ya estan en Coolify
[ ! -e respaldos/pase-en-curso.txt ] || mv respaldos/pase-en-curso.txt respaldos/pase-terminado.txt # «volver» ya no borra lo que se cargue desde aca
prender autodespliegue
prender vigia; systemctl list-timers 'aportaya*' --no-pager
```

Guardar el respaldo hasta que la orquestadora diga que se puede borrar.

**Proveedores ya cargados:** no figura quién los dio de alta. Antes de poder pagarles, una persona tiene que reconfirmarlos uno por uno en el backoffice.

## Paso 8-B · Completar las billeteras de los grupos (cuando Contabilidad lo apruebe)

`COMPLETAR_BILLETERAS_HABILITADO` viene en `false` y **no se toca durante el pase**. Orden: Contabilidad revisa `respaldos/grupos-antes-del-pase.txt`, da su
visto bueno, y recién entonces se pone en `true` en Coolify. Mientras siga en `false`, un grupo con una cobertura vieja sin mover puede quedar con su
próxima entrega en reintento: no es una falla del pase.

## Paso 8-C · Terminar los grupos que ya entregaron todo (otro día)

Mirar antes la lista de la consulta 2 de E11: **esos grupos van a terminar** al encenderlo. Si la 3 dio filas, no hacerlo.

1. En Coolify, `ENTREGAS_COMPLETAR_TURNOS_HABILITADO=true`, y redesplegar `entregas`.
2. Esperar a que el registro de `entregas` diga `completados en esta vuelta: 0`.
3. Volver la variable a `false`, y redesplegar.

## Paso 8-C-bis · Cerrar los días atrasados (condición 238)

Recién con el pase desplegado y el paso 8 terminado. Lo hace alguien con el rol `CONTABILIDAD`, **por pantalla**: backoffice → Operación → Cierres diarios. No hay comando. Lo escribió E15.

**No empezar sin el paso 7-I terminado**, con la consulta en `0`: un día cerrado no se corrige.

1. Desde qué día. Solo lee:

```bash
sql -x -c "SELECT (SELECT max(fecha) FROM nucleo_financiero.cierre_diario) AS ultimo_cerrado, (SELECT min((registrado_en AT TIME ZONE 'America/La_Paz')::date) FROM nucleo_financiero.movimiento_billetera) AS primer_dia_con_movimientos"
```

   Si hay un último cerrado, sigue el día siguiente. Si no hay ninguno, **empezar por el primer día con movimientos** (provisorio, orquestadora): los anteriores al primero que se cierre ya no se pueden cerrar.

2. Cerrar **de a uno y en orden**, del más viejo hasta ayer. Hoy se cierra mañana, desde las 00:05. Si se saltea uno, lo rechaza con `AP-CU51-09` y dice cuál sigue. **«Conciliado 0, 0 excepciones» no prueba nada:** la conciliación con el banco todavía no se ejecuta (condición 264, de producción). Todos quedan «con observaciones»: es lo esperado, no es una falla, y lo resuelve la 246, de producción. El extracto de la persona no depende de este cierre.

3. **Después de cada uno**, comprobar que lo guardado es el saldo de ese día:

```bash
q=$(sql -tA -c "SELECT s.fecha, count(*) FROM nucleo_financiero.saldo_diario_billetera s WHERE s.saldo_disponible + s.saldo_retenido <> COALESCE((SELECT sum(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END) FROM nucleo_financiero.movimiento_billetera m WHERE m.cuenta_billetera_id = s.cuenta_billetera_id AND m.registrado_en < ((s.fecha + 1)::timestamp AT TIME ZONE 'America/La_Paz')), 0) GROUP BY s.fecha ORDER BY s.fecha") && { [ -z "$q" ] && echo SEGUIR || { echo "$q"; echo PARAR; }; } || echo "PARAR: no se pudo leer"
```

   Con `PARAR`, no cerrar el siguiente y avisar a E15 con la fecha y la cantidad, sin importes.

## Paso 8-D · Encender la entrega automática del turno (otro día, solo TEST)

**No es parte del corte.** Mientras esté apagada nadie cobra su turno, y quien espera cobrar tampoco recibe el aviso de que falta un aporte (condición 62). En producción sigue apagada. Hacen falta las tres cosas; si falta una, no encender:

1. El visto bueno del usuario, que **está pedido y todavía no llegó**. Encenderla en TEST es una decisión provisoria de la orquestadora, no del usuario. Quien ejecuta este paso puede decir que no.
2. #978 y #1048 en lo que corre. Tienen que salir dos líneas `adentro`:

```bash
git -C repo fetch -q origin test; for c in 9dba9bd29 36d15ce6a; do git -C repo merge-base --is-ancestor $c "$(cat ultimo-construido)" && echo "adentro $c" || echo "FALTA $c"; done
```

3. El cuadre en verde: asientos descuadrados en `0` (paso 3), y ninguna fila en la comparación de grupos contra el libro (paso 6).

**Contar lo acumulado antes de encender.** Se pagaría todo junto, sin otra pregunta. Cantidades, sin nombres:

```bash
sql -X <<'Q' | tee respaldos/entregas-acumuladas.txt
WITH pend AS (SELECT * FROM entregas.entrega_fondo WHERE estado NOT IN ('ENTREGADA', 'CONFIRMADA', 'ANULADA', 'REVERSADA'))
SELECT 'entregas vencidas sin pagar' AS que, count(*), count(DISTINCT grupo_id) AS grupos, min(fecha_programada) AS desde FROM pend WHERE fecha_programada <= (now() AT TIME ZONE 'America/La_Paz')::date
UNION ALL SELECT 'pagos automaticos en espera', count(*), count(DISTINCT datos ->> 'grupoId'), min(creado_en)::date FROM entregas.estado_saga WHERE tipo_saga = 'entrega-automatica' AND estado IN ('INICIADA', 'EN_CURSO')
UNION ALL SELECT 'avisos de periodo recaudado sin entrega pagada', count(DISTINCT e.payload ->> 'periodoId'), count(DISTINCT e.payload ->> 'grupoId'), min(e.ocurrido_en)::date FROM aportes.evento_dominio e
 WHERE e.tipo = 'aportes.periodo_recaudado' AND NOT EXISTS (SELECT 1 FROM entregas.entrega_fondo f WHERE f.periodo_id::text = e.payload ->> 'periodoId' AND f.estado IN ('ENTREGADA', 'CONFIRMADA'));
Q
```

Si las tres dan `0`, seguir. Si no, **parar**: pasarle las cantidades a la orquestadora y a Tesorería, y encender solo cuando digan que esas entregas se pueden pagar juntas. Un turno viejo cuyo aviso ya no esté en Kafka
no se paga solo: hay que tratarlo aparte.

**Entregas automáticas detenidas** (condición 181, de E4). Ve también las `FALLIDA`, que la cuenta de arriba no muestra. Solo lee; trae identificadores internos, así que el resultado queda en el servidor:

```bash
( umask 077; texto pase despliegue/diagnosticos/entregas_automaticas_detenidas.sql | sql -X | tee respaldos/entregas-detenidas-antes.txt )
```

Correrla también antes del corte, junto con el paso 3. Si falla con `row-level security`, es el permiso del paso 2-B.

| Situación | Qué hacer |
|---|---|
| `FALLIDA` | No se recupera sola. La retoman dos personas, **de a una**, en el backoffice, Operación > Entregas detenidas. Hace falta `entregas` 6.2.0; si no está en el pase, **no encender** mientras haya alguna |
| `DEVUELTA_POR_BANCO` en la columna `ordenes` | **No retomarla:** el banco devolvió la plata. La resuelve Tesorería |
| `FALLIDA` con `orden_viva` en `t` | No quiere decir que el pago siga en camino, solo que no se puede emitir otra orden. Mirar primero esa orden en Desembolsos: el pago se resuelve ahí. Retomarla no paga dos veces, porque el servidor no emite otra orden (E4); solo cierra el trámite |
| `SIN_TITULAR` | El turno se quedó sin dueño y la plata espera en el grupo. Avisar a la orquestadora |
| `ABIERTA_VIEJA` o `FALTA_RECAUDO` | Llevan más de un día. Mirarlas antes de encender |
| `ATASCADA` o `ABIERTA` | Siguen solas |

Con 6.2.0 desplegado, repetirla antes de retomar: recién ahí dice el motivo.

**Encender.** El proveedor simulado de esta base:

```bash
sql -tAc "SELECT id FROM aportes.proveedor_pago WHERE codigo = 'ACH_INTERBANCARIA'"
```

En Coolify: `ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA=true`, `ENTREGAS_ACH_SIMULADO_HABILITADO=true`, `ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO=true`, `ENTREGAS_METODO_DESEMBOLSO=ACH_INTERBANCARIA`,
`ENTREGAS_PROVEEDOR_DESEMBOLSO_ID` con ese identificador, y `ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO` 🔒 generado con `openssl rand -hex 32`. Redesplegar `entregas`. A los diez minutos, repetir la cuenta
de arriba y la de entregas sin asiento del paso 7: la primera tiene que bajar y la segunda no puede subir.

**Para apagarla:** `ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA=false` y redesplegar. Lo que ya se pagó no se deshace.

## Paso 9 · Que la base arranque sola después de un reinicio (una sola vez)

**Lección del 31/12.** `aportaya-postgres` tiene IP fija (`172.28.0.10`) en la red `aportaya-interna`, que no tiene un rango reservado. Al reiniciar el servidor, otro contenedor puede tomar esa IP antes, y la base no arranca (`Address already in use`). La IP **no se cambia**: la usan los servicios y el constructor de imágenes.

`despliegue/host/liberar-ip-de-la-base.sh` corre después de Docker: si la base no corre y otro contenedor ocupa su IP, detiene solo a ese, arranca la base, espera a que esté sana y lo vuelve a arrancar. Sin choque no hace nada. Nunca borra contenedores ni volúmenes.

Se instala a mano, después de `abrir` (o en otro momento, con el sí de la orquestadora). **Todavía no se instaló.** Los archivos salen del commit de la guía:

```bash
cd /opt/aportaya; GUIA=$(cat pase/version-de-la-guia)
git -C repo show $GUIA:despliegue/host/liberar-ip-de-la-base.sh > /tmp/liberar-ip-de-la-base.sh \
  && git -C repo show $GUIA:despliegue/host/aportaya-ip-de-la-base.service > /tmp/aportaya-ip-de-la-base.service \
  && bash -n /tmp/liberar-ip-de-la-base.sh \
  && install -m 755 /tmp/liberar-ip-de-la-base.sh bin/liberar-ip-de-la-base.sh \
  && install -m 644 /tmp/aportaya-ip-de-la-base.service /etc/systemd/system/aportaya-ip-de-la-base.service \
  && systemctl daemon-reload && systemctl enable aportaya-ip-de-la-base.service \
  && systemctl start aportaya-ip-de-la-base.service && journalctl -u aportaya-ip-de-la-base.service -n 5 --no-pager \
  || echo "PARAR: no quedo instalado entero"
```

Con la base andando tiene que decir `la base esta corriendo: no se hace nada`. **No reiniciar el servidor para probarlo** sin que lo decida el dueño. Para sacarlo: `systemctl disable aportaya-ip-de-la-base.service`.

Si un reinicio ya dejó la base sin arrancar y el guion no está: `docker ps` y `docker inspect` muestran qué contenedor tiene `172.28.0.10`; se detiene **solo ese**, se hace `docker start aportaya-postgres` y, con la base sana, se vuelve a arrancar el otro.

## Antes de publicar la landing (producción)

Una persona del área legal valida los textos legales del sitio y la tabla `AFIRMACIONES-PUBLICAS.md`. Sin ese visto bueno no se publica.

## Lo que queda apagado

- **Retiros de negocios** (`SOCIOS_RETIROS_HABILITADOS` en `false`, y `SOCIOS_RETIROS_DESPACHO_DESDE` sin cargar), **completar billeteras** (`COMPLETAR_BILLETERAS_HABILITADO`, paso 8-B), **pago automático** y **el proveedor del banco** (`ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO` en `false`; `RECARGA_AVISOS_PROVEEDOR` y `RECARGA_AVISOS_SECRETO` sin cargar).
- **Volver a enviar una entrega rechazada** (#1293): `ENTREGAS_REENVIO_HABILITADO` no se carga. El servidor contesta `REENVIO_APAGADO`.
- **Reenviar asientos atrasados:** solo con la aprobación de Contabilidad (`docs/operacion/asentar-atrasados.md`).
- **Avisos comerciales:** hasta probar la cuenta de servicio de `notificaciones` y un envío real por Firebase y por Apple.
- **Consumidor de facturas de `erp`:** hasta correr la consulta de su runbook y tener una alerta sobre su cola de error.
- **Cobrar anuncios con plata real:** hasta cerrar la condición 13.
- **Cerrar un mes:** ni en TEST, hasta que E15 `-h3` esté en la misma versión.
- **Reemplazar a un integrante, disolver un grupo o traspasar un cupo** (condiciones 64-A y 185): hasta que estén completos, con `REEMPLAZO_Y_DISOLUCION_HABILITADO` y `TRASPASO_DE_CUPO_HABILITADO` sin cargar. `MODELO_A_HABILITADO` es otro y no alcanza.
- **Pago automático de la cuota** (#1061): `PAGO_AUTOMATICO_HABILITADO=false`. Antes de encenderlo, en cualquier entorno: `grupos` informa de quién es hoy la participación (E17) y `aportes` tiene su cuenta de servicio; `notificaciones` respeta
  el campo `avisar` (E12); hay una alarma en `despliegue/alertas/reglas.yml` para `aportes.debitos{resultado="CONTRADICCION"}`; y se probó con los servicios reales la espera de 24 horas (E17 y T2). El interruptor va último. Se
  apaga con `false`, y dejan de pedirse débitos.
- **Fondo de garantía:** `MODELO_A_HABILITADO` sigue en `false`, además, hasta que se corrija lo que R3 anotó en #1123.
- **Las consultas de `notificaciones` a otros servicios:** `NOTIFICACIONES_CONSULTAS_HABILITADO` no se carga. Una de ellas pide a `grupos` una ruta que todavía no existe (condición 274).
- **Pedir o aprobar un cambio de proveedor de mensajería** (#986, después de TEST): la pantalla de Proveedores es solo para mirar y lo dice. Está apagado en el código de la pantalla: no hay nada que cargar en Coolify.
- **Devolver un pago o una cuota hechos con QR** (condiciones 132, 38 y 201): `REVERSO_DE_PAGO_CON_QR_HABILITADO`, `REVERSO_DE_CUOTA_CON_QR_HABILITADO` y `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` no se cargan, y valen `false`. Es condición de R7 para #1174. Se comprueba en el paso 7.
- **Medidas cautelares:** hasta que se cierre la condición 199, en TEST no se aplica ninguna sobre una cuenta que alguien necesite usar. Avisarle a quien trabaje en Cumplimiento antes de abrir.
- **Disolución, reemplazo y retiros de negocios:** no se encienden sin las condiciones 195 (los dos primeros) y 196, 206, 220 y 221 (los retiros).
- **Alta de proveedores de pago** (condición 129): en TEST no se da de alta ninguno.
- **Cotización por vencer** (condición 100): hasta que avise sola, se mira a mano cada día con la consulta de tipo de cambio del paso 3.
- **Condiciones que pueden pasar después del pase a TEST** (decisión de la orquestadora del 25/12; si llegan a tiempo, entran igual):
  - **64-A**, grupos trabados y reemplazos con expediente: solo si el pase trae la 185, que los deja apagados.
  - **159**, elegir a la persona de la lista al transferir (#1138): solo si el pase trae #1153, que rechaza un nombre repetido.
  - **8**, el libro de asientos en el backoffice (#1076): solo si esa pantalla no entra en el pase.
  - **198 y 214**, responder y apelar una medida: solo si se mantiene la regla de no aplicar medidas en TEST.
  - **161 y 174**, controles del CI: sin requisito.
  - **225**, el cartel «En curso» de un grupo iniciado: sin requisito.
  - **197**, el aviso de un reembolso cerrado por reversa: sin requisito.
- **Reversar una cuota pagada por QR** (condiciones 38 y 201): apagado en TEST y en producción. Decidido el 25/12: esa plata vuelve al **saldo** de la persona; el código entra después de TEST. Si el pase trae #1174, probarlo una vez: el servidor lo rechaza con `AP-CU14-13`. Si no lo trae, en TEST **nadie reversa cuotas pagadas por QR**, y se les avisa antes de abrir a quienes pueden pedir o autorizar un reverso.
- **Pedir ayuda con la cuenta suspendida** (E5 `-h15`): `CUENTA_SUSPENDIDA_PIDE_SOPORTE` queda sin cargar en todos los entornos, hasta que el usuario decida.
- **Código de retiro de un negocio atado al importe y al destino** (condición 108, #1113): `SOCIOS_RETIRO_EXIGIR_LIGADO=false` hasta que esté desplegado el portal nuevo de E9; ese día pasa a `true`.

**No cubierto en TEST:** el freno de la plata de un negocio (condición 84). La orquestadora lo pasó a producción: en TEST las listas y el dinero son simulados, y el alta ya se frena si hay coincidencia.

---

## Si algo sale mal: volver atrás

**Esta guía vuelve atrás todo junto, no un servicio solo.** Si aun así alguien vuelve solo `aportes` a una versión anterior a la 4.7.0, con `nucleo-financiero` nuevo, el saldo sigue andando. Con unas 8 personas o más a la vez, a algunas no se les muestra lo comprometido ni lo gastable, y en ese momento no se pueden cerrar sus billeteras. Nunca se muestra un total de más. No hay que corregir nada: se va al volver a subir `aportes`. (Informado por E1 a pedido de R4, para la condición 228; no lo reproduje.)

Antes de decidir, leer «No permite volver atrás», al principio de la guía. **`despliegue/ensayos/proveedor_qr_test.sh --retirar` no se corre**, ni para volver atrás.

**Se pierde todo lo que se haya cargado en TEST después del respaldo.** Volver solo el código no alcanza, y tampoco
`volver-a.sh`: el código viejo falla con la base nueva. Hay que volver **las dos cosas**.

Con este pase se restaura la base entera, así que no hace falta nada propio de las tandas cuatro y cinco: las cuentas del almacén y los canales nuevos quedan y no molestan (la versión de antes usa `ARCHIVOS_USUARIO`, por eso no se borra), y el grupo de `notificaciones` no se vuelve a mover.

<!-- pase: volver | juez=vuelta -->
```bash
vuelve() { # primero se restaura aparte, sin tocar nada: solo si salio entero se detienen los servicios y se cambian los nombres
  local D libre hace; read -r D _ < respaldos/pase-en-curso.txt; echo "$D"
  systemctl disable --now aportaya-autodespliegue.timer
  systemctl disable --now aportaya-vigia.timer 2>/dev/null; mkdir -p vigia; touch vigia/mantenimiento # el vigia volveria a levantar lo que se detiene
  no_se_toco() { docker exec $PG dropdb -U "$ADMIN" --if-exists pasanaku_vuelta; echo "PARAR: $1. No se toco la base en uso"; [ -z "$(docker ps -q --filter name='^gateway-')" ] || { rm -f vigia/mantenimiento; prender vigia; }; }
  docker exec $PG dropdb -U "$ADMIN" --if-exists pasanaku_vuelta
  docker exec -i $PG pg_restore -l < "$D" > /dev/null || { no_se_toco "el respaldo no se puede leer"; return; }
  libre=$(docker exec $PG df -Pk /var/lib/postgresql/data | awk 'NR==2 {print $4}'); hace=$(sql -tAc 'SELECT pg_database_size(current_database()) / 1024 * 3 / 2')
  [ "${libre:-0}" -gt "${hace:-999999999999}" ] || { no_se_toco "no hay lugar en el disco para restaurar: libres ${libre:-?} KB, hacen falta ${hace:-?}"; return; }
  docker exec $PG createdb -U "$ADMIN" -T template0 pasanaku_vuelta
  docker exec -i $PG pg_restore -U "$ADMIN" -d pasanaku_vuelta --exit-on-error < "$D" || { no_se_toco "el respaldo no se pudo restaurar entero"; return; }
  echo RESTAURA BIEN; touch pase/estado/volviendo # desde aca «comprobar» no abre la entrada
  # «alarmas» entra directo a la base, sin PgBouncer: andando, no dejaria cambiar los nombres
  docker ps --format '{{.Names}}' | grep -E "^(gateway|alarmas|$(ls repo/servicios | paste -sd'|'))-" | xargs -r docker stop
  docker stop aportaya-pgbouncer
  docker exec $PG psql -U "$ADMIN" -d postgres -v ON_ERROR_STOP=1 -1 -c "ALTER DATABASE pasanaku RENAME TO pasanaku_pase_$(date -u +%m%d%H%M%S)" -c 'ALTER DATABASE pasanaku_vuelta RENAME TO pasanaku'
  docker start aportaya-pgbouncer
}
vuelve
```

Tiene que salir: `RESTAURA BIEN` y dos veces `ALTER DATABASE`. Si dice que el respaldo no se pudo restaurar, la base en uso queda como estaba: avisar a la orquestadora y no insistir. Los dos cambios de nombre van juntos: o se hacen los dos, o ninguno. Si dice que la base está en uso, repetir `bash pase/pase.sh volver`.

Una restauración no trae los permisos de la base misma. Los repone el esquema al volver a aplicarse, en el paso que sigue: **no reabrir antes**. Vale para toda base restaurada o copiada, también en otro servidor.
Si la versión a la que se vuelve ya trae la condición 131, comprobarlo con «Permisos de la base», del paso 7. Con una versión anterior esa comprobación dice `PARAR` siempre, porque todavía no los tenía.

Después, avisar a la orquestadora: ella deshace la fusión en `test`, **con un commit nuevo que la revierte**, nunca forzando la rama ni borrando historia. **Desde el 1/1 el código de antes, tal cual, ya no aplica su esquema** (el solape de particiones): la reversión tiene que **conservar los tres archivos del arreglo** (#1295), que no cambian nada más. Lo mismo antes de `abandonar`:

```text
git revert -m 1 --no-commit <el commit de la fusion>
git checkout <el codigo de guiones/PASE> -- sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql
git commit
```

El guion espera hasta una hora a que `test` sea el de antes con esos tres archivos:

<!-- pase: volver2 | seguir | esperar=60 -->
```bash
read -r D VIEJO < respaldos/pase-en-curso.txt; git -C repo fetch -q origin test && git -C repo diff --quiet "$VIEJO" FETCH_HEAD -- . ':!docs' ':!sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql' ':!sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql' ':!sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql' && git -C repo diff --quiet "$PASE" FETCH_HEAD -- sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql && echo SEGUIR || echo "PARAR: test no es la version de antes con las particiones arregladas (todavia tiene el pase, o se revirtio sin conservar los tres archivos)"
```

Los guiones del servidor quedan los nuevos: también construyen la versión de antes. Con esa confirmación:

<!-- pase: volver2 | juez=desplegado -->
```bash
rm -f ultimo-fallido ultimo-fallido.reintento respaldos/servicios-detenidos.txt respaldos/bin-antes.txt
/opt/aportaya/bin/reconstruir-si-cambio.sh; tail -n 60 logs/autodespliegue.log
```

Repetir el paso 7. `pasanaku_pase_` con la fecha y la hora queda guardada, por si hay que rescatar algo.

**Avisar a quienes prueban** (T1). Quien ya instaló la app nueva va a ver «Hay una versión nueva» aunque tenga la última, porque la app compara su versión con la del servidor. No le impide operar por sí solo. Pero la app nueva y el servidor viejo no se entienden para comprar: para eso tiene que volver a la app anterior, y Android no deja instalarla encima: hay que desinstalar la nueva primero. El texto está en [AVISO-A-QUIENES-PRUEBAN.md](./AVISO-A-QUIENES-PRUEBAN.md).

---

## Un cierre de grupo trabado

Si un cierre quedó sin terminar (tanda cuatro), se puede cargar `GRUPOS_REPARTO_REEMITIR_DESDE` con fecha, hora y zona (por ejemplo `2026-12-28T10:00:00-04:00`), redesplegar `grupos` y borrarla después. Lo decide la orquestadora.

## Lo automático, contra el horario del pase

Leído en el código del pase, el 27/12. Hora de Bolivia. Lo que esté programado a mano en el servidor no se ve desde el repositorio.

| Qué | A qué hora | Contra 08:00 a 16:00 |
|---|---|---|
| Limpieza de imágenes de Coolify | 20:00, todos los días | **No choca si se termina antes.** Una construcción o una vuelta atrás que pase de las 20:00 puede perder imágenes |
| Datos iniciales | No se cargan entre las 20:00 y las 24:00 | Igual: por eso no se cierra después de las 12:00 |
| Cotización oficial (`tarifas`) | 08:00 y 12:00 | **Choca la de las 12:00**, que es el reintento: los servicios están detenidos. Alcanza con que la de las 08:00 haya salido; `preparar` mira la vigente («Tipo de cambio»). Si avisa que no hay o que vence, mandarlo antes de cerrar: la próxima es el lunes a las 08:00 |
| Recordatorios de aportes | 08:15 | No choca: salen durante la preparación, con la versión de antes. Con el horario anterior caían con TEST cerrado |
| Avisos por hora de `aportes` y `garantia` | De 09:10 a 19:40 | Se saltean mientras están detenidos y siguen a la hora siguiente |
| Trabajos de la noche (mora, cierres, controles del libro) | De 00:05 a 06:45 | No chocan |
| Trabajos cada pocos minutos | Todo el día | Se detienen con los servicios (paso 6) y siguen solos |
| Despliegue automático | Cada 2 minutos | En pausa desde `cuentas`. No vuelve solo, ni con un reinicio, hasta `abrir` o `abandonar` |
| Vigía del servidor | Cada minuto | En pausa desde `cerrar` hasta `abrir`, `reabrir` o `volver` |
| Respaldo de la base | No hay uno por horario en el repositorio | Lo hacen `cerrar` y el propio despliegue |
| Tareas programadas de GitHub | Ninguna | — |

Ningún guion pide que la preparación sea el día anterior: `cerrar` exige que `preparar` haya terminado bien hace menos de 12 horas. Por la hora, `cerrar` se niega desde las 12:00 (desde las 16:00 si TEST ya estaba cerrado); `desplegar` avisa desde las 14:00 y se niega desde las 18:00, porque a las 20:00 ya no se cargan datos iniciales. Los dos leen la hora de Bolivia, no la del servidor.

## Cuánto tarda y qué se ensayó

**Avisar que TEST va a estar cerrado 6 horas, de 10:00 a 16:00 de Bolivia.** Puede volver antes. La construcción es la parte más larga: el paso 1-E dice cuánto tardó la última vez en este servidor.

| Tramo, con TEST cerrado | Reservar | De dónde sale |
|---|---|---|
| Cerrar, respaldar, probar el respaldo, proteger la base e instalar los guiones | 30 minutos | Estimado; el respaldo de T1 tardó menos de un segundo, con una base chica |
| Fusionar, esperar la app y confirmar los canales | 30 minutos | La app: medida, 16 a 23. Los canales ya están creados desde el paso 3-C |
| Construir | 2 horas | Se lee en la preparación, en el registro del servidor (paso 1-E). Como referencia, en una máquina de 4 núcleos el primer servicio tardó 2 minutos y cada uno de los siguientes, menos de medio minuto, sin contar las webs ni la app |
| Reemplazar los servicios | 10 minutos | Medido en ensayo: 2 minutos y medio |
| Comprobar todo antes de avisar que volvió | 1 hora y media | Estimado: hay esperas de 5, 10 y 15 minutos, y hacen falta varias personas |
| Margen, para repetir una construcción | 1 hora y 20 minutos | — |

**Si a las 16:00 no dice `listo en`**, avisar a la orquestadora: se decide si seguir o volver atrás. Volver atrás puede llevar otra construcción, y tiene que terminar antes de las 20:00.

Medido en Docker, en una máquina de 4 núcleos, con una base chica y sintética. **El servidor va a tardar más.**

| Tramo | Tiempo medido |
|---|---|
| Respaldo | 1 segundo (base de 5 MB) |
| Cambio de la base | 29 segundos |
| Servicios nuevos hasta quedar sanos | 3 minutos 7 segundos |
| **Corte, sin contar la construcción** | **3 minutos 44 segundos** |
| Construcción de imágenes, que también es corte | No la medí en el servidor. Reservar al menos 1 hora |
| Esperar la app nueva (paso 5), también con TEST cerrado | Entre 16 y 23 minutos en las tres últimas que salieron bien |
| Ida y vuelta de T1, 26/12, a 1ce683ec4: corte sin construir, y vuelta atrás | 146 y 167 segundos. Canales de a tres, 229 segundos; de a uno, 536. Con el paso 3-C, eso queda fuera del corte |
| Ensayo de T1, 26/12, con la versión anterior (7db59ce4c) | Corte de 144 segundos y vuelta atrás de 169, sin construir. Cambio de la base: 17 segundos, a la primera, con los 17 detenidos |
| **Ida de `2cb096d08` a `2dd060be4`, con los 18 servicios (otra sesión, 26/12)** | **Corte de 164 segundos sin construir: 23 de cambio de base y 128 hasta quedar sanos. 0 operaciones mal, libro en 0** ([salidas](https://github.com/pabloarauzcaballero/pasanakubackend/blob/claude/s1-ensayo-pase-completo-20261226/docs/trabajo/2026-12-26-s1-ensayo-pase-completo/evidencia/la-ida.txt)) |
| Guiones de esta guía, 26/12, contra un servidor simulado con una base sintética | `cerrar`, `desplegar`, `volver` y `reabrir` terminaron en `SEGUIR`, con el cambio de base real. Sin construir ni levantar servicios |
| Vuelta de `2dd060be4` a `2cb096d08`, con los 18 servicios (otra sesión, 26/12) | 179 segundos, sin construir; 537 tablas iguales a las del respaldo. Construir las 17 imágenes, de a una, llevó 19 minutos en una máquina de 4 núcleos, sin las webs ni la app |
| Vuelta atrás | 3 minutos 1 segundo, con las imágenes viejas ya construidas. Si hay que reconstruirlas, se suma ese tiempo |

Las consultas del paso 3 están completas. Se vuelven a bajar el día del pase, por si cambiaron.

**No ensayado:** el servidor, Coolify, Traefik, los certificados, los guiones del servidor que no están en el repositorio, el portal y
los datos reales de TEST. **El reinicio de PostgreSQL visto en el ensayo ya tiene causa**: el control de salud de Docker, cuando la base queda bloqueada, puede
hacer que PostgreSQL se reinicie. La guía lo evita de dos formas: detiene PgBouncer antes del cambio de nombre y revisa el control en el paso 2-B.

## En qué difiere de la guía de #1001

| Tema | #1001 | Esta |
|---|---|---|
| De dónde parte | `5b391ffd8` | `e0e600dbc` o `e74ddb1b6`, o sea #1001 ya desplegado. El esquema se ensayó desde las dos versiones, pero desde la vieja falta la cuenta de `aportes` |
| Variables nuevas | `URL_BACKOFFICE` | Además las cuentas de servicio, el segundo factor y las de retiros. Si TEST ya tiene #1001, las suyas ya están |
| `APORTES_SERVICIO_*` | No se carga | **Obligatoria**, como las otras diez cuentas |
| Permiso `BYPASSRLS` | No lo pide | Se comprueba antes del corte |
| PgBouncer al volver atrás | Pausarlo solo si el cambio de nombre falla | Se detiene siempre antes: evita el error |
| Si dice `SIN DESPLEGAR` | Borrar `ultimo-fallido` y repetir | Igual; además distingue el caso de cuentas faltantes, en que no se tocó nada |
| Vuelta atrás | Restaurar respaldo y revertir la fusión | Igual |
