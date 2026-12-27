> **AVANCE: 13 / 16 — 81,3 %.**

> **CÓDIGO FINAL, 27/12, 05:15 UTC. Este recuadro manda sobre lo que sigue.**
> - **Código del pase: `4d162bbba47dc5d6360f4620990938c989d1131c`. Guiones: `da9ebe61642614f4011ecf6300835e0baa567ec7`.**
> - **Piezas:** se exigen las de la tercera tanda (286, 307, 111, 65/208, 245, 284/181, 218, 216, 120/277 y 116). Afuera: la cuota con código, la 127 y corregir una cuenta rechazada.
> - **`desplegar`** exige que la última `preparar` haya terminado en `SEGUIR`. La lista de cargos se reemplaza solo si el juicio la acepta.
> - **Reinicios:** quedan anotados desde `desplegar`. El primero se muestra siempre como `AVISAR`; el segundo del mismo servicio es `PARAR` y no se borra repitiendo. Un servicio detenido también frena.
> - **Variables:** `preparar` y `cerrar` frenan si `CRIBADO_LISTAS_SIMULADAS` o `CRIBADO_DOBLE_DISPONIBLE` no están en `true`.
> - **Pruebas, sin red** ([salida](./evidencia/bateria-da9ebe616.txt)): `revision` 56 de 56 con los guiones finales. `frenos` 29 de 29, `fallas` 34 de 34 y los cortes de `desplegar` con `90639a32d`, dos cambios chicos antes. Con los guiones de antes, `revision` da 12 `MAL`.
> - **Datos, de `2cb096d08` a `4d162bbba`** ([salida](./evidencia/ensayo-de-datos-4d162bbba.txt)): ninguna tabla pierde filas, ninguna columna borrada, y la vuelta atrás queda igual al punto de partida.
> - **Falta:** la corrida del CI de ese código, que a las 05:12 UTC no había terminado; construir la imagen del ensayo 3-B, que sin red no se puede; y el servidor real.

> **CORRECCIONES del 27/12, tras la revisión independiente de `a678cb2f9`.**
> - **Guiones: `1744ed7e091a9ca135cee0823e29d36d3d6fc73f`.** `guiones/PASE` sigue en `33248b721`: falta el código final.
> - **Reinicios:** `confirmar` compara con la cuenta tomada al terminar `desplegar`, contenedor por contenedor. Frena si sube o si no está sano; los viejos los avisa `preparar`.
> - **Dinero que no cuadra:** `preparar` lo avisa y `cerrar` lo anota fila por fila. `confirmar` frena solo por filas nuevas, aunque la cantidad sea la misma, y muestra las viejas como `AVISAR`.
> - **Un cargo cambiado después de `preparar`:** `desplegar` dice la salida, y `preparar` se puede repetir con TEST cerrado y la fusión hecha.
> - **La entrada cerrada a mano:** repetir `comprobar` la abre. **Kafka caído:** `cerrar` y `confirmar` dan `PARAR`.
> - **La hora:** `cerrar` da `PARAR` desde las 12:00 (desde las 16:00 si TEST ya estaba cerrado); `desplegar` avisa desde las 14:00.
> - **`fijar.sh`** falla si la hoja o `instalar.sh` no quedan con los códigos nuevos.
> - **Batería, sin red** ([salida](./evidencia/bateria-1744ed7e0.txt)): `revision` 45 de 45, `frenos` 29 de 29, `fallas` 34 de 34 y los cortes, todos en `SEGUIR` al repetir. Con los guiones de antes, `revision` da `MAL` donde estaba cada falla.
> - **Sin ensayar:** el servidor real y la app de Coolify. `confirmar` se probó bloque por bloque, no de punta a punta con servicios.

