# Pase a TEST: qué hacer el día del pase

**TERCER PASE.** TEST está con el segundo pase (`a2d579fdc6`). **Primero el segundo tiene que estar terminado** (`confirmar` y `abrir` en `SEGUIR`, con los guiones que hoy están instalados). Se prepara desde las 07:00 con TEST andando, y se cierra a las 09:00 (nunca desde las 12:00). Hora de Bolivia. Nadie tiene que cargar variables nuevas.

**Se instala el domingo 03/01** (el 02/01 no salió). Donde la guía dice 02/01, vale el 03/01; los códigos no cambian. **La invitación para activar la cuenta vence el lunes 04/01 a las 11:00:** sin cuenta activa no se instala, y conviene activarla apenas se pueda.

Si algo del tercer pase ya se hizo antes del 03/01: `preparar` vale 12 horas, así que **se repiten los pasos 5 y 6**; B se vuelve a mirar (`abrir` del segundo prende el despliegue automático), y si la orquestadora ya fusionó en `test`, no se fusiona otra vez.

**Qué hora manda.** Los límites son los de la guía: no se cierra desde las 12:00, se decide sobre volver atrás a las 16:00, no se despliega desde las 18:00 y volver atrás termina antes de las 20:00. El plan del día es el de **esta hoja** (07:00 y 09:00, como el primer párrafo de la guía); donde la guía habla de cerrar a las 10:00, vale esta hoja.

**Si `confirmar` o `abrir` del segundo pase no llegan a `SEGUIR` (por ejemplo, porque la cuenta del dueño no se activa), no se instala. No hay excepción.**


## Cómo se trabaja

1. Abrir una terminal y entrar con `ssh root@161.97.85.216`. Después, `cd /opt/aportaya`. Si se corta la conexión, repetir esas dos cosas.
2. Copiar el comando **entero**, pegarlo y apretar Enter. No pegar el siguiente hasta que termine.
3. Leer las últimas líneas:

| Dice | Qué hacer |
|---|---|
| **`SEGUIR`** | Salió bien. Pasar al paso que sigue |
| **`AVISAR`**, en algún renglón | No frena. Contárselo a la orquestadora |
| **`PARAR`** | **No hacer nada más.** Mandar a la orquestadora lo que se ve en pantalla y esperar su respuesta. Hay solo dos excepciones: si lo dice `comprobar`, además cerrar la entrada; si lo dice `confirmar`, esperar 15 minutos y repetirlo una vez |
| Nada de eso, o se cortó | Es como `PARAR`. Para mirar: `bash pase/pase.sh ver`. Si la conexión se cortó o el servidor se reinició, repetir el mismo comando: está hecho para repetirse |

**Nunca:** pegar claves en un chat, fusionar en `test`, ni apretar «Redeploy» en Coolify si esta hoja no lo dice.

**Desde las 07:00 y hasta que `desplegar` termine, nadie da ni quita cargos en el backoffice** (las bajas de A0 van antes). Si pasa, `desplegar` dice `PARAR` y la orquestadora va a pedir que se repita `preparar` y, con `SEGUIR`, otra vez `desplegar`.

**No empezar hasta que la orquestadora diga que los guiones y el código final están listos.**

## Antes · una sola vez

