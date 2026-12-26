> **AVANCE: 13 / 16 — 81,3 %.**

> **PARADO por orden el 26/12, a las 22:25 UTC. Nadie empieza en el servidor.** Lo de este recuadro manda sobre lo que sigue.
> - **Última versión de los guiones: `489fa6b9b`.** Corrige que `comprobar`, `volver` y las demás etapas dieran siempre `PARAR` después de desplegar, porque el servicio `alarmas` usa la imagen del esquema. **Su batería de pruebas se cortó: sin verificar.** Por eso H1.S3.M9 y H1.S3.M10 vuelven a `A MEDIAS`.
> - **`HOJA-CORTA.md` todavía apunta a `bdd403577`, que tiene ese defecto.** Falta cambiar el commit del paso 1.
> - Con `bdd403577` la batería terminó: [salida](./evidencia/bateria-bdd403577.txt). `abrir` dio `PARAR` por los datos de demostración.
> - Falta: repetir `todo.sh` con `489fa6b9b`, la revisión independiente, la corrida completa del CI y el código final del pase.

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