> **CIERRE del 27/12, 03:40 UTC.**
> - **Guiones: `7cbbb9e93857568bac6b22b7c0885a370989f67d`.** La [hoja corta](../2026-12-25-d1-pases/HOJA-CORTA.md) y `instalar.sh` ya los tienen fijados. `guiones/PASE` sigue en `33248b721`: falta el código final, y se pone con `guiones/fijar.sh`.
> - **Horario: domingo 27, preparación de 08:00 a 10:00 y pase de 10:00 a 16:00, hora de Bolivia.** El límite para cerrar sigue siendo las 12:00, y volver atrás tiene que terminar antes de las 20:00: esos dos no se corrieron. Los choques con lo automático están en la guía, «Lo automático, contra el horario del domingo».
> - **La dirección de TEST ya no está fija en ningún comando:** `comprobar` la exige en `DOMINIO_DE_TEST` y, sin ella, dice `PARAR` antes de hacer nada.
> - **Batería:** sobre `7cbbb9e93`, en cinco servidores simulados sin red ([salida](./evidencia/bateria-7cbbb9e93.txt)). `fallas`: 34 de 34. `frenos`: 29 de 29. Cortes: 13 de 14 a la primera, y el último («volver, cortado al volver a desplegar») dio `PARAR` por un defecto del doble de Docker; corregido el doble, sin tocar los guiones, terminó en `SEGUIR`.
> - **El arreglo de `alarmas` (489fa6b9b), verificado:** con `alarmas` arriba, `comprobar` y `abrir` terminan en `SEGUIR` y `confirmar` corre sus 25 comandos. Al quitar el arreglo, `comprobar`, `confirmar`, `abrir` y `volver` dan `PARAR`.
> - **No quedó en `SEGUIR` en el simulador:** `preparar` termina con 5 `PARAR`: CI, tokens, dos de los datos de demostración, y el ensayo sobre una copia (3-B), que sin red no puede construir su imagen; con red había pasado sobre `bdd403577` y no cambió. `confirmar` no llega a `SEGUIR` porque faltan servicios reales. De `abrir` se corrió solo su comando propio, no los que comparte con otras etapas.
> - Falta: la revisión independiente, la corrida completa del CI, el código final, y el servidor real.

# Reporte — Guía del pase completo a TEST y ensayo de datos

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s2-guia-pase-completo-20261226`
- Código del pase: `33248b721` (`dev`; es el PR #1205, `2dd060be4`, sin diferencias fuera de `docs/`), sobre `test` en `2cb096d08`.
- Peldaño de evidencia: `TESTED` para la guía y los guiones; el servidor real no se tocó.
- **Empezar por:** [HOJA-CORTA.md](../2026-12-25-d1-pases/HOJA-CORTA.md).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diferencia de despliegue, rubro por rubro | `git diff 2dbb9fbc1 2dd060be4` | PASS · [diferencia](../2026-12-25-d1-pases/DIFERENCIA-PASE-COMPLETO.md) |
| H1.S1.M2 | 2 canales nuevos; 502 en total, y a TEST le faltan 94 | `listar_topicos.py` | PASS · misma hoja |
| H1.S2.M1 | El esquema entra dos veces sin perder filas y queda igual a una base nueva | `ensayo/datos.sh 2cb096d08 2dd060be4` | PASS · [salida](./evidencia/ensayo-de-datos.txt) |
| H1.S2.M2 | La corrección 304 toca solo lo que corresponde | guion con 11 casos | PASS · [salida](./evidencia/condicion-304.txt) |
| H1.S2.M3 | Ningún arreglo perdido (275) | `ensayo/comparar-ramas/` | PASS · [salida](./evidencia/comparacion-275.txt) |
| H1.S3.M1 | Hoja corta, con pasos y personas | lectura; 704 palabras | PASS |
| H1.S3.M2 | El código final está en un solo archivo | `grep` del commit | PASS · `guiones/PASE` |
| H1.S3.M3 | Guiones que corren los comandos de la guía y se detienen solos | cadena en un servidor simulado | PASS · [salida](./evidencia/guiones-simulados.txt) |
| H1.S3.M4 | `piezas` acepta el código del pase y rechaza el anterior | `piezas` en los dos | PASS · 37 de 37; con `2dbb9fbc1`, 8 faltantes y `PARAR` |
| H1.S3.M5 | Guía, hoja de la persona, variables, plan B y aviso, para un solo pase | `grep` de restos de «paso 1» y «paso 2» | PASS |
| H1.S3.M6 | `cuentas`, `cerrar`, `desplegar`, `volver` y `reabrir` | cadena en un servidor simulado | PASS · misma salida |
| H1.S3.M8 | Se instala un commit exacto, y cada etapa comprueba que nada cambió | `instalar.sh` desde GitHub | PASS · [salida](./evidencia/cortes-y-frenos.txt) |
| H1.S3.M9 | Después de un corte, repetir la etapa la termina | `serie-de-cortes.sh` | PASS · misma salida |
| H1.S3.M10 | Cada freno probado da `PARAR` | `frenos.sh` | PASS · misma salida |
| H1.S3.M11 | Control de las listas simuladas, solo si el código las trae | `cargadas` con `ed6dd4f3d` | PASS · misma salida |

## A medias
### H1.S3.M7 — `preparar`, `comprobar`, `confirmar` y `abrir` con servicios de verdad
- Qué anda: `preparar` corre sus 73 comandos y `comprobar` los 14, con respuestas simuladas. De `confirmar`, corren los 25. Los juicios se probaron con salidas de ejemplo.
- Qué no anda: `preparar` termina con 4 `PARAR` y `confirmar` con 9, por datos de demostración y porque ahí no hay servicios que respondan (tokens, alarma, colas, topes).
- Qué falta exactamente: `abrir` no se corrió. Falta correr las cuatro en el servidor real. `preparar` se corre hoy y no cambia lo que usa la gente; las otras tres, el domingo.
- Dónde quedó: `docs/trabajo/2026-12-25-d1-pases/guiones/`, en esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Tercera tanda, si entra | `TODO` | La orquestadora da el commit: se cambia `guiones/PASE` y el commit del paso 1 de la hoja, y se repiten `ensayo/datos.sh`, la comparación de ramas y `piezas` |

## Evidencia
```text
$ bash ensayo/datos.sh 2cb096d08 2dd060be4
   tablas: 537; filas: 2358
   pierden filas: 0; cambian contenido: 1; ganan filas: 10; columnas borradas: 0
   tablas que cambian en la segunda: 0
   objetos: 13195; lineas de deriva: 0
