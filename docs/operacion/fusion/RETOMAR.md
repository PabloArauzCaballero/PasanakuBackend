# Retomar las fusiones hacia dev y TEST

Para quien no vio nada de esto. Actualizado: 2026-12-26, 02:37 UTC.
El repositorio es público: acá no se detallan fallas abiertas. Lo reservado se pregunta a quien coordina.

## Dónde está todo

| Rama | Commit | Qué tiene |
|---|---|---|
| `dev` | `bb206ad7e` | Hasta #1191 |
| `test` | `a1cea2507` | Hasta #1190. Se despliega sola: no fusionar sin seguir la guía del pase |
| `main` | `38e5fe977` | Producción, sin este lote |

## Orden de lo que falta

Se fusiona de a uno, con merge commit, y se espera `dev` en verde antes del siguiente.

El dueño del producto eligió **TEST en dos pasos**. Pase del paso 1: domingo 27/12, 08:00 de Bolivia (12:00 UTC). Las
condiciones que lo frenan están en `PLAN-B.md` de la rama `claude/d1-pases-20261225`.

**Paso 1**

| # | Qué | PR | Commit | Qué falta |
|---|---|---|---|---|
| 1 | Corridas 8 y 9, con #1191 | #1189 | `2f73f64ad` | Solo su CI. Vistos completos |
| 2 | Última unión, con #1200 | #1196 | `61372503e` | Vistos sobre ese commit y su CI, que ya corre. Trae #1189 adentro: al entrar 1, unirla a `dev` da el mismo árbol y no hay que repetir la CI |
| 3 | Documentos del pase | #1017 | `0a852563e` | Aprobado. Entra con `dev` en verde, cuando no corte otra corrida |
| 4 | Corrida chica | sin PR | rama `claude/e5-corrida-chica-20261226` | La arma E5 sobre `61372503e`. Su CI, cuando 2 libere la máquina de iPhone |
| 5 | Pase a TEST | #1198 (borrador, rehacer) | — | Ensayos de D1 y T1 sobre la punta de 4, y la guía del pase |

**Paso 2**

| Qué | PR | Commit | Qué falta |
|---|---|---|---|
| Bandeja, anuncios y 224 | #1202 (borrador) | `dcd6582cd` | Vistos; actualizarla |
| Negocios | #1178 | `f9bfcc68c` | R2, R3 |
| Texto del cierre | sin PR | `672427062` | revisión |
| Cuota por pedido con su app | #1197 (borrador) | `f4ba6eaa7` y la app de E2, sin publicar | La app se publica ANTES que el servidor. Incluye la 286 (`0c9c8e696`; falta R1) |
| Mejora visual | sin PR | `77bd73a94` (V1) y piezas sin publicar | Cherry-pick, SIN `1e8b4b37d` ni `3e5991fe2`. Las imágenes de referencia se regeneran una vez |
| Contratos de eventos | #1147 | `5a5d9f6cb` | Actualizarla |
| Lo que espera permiso | — | ver más abajo | E2, E7, E9 y E10 |

## Última unión (#1196): qué lleva y quién lo aprobó

Definitiva: `61372503e`. Base `88e35be31`. Los vistos de una pieza no aprueban la unión: hacen falta sobre el commit final.