| Paso | Copiar o hacer | Si sale bien |
|---|---|---|
| A0 | **Bajas y consulta en `6\|4`**: la sección «Administradores», de abajo | Dice `6\|4` |
| A | Con `6\|4`: `bash pase/pase.sh confirmar` y `bash pase/pase.sh abrir` del **segundo** pase, si faltan. **`abrir` solo después del paso A-bis** | `SEGUIR` los dos |
| A-bis | Después de `confirmar` y **antes de `abrir`**: el bloque «Antes de `abrir`», de abajo | Los dos códigos son iguales |
| B | `systemctl disable --now aportaya-autodespliegue.timer` | `systemctl is-active aportaya-autodespliegue.timer` dice `inactive` |
| C | El bloque «cerrar el segundo» de la [guía](./GUIA-DEL-PASE.md#antes-del-tercer-pase--cerrar-el-segundo), entero | `SEGUIR` |
| D | En Coolify: mirar que «Auto Deploy» siga **apagado** en `aportaya-api`, `aportaya-backoffice`, `aportaya-web` y `aportaya-movil`. No se carga ninguna variable | Apagado en los cuatro |
| E | **Recién con B, C y D hechos**, avisar a la orquestadora: ella fusiona en `test`, con un mensaje **sin `[skip ci]`**. Nada se despliega todavía | Contesta que `test` tiene el código y que la app se construyó |

### Administradores (A0), en este orden y antes de `confirmar`

Con `8|4`, que es lo que daba el 01/01 sin las bajas, `abrir` del segundo pase dice `PARAR`, y `preparar` del tercero también.

1. Dar de baja las dos cuentas de operador del 31/12 (la orquestadora dice cuáles).
2. Correr la consulta (la orden trae sola el archivo):

```bash
I=f1af9547a553c810948d9a7261a53e465977862f; cd /opt/aportaya; git -C repo fetch -q origin $I && git -C repo show $I:docs/trabajo/2026-12-25-d1-pases/consultas/administradores-sin-ficha.sql | docker exec -i aportaya-postgres psql -U "$(docker exec aportaya-postgres printenv POSTGRES_USER)" -d pasanaku -X -q -tA -F'|'
```

3. Recién con `6|4`, seguir con el paso A.

**Si no da `6|4`:** no seguir, no tocar la base a mano y mandar los dos números a la orquestadora. Se revisa que las dos bajas hayan quedado hechas. Si no se consigue `6|4`, no se instala.

### Antes de `abrir` el segundo pase

`abrir` prende el despliegue automático. Si lo construido no es lo que está en `test`, redespliega el código de antes, que desde el 1/1 falla. Leído en el servidor el 01/01 a las 20:41: los dos eran `5d3446ed0a242ad673eec9d4d2fc65f8d61e7a25`. **No dar por bueno ese dato:** si desde entonces se fusionó en `test`, van a ser distintos, y corresponde la marca de abajo. Se mira justo antes de `abrir`:

```bash
cd /opt/aportaya; cat ultimo-construido; git -C repo ls-remote origin refs/heads/test | cut -f1
```

Si son iguales, seguir con `abrir`. **Si son distintos,** avisar a la orquestadora y, con su sí, antes de `abrir`, marcar ese commit como agotado para que no se intente:

```bash
cd /opt/aportaya; S=$(git -C repo ls-remote origin refs/heads/test | cut -f1); [ ${#S} = 40 ] && [ "$(cat ultimo-construido)" != "$S" ] && { echo "${S:0:7}:marca-a-mano" > ultimo-fallido; echo "${S:0:7} 9 0" > ultimo-fallido.reintento; }; cat ultimo-fallido ultimo-fallido.reintento 2>/dev/null
```

**Candados de la base** (leídos en el servidor): `max_connections` 300 y `max_locks_per_transaction` 64, o sea 19.200. En el ensayo, el cambio de base llegó a 15.908 a la vez.

**Paso 1. Bajar los guiones.** Copiar las dos líneas:

```bash
I=f1af9547a553c810948d9a7261a53e465977862f; cd /opt/aportaya
git -C repo fetch -q origin $I && git -C repo show $I:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh | bash
```

El paso 1 termina con: `codigo del pase: 1917a0e26 · guia: 04eaa32b886415915da0967376264c19bc171fc7` y, abajo, `SEGUIR`. Si los códigos no son esos, es `PARAR`.

## El 03/01 · desde las 07:00

| Paso | Copiar o hacer | Si sale bien |
|---|---|---|
| 1-quin | `bash pase/pase.sh mirar`. Anota cómo está TEST; los pasos que siguen lo usan | Termina diciendo `CAMINO 1`. Con otra cosa, avisar a la orquestadora |
| 5 | `bash pase/pase.sh preparar` | `SEGUIR`. Revisó todo y ensayó el cambio en una copia. Mandar el resumen a la orquestadora. Si dice que falta algo de Coolify, cargarlo y repetir. Si pide confirmar tarifas que cobran, mandarlo a la orquestadora: ella dice el comando con `TARIFA_CONFIRMADA=` |
| 6 | `bash pase/pase.sh canales` | `SEGUIR` |
| 7 | Mandar el [aviso 1](./AVISO-A-QUIENES-PRUEBAN.md) a quienes prueban, si no salió todavía, y confirmar a las personas de abajo | Todas contestaron |

- `PARAR SOLO POR EL CI`, en el paso 5: hacer el paso 6 y avisar. Antes de cerrar hay que repetir el 5 y que diga `SEGUIR`.
- Si la orquestadora cambia el código del paso 1, repetir los pasos 1, 5 y 6 con la hoja nueva.
- **Si a las 09:00 falta algún `SEGUIR`, no se cierra.** Se puede esperar hasta las 12:00. Desde esa hora no hay pase, y `cerrar` dice `PARAR`.

No se corren `cuentas` ni `correo`: las cuentas y las variables ya están.

**Nunca correr `proveedor_qr_test.sh --retirar`:** ya no se puede deshacer desde el sistema.

## Desde las 09:00 · El pase

| Hora | Copiar o hacer | Si sale bien |
|---|---|---|
| 09:00 | `bash pase/pase.sh cerrar` y, cuando lo pide, escribir `CERRAR` | `SEGUIR`. TEST quedó cerrado, con un respaldo probado |
| 09:30 | Nada que hacer: la fusión en `test` ya se hizo en el paso E; si hiciera falta otra, la hace la orquestadora, nadie más | — |
| 09:35 | `bash pase/pase.sh desplegar`. Tarda unas 2 horas y media: no tocar nada | `SEGUIR`. TEST quedó abierto con la versión nueva. Todavía no avisar |
| 12:10 | `DOMINIO_DE_TEST=aportaya.161.97.85.216.sslip.io bash pase/pase.sh comprobar` | `SEGUIR` |
| 12:20 | Las personas de abajo prueban con la app nueva. En el backoffice, las tres operaciones de dos personas: una pide y **otra distinta** aprueba, con datos inventados | Todas dicen que anduvo |
| 13:00 | Sistemas **cierra sesión en el backoffice y vuelve a entrar**. Con 15 minutos o más desde que terminó `desplegar`: `bash pase/pase.sh confirmar`. Sistemas tiene que ver la alarma de prueba y marcarla como leída | `SEGUIR` |
| 13:40 | `bash pase/pase.sh abrir` | `SEGUIR`. Mandar los [avisos 2 y 3](./AVISO-A-QUIENES-PRUEBAN.md) |
| Después | Instalar el guion del reinicio: «Paso 9» de la [guía](./GUIA-DEL-PASE.md#paso-9--que-la-base-arranque-sola-después-de-un-reinicio-una-sola-vez), una sola vez | Dice `la base esta corriendo: no se hace nada`. Terminó |

**Si `comprobar` dice `PARAR`,** además de avisar, cerrar la entrada con el comando que muestra. Cuando la orquestadora diga que está resuelto, copiar otra vez el mismo comando de las 12:10: abre la entrada solo y vuelve a revisar.

**Si `confirmar` dice `PARAR`,** avisar, esperar 15 minutos y repetirlo una vez. Si dice que hay dinero **nuevo** que no cuadra, no repetirlo hasta que la orquestadora conteste. Si nombra un servicio que se reinició, al repetir pasa solo si no volvió a reiniciarse.

## Si algo sale mal

| Qué pasó | Qué hacer, solo cuando la orquestadora lo diga |
|---|---|
| `cerrar` dijo `PARAR` y no se sigue | `bash pase/pase.sh reabrir`. Para `abandonar`, antes la orquestadora deshace la fusión, que ya está hecha, y se corre el bloque «Antes de `abandonar`», de abajo |
| Se preparó y al final no hay pase | La orquestadora deshace la fusión, se corre el bloque «Antes de `abandonar`», de abajo, y después `bash pase/pase.sh abandonar` |
| `mirar` dijo `CAMINO 2` y algo falla | **No hay vuelta a la versión de antes** (`volver` se niega: la base ya tiene el esquema nuevo). Se corrige y se repite la etapa que falló. Si lo que se rompió son los datos: `bash pase/pase.sh restaurar respaldos/ARCHIVO.dump` (sin archivo, los lista) y escribir `RESTAURAR`. Guarda antes lo que hay, deja los servicios detenidos y después se empieza otra vez desde `mirar`. Lo cargado después de ese respaldo deja de verse |
| `guardadas`, en `desplegar`, dice que no hay imagen | Las imágenes de la versión anterior se borraron: no se podría volver atrás. Parar y mandarlo a la orquestadora |
| `desplegar` o algo posterior no se arregla, o **a las 16:00 no terminó** | Llamar a quien decide volver atrás. Con su sí: `bash pase/pase.sh volver`, y escribir las palabras que pide. **Se pierde lo cargado desde las 09:00.** La orquestadora deshace la fusión con un commit nuevo |

### Antes de `abandonar`: dejar las imágenes de antes

`abandonar` prende el despliegue automático. `desplegar` marca la base como tocada **antes** de construir: si llegó a construir, `abandonar` ya se niega y lo que corresponde es `volver`. Este bloque es una comprobación de más, por si `:test` hubiera quedado cambiada por otra vía. La reversión de la fusión conserva los tres archivos de particiones (guía, «Si algo sale mal: volver atrás»). **Antes** de `abandonar`, copiar entero:

```bash
cd /opt/aportaya && bash <<'FIN2'
. bin/imagenes.sh
[ ! -e pase/estado/base-tocada ] || { echo "PARAR: la base ya cambio: no es abandonar, es volver. No se toco nada"; exit 1; }
V=$(cat ultimo-construido 2>/dev/null)
[[ "$V" =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: ultimo-construido no tiene el commit desplegado. No se toco nada"; exit 1; }
R=$(imagenes_aportaya | grep -vx aportaya/esquema); [ -n "$R" ] || { echo "PARAR: no veo imagenes. No se toco nada"; exit 1; }
F=; for r in $R; do docker image inspect "$r:test" >/dev/null 2>&1 || continue; docker image inspect "$r:sha-${V:0:12}" >/dev/null 2>&1 || F="$F $r"; done
[ -z "$F" ] || { echo "PARAR: sin imagen guardada de la version de antes:$F. No se toco nada"; exit 1; }
restaurar_test "$V"
M=0; for r in $R; do s=$(id_de_imagen "$r:sha-${V:0:12}") || continue; [ "$(id_de_imagen "$r:test")" = "$s" ] || { echo "$r quedo sin restaurar"; M=1; }; done
[ $M = 0 ] && echo SEGUIR || echo PARAR
FIN2
```

Con `SEGUIR`, `abandonar`. Con `PARAR`, no correrlo y avisar.

### Antes de `volver`: dejar las imágenes de antes

Si `desplegar` construyó imágenes y falló después, `:test` queda con las nuevas y `volver` las levantaría sobre la base vieja. Con el sí de volver atrás, **antes** de `volver`, copiar entero:

```bash
cd /opt/aportaya && bash <<'FIN'
. bin/imagenes.sh
read -r _ V _ < respaldos/pase-en-curso.txt
[[ "${V:-}" =~ ^[0-9a-f]{40}$ ]] || { echo "PARAR: respaldos/pase-en-curso.txt no tiene el commit de antes. No se toco nada"; exit 1; }
R=$(imagenes_aportaya | grep -vx aportaya/esquema); [ -n "$R" ] || { echo "PARAR: no veo imagenes. No se toco nada"; exit 1; }
F=; for r in $R; do docker image inspect "$r:test" >/dev/null 2>&1 || continue; docker image inspect "$r:sha-${V:0:12}" >/dev/null 2>&1 || F="$F $r"; done
[ -z "$F" ] || { echo "PARAR: sin imagen guardada de la version de antes:$F. No se toco nada"; exit 1; }
restaurar_test "$V"
M=0; for r in $R; do s=$(id_de_imagen "$r:sha-${V:0:12}") || continue; [ "$(id_de_imagen "$r:test")" = "$s" ] || { echo "$r quedo sin restaurar"; M=1; }; done
[ $M = 0 ] && echo SEGUIR || echo PARAR
FIN
```

Con `SEGUIR`, `volver`. Se puede repetir. Con `PARAR`, no correr `volver` y avisar. La imagen `esquema` no se toca: la reconstruye `volver`.

**Volver atrás tiene que terminar antes de las 20:00**: a esa hora el servidor borra imágenes que podría necesitar.

## Personas que hacen falta

| Quién | Cuántas | Cuándo |
|---|---|---|
| El dueño, que maneja el servidor y Coolify | 1 | De 07:00 a 16:00 |
| Orquestadora, que fusiona | 1 | De 07:00 a 16:00 |
| Quien decide volver atrás | 1 | De 09:00 a 20:00, por teléfono |
| Personas de prueba, con teléfono Android | 2 distintas | De 12:10 a 13:40 |
| Administradores, con su autenticador | 2 distintos | De 12:10 a 13:40 |
| Cumplimiento | 2 distintas | De 12:10 a 13:40 |
| Publicidad: una carga un negocio y otra lo aprueba | 2 distintas | De 12:10 a 13:40 |
| Accesos, Tesorería o Finanzas: proveedor de pago, trabajos de inversiones y cambio de administrador (una pide y otra aprueba) | 2 distintas por operación | De 12:10 a 13:40 |
| Sistemas, para ver la alarma de prueba: quien tiene el cargo «Administrador técnico de servicios». Si no hay nadie, un administrador de plataforma | 1 | De 13:00 a 13:40 |
| Contabilidad y Tesorería | 1 y 1 | Avisadas antes de las 09:00; desde las 12:10 |

Una persona puede cubrir dos filas, salvo donde dice «distintas». El detalle está en [PASOS-DE-LA-PERSONA.md](./PASOS-DE-LA-PERSONA.md). Las horas son estimadas: nadie lo ensayó en este servidor.

## Solo para la orquestadora: poner el código final

En su copia de la rama de los guiones, nunca en el servidor. Con el commit de 40 letras y números que se va a fusionar:

```bash
git fetch origin COMMIT_FINAL && bash docs/trabajo/2026-12-25-d1-pases/guiones/fijar.sh COMMIT_FINAL && git push origin HEAD
```

Cambia el código del pase en un solo archivo, `guiones/PASE`, y vuelve a fijar los códigos del paso 1 de esta hoja. Después hay que mandarle la hoja nueva al dueño.
