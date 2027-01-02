# Pase a TEST: qué hacer el día del pase

**TERCER PASE.** TEST está con el segundo pase (`a2d579fdc6`). **Primero el segundo tiene que estar terminado** (`confirmar` y `abrir` en `SEGUIR`, con los guiones que hoy están instalados). Se prepara desde las 08:00 con TEST andando, y se cierra y despliega de 10:00 a 16:00. Hora de Bolivia. Nadie tiene que cargar variables nuevas.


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

**Desde las 08:00 y hasta que `desplegar` termine, nadie da ni quita cargos en el backoffice.** Si pasa, `desplegar` dice `PARAR` y la orquestadora va a pedir que se repita `preparar` y, con `SEGUIR`, otra vez `desplegar`.

**No empezar hasta que la orquestadora diga que los guiones y el código final están listos.**

## Antes · una sola vez

| Paso | Copiar o hacer | Si sale bien |
|---|---|---|
| A | `bash pase/pase.sh confirmar` y `bash pase/pase.sh abrir` del **segundo** pase, si faltan. **Antes de `abrir`, avisar a la orquestadora** (ver «Estado de TEST» en la guía): puede disparar un redespliegue que desde el 1/1 falla | `SEGUIR` los dos |
| B | `systemctl disable --now aportaya-autodespliegue.timer` | `systemctl is-active aportaya-autodespliegue.timer` dice `inactive` |
| C | El bloque «cerrar el segundo» de la [guía](./GUIA-DEL-PASE.md#antes-del-tercer-pase--cerrar-el-segundo), entero | `SEGUIR` |
| D | En Coolify: mirar que «Auto Deploy» siga **apagado** en `aportaya-api`, `aportaya-backoffice`, `aportaya-web` y `aportaya-movil`. No se carga ninguna variable | Apagado en los cuatro |
| E | **Recién con B, C y D hechos**, avisar a la orquestadora: ella fusiona en `test`, con un mensaje **sin `[skip ci]`**. Nada se despliega todavía | Contesta que `test` tiene el código y que la app se construyó |

**Paso 1. Bajar los guiones.** Copiar las dos líneas:

```bash
I=f1af9547a553c810948d9a7261a53e465977862f; cd /opt/aportaya
git -C repo fetch -q origin $I && git -C repo show $I:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh | bash
```

El paso 1 termina con: `codigo del pase: 1917a0e26 · guia: 04eaa32b886415915da0967376264c19bc171fc7` y, abajo, `SEGUIR`. Si los códigos no son esos, es `PARAR`.

## MAÑANA · desde las 08:00

| Paso | Copiar o hacer | Si sale bien |
|---|---|---|
| 1-quin | `bash pase/pase.sh mirar`. Anota cómo está TEST; los pasos que siguen lo usan | Termina diciendo `CAMINO 1`. Con otra cosa, avisar a la orquestadora |
| 5 | `bash pase/pase.sh preparar` | `SEGUIR`. Revisó todo y ensayó el cambio en una copia. Mandar el resumen a la orquestadora. Si dice que falta algo de Coolify, cargarlo y repetir. Si pide confirmar tarifas que cobran, mandarlo a la orquestadora: ella dice el comando con `TARIFA_CONFIRMADA=` |
| 6 | `bash pase/pase.sh canales` | `SEGUIR` |
| 7 | Mandar el [aviso 1](./AVISO-A-QUIENES-PRUEBAN.md) a quienes prueban, si no salió todavía, y confirmar a las personas de abajo | Todas contestaron |

- `PARAR SOLO POR EL CI`, en el paso 5: hacer el paso 6 y avisar. Antes de cerrar hay que repetir el 5 y que diga `SEGUIR`.
- Si la orquestadora cambia el código del paso 1, repetir los pasos 1, 5 y 6 con la hoja nueva.
- **Si a las 10:00 falta algún `SEGUIR`, no se cierra.** Se puede esperar hasta las 12:00. Desde esa hora no hay pase, y `cerrar` dice `PARAR`.

No se corren `cuentas` ni `correo`: las cuentas y las variables ya están.

**Nunca correr `proveedor_qr_test.sh --retirar`:** ya no se puede deshacer desde el sistema.

## De 10:00 a 16:00 · El pase

| Hora | Copiar o hacer | Si sale bien |
|---|---|---|
| 10:00 | `bash pase/pase.sh cerrar` y, cuando lo pide, escribir `CERRAR` | `SEGUIR`. TEST quedó cerrado, con un respaldo probado |
| 10:30 | Nada que hacer: la fusión en `test` ya se hizo en el paso E; si hiciera falta otra, la hace la orquestadora, nadie más | — |
| 10:35 | `bash pase/pase.sh desplegar`. Tarda unas 2 horas y media: no tocar nada | `SEGUIR`. TEST quedó abierto con la versión nueva. Todavía no avisar |
| 13:10 | `DOMINIO_DE_TEST=aportaya.161.97.85.216.sslip.io bash pase/pase.sh comprobar` | `SEGUIR` |
| 13:20 | Las personas de abajo prueban con la app nueva. En el backoffice, las tres operaciones de dos personas: una pide y **otra distinta** aprueba, con datos inventados | Todas dicen que anduvo |
| 14:00 | Sistemas **cierra sesión en el backoffice y vuelve a entrar**. Con 15 minutos o más desde que terminó `desplegar`: `bash pase/pase.sh confirmar`. Sistemas tiene que ver la alarma de prueba y marcarla como leída | `SEGUIR` |
| 14:40 | `bash pase/pase.sh abrir` | `SEGUIR`. Mandar los [avisos 2 y 3](./AVISO-A-QUIENES-PRUEBAN.md) |
| Después | Instalar el guion del reinicio: «Paso 9» de la [guía](./GUIA-DEL-PASE.md#paso-9--que-la-base-arranque-sola-después-de-un-reinicio-una-sola-vez), una sola vez | Dice `la base esta corriendo: no se hace nada`. Terminó |

**Si `comprobar` dice `PARAR`,** además de avisar, cerrar la entrada con el comando que muestra. Cuando la orquestadora diga que está resuelto, copiar otra vez el mismo comando de las 13:10: abre la entrada solo y vuelve a revisar.

**Si `confirmar` dice `PARAR`,** avisar, esperar 15 minutos y repetirlo una vez. Si dice que hay dinero **nuevo** que no cuadra, no repetirlo hasta que la orquestadora conteste. Si nombra un servicio que se reinició, al repetir pasa solo si no volvió a reiniciarse.

## Si algo sale mal

| Qué pasó | Qué hacer, solo cuando la orquestadora lo diga |
|---|---|
| `cerrar` dijo `PARAR` y no se sigue | `bash pase/pase.sh reabrir`. Para `abandonar`, antes la orquestadora deshace la fusión, que ya está hecha |
| Se preparó y al final no hay pase | La orquestadora deshace la fusión y después `bash pase/pase.sh abandonar` |
| `mirar` dijo `CAMINO 2` y algo falla | **No hay vuelta a la versión de antes** (`volver` se niega: la base ya tiene el esquema nuevo). Se corrige y se repite la etapa que falló. Si lo que se rompió son los datos: `bash pase/pase.sh restaurar respaldos/ARCHIVO.dump` (sin archivo, los lista) y escribir `RESTAURAR`. Guarda antes lo que hay, deja los servicios detenidos y después se empieza otra vez desde `mirar`. Lo cargado después de ese respaldo deja de verse |
| `guardadas`, en `desplegar`, dice que no hay imagen | Las imágenes de la versión anterior se borraron: no se podría volver atrás. Parar y mandarlo a la orquestadora |
| `desplegar` o algo posterior no se arregla, o **a las 16:00 no terminó** | Llamar a quien decide volver atrás. Con su sí: `bash pase/pase.sh volver`, y escribir las palabras que pide. **Se pierde lo cargado desde las 10:00.** La orquestadora deshace la fusión con un commit nuevo |

**Volver atrás tiene que terminar antes de las 20:00**: a esa hora el servidor borra imágenes que podría necesitar.

## Personas que hacen falta

| Quién | Cuántas | Cuándo |
|---|---|---|
| El dueño, que maneja el servidor y Coolify | 1 | De 08:00 a 16:00 |
| Orquestadora, que fusiona | 1 | De 08:00 a 16:00 |
| Quien decide volver atrás | 1 | De 10:00 a 20:00, por teléfono |
| Personas de prueba, con teléfono Android | 2 distintas | De 13:10 a 14:40 |
| Administradores, con su autenticador | 2 distintos | De 13:10 a 14:40 |
| Cumplimiento | 2 distintas | De 13:10 a 14:40 |
| Publicidad: una carga un negocio y otra lo aprueba | 2 distintas | De 13:10 a 14:40 |
| Accesos, Tesorería o Finanzas: proveedor de pago, trabajos de inversiones y cambio de administrador (una pide y otra aprueba) | 2 distintas por operación | De 13:10 a 14:40 |
| Sistemas, para ver la alarma de prueba: quien tiene el cargo «Administrador técnico de servicios». Si no hay nadie, un administrador de plataforma | 1 | De 14:00 a 14:40 |
| Contabilidad y Tesorería | 1 y 1 | Avisadas antes de las 10:00; desde las 13:10 |

Una persona puede cubrir dos filas, salvo donde dice «distintas». El detalle está en [PASOS-DE-LA-PERSONA.md](./PASOS-DE-LA-PERSONA.md). Las horas son estimadas: nadie lo ensayó en este servidor.

## Solo para la orquestadora: poner el código final

En su copia de la rama de los guiones, nunca en el servidor. Con el commit de 40 letras y números que se va a fusionar:

```bash
git fetch origin COMMIT_FINAL && bash docs/trabajo/2026-12-25-d1-pases/guiones/fijar.sh COMMIT_FINAL && git push origin HEAD
```

Cambia el código del pase en un solo archivo, `guiones/PASE`, y vuelve a fijar los códigos del paso 1 de esta hoja. Después hay que mandarle la hoja nueva al dueño.