| Condición | Commit | Vistos | Falta |
|---|---|---|---|
| 228 con #1191 | `8c8f86192` | R4, R7; R1 leyó | R1 (corrida) |
| 234 (#1023) | `482350fc0` | R6 un punto | R1, R3 y R4 sobre la punta final |
| 250 | `59e8c56a6` | R1, R7, T2 | — |
| 258 | `4e693df23` | R4, R5, R6 | — |
| 261 (#1194) | `75a436eb2` | R1, T2 | R7 |
| 262, parte 1 | `a8bb4bfea` | R3, R4, T2 | — |
| 269 | `8ea5a0788` | R2; R1 leyó | — |
| 270 y cierre de la 238 | `ed885bb6c` | R7, T2 | R1 |
| 276 | `7f9fa697e` | R4, R5 | — |
| 279 y tareas por rol | `80cb911bc` | R5; R1 y R7 leyeron | R1 (corrida), R6, E2E completo |
| 280 | `73e5698ae` | R4, R5 | — |
| 209 (#1193) | `1ce683ec4` | R4 | — |
| Tableros | `d6a1fe868`, `045800a57` | R3, R7 | — |
| Negocios | `5502edc47` | R2; R3 hasta `6c2411594` | — |
| App | `57fd5adc1` | R2, R6 | — |
| Peso del panel | `7b9d5f368` | — | R3 |

Antes de fusionarla: que contenga cada commit de la tabla y NO contenga `f4ba6eaa7`, `0c9c8e696` ni `1e8b4b37d` (comprobado
sobre `26e19ad9f` y lo que se sumó después), los vistos de R1 a R7 sobre `61372503e` y toda la CI en verde.

## Corrida chica: lo que ya está publicado

| Condición | Commit | Vistos que faltan |
|---|---|---|
| 285 | `453031e1c` | R4, R5 |
| 262, partes 2 y 3 | `9ac9f3ba0` | R3 conforme en `b327a4b0f`; falta R4 |
| Adjuntos del chat en el portal | `c3f3ca864` | 300: R3, R4; va después de la anterior |
| 281 | `2a329924c` | revisión |
| Guion del operador de TEST | `7d475afbf` | revisión |
| Extracto en la app | `89e12bcba` | R2 |
| 296 | `0b393c73a` | R4, R5; va después de la 285. Sin teléfono real |
| 299 (#1201) | `c5b65fb87` | R4 |
| Guía que no se puede bajar (E16) | `83e57687c` | R3 |
| Texto de `AP-CU11-25` en la app | en curso (E4) | R2 |

## Trabajo hecho que NO está en GitHub

Cada una de estas sesiones espera el permiso del usuario en su propio chat para publicar. Mientras tanto dejó una copia
(`git bundle`) como archivo adjunto en ese chat: solo la puede bajar el dueño de la cuenta.

| Sesión | Qué tiene | Commit local |
|---|---|---|
| E2 | App de la cuota, 205, 284 y 286 | `151e59329` |
| E10 | 249 (`7bce0114d`), visual (`1b30a9b55`), 283 (`a4801bff6`) | ver celda anterior |
| E7 | Unión de negocios | `2feae1760` |
| E9 | 111 y 127, ya unidas con la 285 y la 296 | `f475dd0f2` |

## Solo para PRODUCCIÓN, publicado

236 `4ab9b8286` · 230 y 240 `e59ece0c7` (reemplaza a #1188) · 253 `cb34e7f5a` · 266 `8957640a2` · 247 `8d61b2fe5` · 102 `19cf8138e` ·
92 `1ace9e0ec` (después de la 286) · 293 con la 282 `83fb8073d`.
191 `268f13c7a` · #1195 `5cbccc645` · `9df871d73` (E6) · 288 `da17241bb` (E4).
A medias, NO unir: 194 `cd479c1cb` · registros sin saldos `b649a8cc3` · movimientos sin identificadores `0c04567dd` (E1).
Cada una dice en su REPORTE qué falta.
Sin commit todavía: 268, 292, 294, 297 y 301. Todo lo de PRODUCCIÓN está en pausa; al reanudar, primero la 298.
Al unir 230/240 con la 261 chocan en `CU25DeclararIncumplimiento.java`: queda la llamada de la 261 (`aFavor.aplicar`), y
`CU25AtrasoDesestimadoTest` tiene que pasar. E6 agrega un control al unirlas.

## PR que se pueden cerrar

Se cierran con un enlace al que los reemplaza, recién cuando ese esté en `dev`. Las ramas no se borran.

- **Al entrar #1189** (su punta está adentro; comprobado por ascendencia): #979 #983 #1008 #1012 #1013 #1026 #1041
  #1042 #1066 #1067 #1068 #1074 #1082 #1092 #1094 #1103 #1109 #1123 #1141 #1164 #1170 #1175 #1176 #1179 #1182.
- **Al entrar #1196**: #995 #1014 #1018 #1023 #1032 #1047 #1076 #1088 #1156 #1168 #1174 #1177 #1178 #1186 #1187 #1192
  #1193 #1194.
- **Al entrar #1197**: #1059 #1060.
- **Sin clasificar**: el resto de los PR `claude/*`. Su punta no es antecesora de ninguna unión, pero el contenido puede
  haber entrado por otro commit. Comparar por contenido antes de cerrar.
- **#1200**: su commit entra dentro de #1196; se cierra al entrar esa.
- **No tocar**: los de Pablo (#1003, #1011, #1020), dependabot y #972.

## Reglas para fusionar

1. El visto nombra el commit exacto. Si la punta cambia, se pide de nuevo.
2. Toda la CI en verde, al día con `dev` y sin conversaciones abiertas. Un control que no corrió no cuenta como verde.
3. Dinero, identidad y permisos llevan siempre el control completo.
4. Nadie aprueba lo que hizo. No se fuerzan ramas ni se saltean controles. No se suben topes ni tiempos para pasar.
5. `[skip ci]` en todo menos en el último commit de la corrida. Nunca en el título del PR ni en el mensaje de merge.
6. Antes de fusionar, comprobar por ascendencia que cada commit aprobado está adentro.
7. Si `dev` se pone roja, se frena todo.

## Controles

```bash
export REPO=/ruta/al/repo F1=/carpeta/de/trabajo   # hace falta un PostgreSQL 16 en PGHOST=/var/tmp/f1pg, puerto 55432
C=docs/operacion/fusion/controles
bash $C/todo.sh <commit> origin/dev origin/test    # compila, contratos, alarmas, bóveda y esquema sobre base existente
./gradlew :servicios:<x>:test :servicios:<x>:webTest :servicios:<x>:integrationTest
bash $C/fusion.sh <PR> <commit> <dev esperado> <árbol esperado> "<mensaje>"
```

- `./gradlew test` corre solo las unitarias. Las que usan base son `integrationTest`: sin ellas no hay prueba de dinero.
- El árbol esperado sale de `git merge-tree --write-tree <dev> <commit>`. `fusion.sh` no fusiona si algo no coincide.
- `esq.sh` usa el comparador del commit `722055921`; hay que tenerlo descargado.
- Las copias de `controles/` llevan las rutas como variables; con las rutas originales corrieron, estas copias no.
- Si «Release iOS» se cancela por falta de máquina, se relanza solo ese trabajo.

## Números libres

nucleo-financiero 3.45.0 · aportes 4.12.0 o 5.1.0 · grupos 3.14.0 · garantia 5.8.0 · publicidad 6.1.0 · identidad 2.40.0 ·
cumplimiento 3.8.0 · conversaciones 0.6.0 · transparencia 1.4.0 · auditoria 1.3.0 · tarifas 6.5.0 · notificaciones 1.7.0 ·
entregas 6.5.0 · erp 1.4.0 · ALR-67 · R-BIL-63 · R-UIF-26 · R-SEG-24 · R-GAR-30 · R-TAR-29 · AP-CU12-26 · AP-CU19-21 ·
AP-CU20-11 · AP-CU25-19 · AP-CU30-14 · AP-CU68-22. La última condición usada es la 301.