BOB | 17000.00 | 17000.00 | 53
asientos descuadrados | 0
   4154 ms; tablas distintas contra el punto de partida: 0      (vuelta atras)

Condicion 304: 2 entregas pagadas completadas y 5 sin un pago confirmado que copiar
Condicion 304: 0 entregas pagadas completadas y 5 sin un pago confirmado que copiar   (segunda vez)

Comparacion 275: candidatos 1582 · fuera 470 · ramas con algo 154 · sin poder leer 0
```
- Artifact de capturas: ninguno, sin cambio visual.
- Los servicios los ensayó la otra sesión: ida con 18 de 18 sanos, corte de 164 segundos sin construir y 0 operaciones mal.

**Qué hace la corrección 304.** Completa fecha y monto solo en entregas pagadas con un pago confirmado, y solo si faltan. Las demás no se tocan y se informan. No crea ni cambia asientos: el libro da igual antes y después. Correrla dos veces no cambia nada más. La vuelta atrás es la del respaldo. No calcula importes: copia el del pago, así que no redondea.

## No cubierto
- El servidor real, Coolify, Traefik, los certificados y los datos de TEST. Los conteos son sobre datos sintéticos.
- Cuánto tarda en construir ese servidor. Es la parte más larga; `preparar` lo lee del registro.
- La app en iPhone.
- El perfil con que corre TEST: la documentación dice `local`. El control lo lee en el servidor si el código trae la 216.
- El corte de `cuentas`: se repitió entera, pero no se la cortó a la mitad.
- `volver` en el simulador devolvió la base; no reconstruyó imágenes ni levantó servicios.

## Desvíos del plan
- Los comandos de la guía se extraen y se corren solos con `pase.sh`. Así la persona corre una etapa, no 141 comandos.
- Se sacaron de la guía tres tramos de código que no viene en este pase.

## Riesgos residuales
- **Corregido hoy, y pesa:** el guion nuevo del servidor no despliega si en Coolify faltan las variables de `notificaciones` y `alarmas`. La guía anterior las creaba después de desplegar, y el pase se habría frenado con TEST cerrado. Ahora se preparan el sábado.
- **Corregido hoy, con los cortes:** repetir `desplegar` a medio terminar se trababa; un corte al recrear la base la dejaba sin levantar; un intento fallido no se reintentaba por 10 a 30 minutos; una etapa podía cruzarse con un despliegue que seguía por detrás; y una etapa repetida y cortada quedaba como buena por la vez anterior.
- **Corregido hoy:** `cerrar` no volvía a mirar que reemplazo, disolución y traspaso siguieran apagados.
- **Corregido hoy:** la vuelta atrás fallaba si el pase se intentaba dos veces, porque la base guardada ya tenía ese nombre. Ahora lleva la hora, y el cambio es todo o nada.
- **Corregido hoy:** la comparación de topes aprobaba aunque no pudiera comparar. Ahora, si no compara los 17 servicios, para.
- Quedó afuera del pase un arreglo del backoffice sin PR, de la rama `claude/e16-guia-sin-red-20261226` (`8ad7081be`). No frena.
- Las horas de la hoja son estimadas. Si a las 14:00 no terminó, decide la persona de la vuelta atrás.

## Decisiones y ambigüedades
- Si la base no tiene `init`, se agrega solo; si el archivo del servidor no coincide con lo que corre, no se toca y se avisa. A confirmar con la orquestadora.
- Se necesitan 2 personas de publicidad distintas, porque quien crea no aprueba. A confirmar con la orquestadora quiénes son.
