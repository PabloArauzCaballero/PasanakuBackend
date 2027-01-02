> **AVANCE: 22 / 22 — 100 %.** Guía ensayada en un servidor simulado; el pase no se ejecutó en TEST.

# Reporte — guía del tercer pase a TEST

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pase-test-3-20270101`
- Peldaño: `TESTED`. Los guiones corrieron en un servidor simulado (PostgreSQL y almacén reales; el resto, dobles). Sin `VERIFIED`: nada corrió contra TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diferencia `a2d579fdc6..d6810d7127`, en la guía («Qué cambia con este pase») | `git diff`, `scripts/listar_topicos.py` en las dos puntas | 667 → 669 canales; compose sin cambios |
| H1.S1.M2, M3 | La guía parte del segundo pase; se suman las consultas de dos personas y `QR_INTEROP` | `pruebas/probar_guia.sh`; `piezas . origin/dev` | `TODO BIEN`; `SEGUIR` |
| H1.S1.M4 | Copia de `prometheus.yml` con respaldo | `pruebas/probar_guia.sh` | 7 casos bien |
| H1.S1.M5 | Hoja corta sin código final; `fijar.sh` se niega sin commit nuevo | ensayo en copia descartable | `evidencia/ensayo-fijar.txt` |
| H2 | Ensayo simulado sin `MAL`; en `preparar`, solo los cuatro `PARAR` del simulador (ver `LEER.md`) | corrida [53131652265](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53131652265) | 149 `bien`, 0 `MAL`; cortes repetidos x4: 32 y 0 |
| H3.S1.M1 | El doble ya no tapa el volumen de la base. Con el doble de antes, «otro volumen, mismos datos» da `MAL` (`MISMA BASE: SEGUIR`); con el nuevo, `bien` (`PARAR`) | corrida [53131652265](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53131652265) | `evidencia/ensayo-simulado.txt` |
| H3.S1.M2 | 4-B con la base protegida: compara el volumen; cantidades solo del mismo pase y con TEST cerrado desde entonces | `probar_guia.sh`; `volumen.sh` | 11 casos bien con Docker y PostgreSQL reales |
| H3.S1.M3, M5 | `bien` en un corte de `cerrar` exige `init=true` y sin «no se pudo proteger»; el corte de `volver` sin reloj | `probar_guia.sh`; corrida | cortes 15 y 0; x4: 32 y 0 |
| H3.S1.M4 | El flujo termina en rojo con cualquier `MAL` | el paso, contra salidas con y sin `MAL` | 1 y 0; corridas 53123436931 y 53126146871 en rojo, 53131652265 en verde |
| H1.S2.M1–M3 | Guion, unidad, prueba y «Paso 9» | `despliegue/host/pruebas/probar_ip_de_la_base.sh`; `shellcheck` | `TODO BIEN`; sin avisos |
| H4.S1.M1–M5 | Pase movido a `1917a0e26d`; ensayo con reloj en 2027-01-02 y base cortada a la medianoche de La Paz | corrida [53220922885](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53220922885) | cortes 15/0, fallas 34/0, frenos 43/0, revisión 60/0, caso real 3/3; `evidencia/ensayo-1917a0e26d.txt` |

## A medias
Ninguna.

## Pendiente
| Qué | Quién |
|---|---|
| Instalar el guion del reinicio (Paso 9) | Con el sí de la orquestadora |

## Evidencia
`evidencia/guia.txt`, `ip-de-la-base.txt`, `piezas.txt`, `ensayo-fijar.txt`, `ensayo-simulado.txt`. `bash -n` de los guiones y de los bloques extraídos: sin fallas.

## Qué falló en el ensayo y de quién era
| Qué falló | De quién | Arreglo |
|---|---|---|
| «Qué cargar», y en cadena `cerrar` y los dos casos de `VOLVER` | Simulador: faltaban tres variables y mandaba la del cron | `armar.sh` |
| Cuentas del almacén | Simulador: no devolvía las de `ERP` | `docker` |
| Prometheus en `desplegar` | Simulador: no tenía contenedor ni archivo | `armar.sh`, `docker` |
| Administradores sin ficha, fondos | Datos de demostración (igual en el segundo pase) | Explicado en `LEER.md` |
| El paso de Actions moría y `revision.sh` no corría | Flujo de Actions | `\|\| true` en `preparar` |
| La serie de cortes no cortaba nada | Simulador: no fusionaba antes de `cerrar` | `serie-de-cortes.sh`, con `bien`/`MAL` |
| Repetir tras un corte en 4-B daba `PARAR` y la base quedaba sin proteger, con nombre provisorio | **Guía** | `nombrar_pg` |
| El doble devolvía el archivo de Prometheus para cualquier montaje: el volumen de la base nunca se comparaba | Simulador (error mío) | `docker` |
| Con la base ya protegida, 4-B decía `SEGUIR` sin mirar el volumen | **Guía** | `como_antes` |
| `volver` cortado daba `MAL` y arrastraba otros: la fusión se deshacía a los 20 s y las 60 esperas, sin pausa, podían acabarse antes | Simulador | `serie-de-cortes.sh` |
| El paso que decide el color daba rojo siempre | Flujo de Actions (error mío) | `grep -q` |
| Dos `MAL` de «solo falta el CI» | Simulador: preguntaba al GitHub real | `armar.sh` |
| Error suelto en la primera instalación | `instalar.sh` | Orden de las redirecciones |

Referencia: la batería del segundo pase (corrida 53108383515) ya daba las de «Qué cargar» y los cortes sin efecto.

## El paso 4-B en este pase
Según una consulta de solo lectura de la orquestadora (2027-01-01; no la hice yo), la base de TEST ya tiene `init=true` y sigue
`respaldos/pg-antes.txt` del primer pase (30/12 15:55), con cantidades viejas. Se espera `ya estaba protegida: SEGUIR`: de ese archivo
solo se compara el volumen. Ensayado con la base protegida desde el comienzo y el archivo viejo, con menos y con más datos.

## No cubierto
- El `pg-antes.txt` del servidor (primer pase) se comparó el 1/1/2027 en solo lectura con los montajes de hoy de la base: `IGUAL`. No cubre un cambio posterior a esa hora.
- La hora de detención de la entrada (`State.FinishedAt`) es un doble en el ensayo.
- En el ensayo, Docker, Coolify, Kafka, systemd, GitHub y el despliegue son dobles: no se construyen imágenes ni se levantan servicios. `confirmar` no corre entero.
- `caido.sh`, `borrado.sh` y `paralelo.sh` no se corrieron.
- El guardián de la IP y su unidad no entran al ensayo: solo su prueba propia. systemd y Prometheus reales, sin probar.
- `scripts/test_listar_topicos.py` da 3 fallas con el código de esta rama (nace de la del segundo pase) y `OK` con `origin/dev`.

## Desvíos del plan
- El primer guion se escribió después del plan; el análisis fue anterior y de solo lectura.
- Se agregó un freno a `instalar.sh` (no cambiar de código con un pase a medias) y otro a `fijar.sh`.
- Se quitó el salto de avisos de Kafka, que fue de una sola vez.

## Riesgos residuales
- En `dev`, `sql/40_reglas/restricciones.sql` trae repetidos los bloques `R-GRP-16` y `R-GRP-18`. Se reaplican sin daño por su forma (`DROP IF EXISTS`, `IF NOT EXISTS`), leído y no ejecutado; el ensayo 3-B lo confirma.
- Volver atrás solo se puede restaurando la base.
- Con `init: true` ya puesto, 4-B no recrea la base. Los casos de base sin proteger quedan para una base nueva o restaurada en otro servidor.
- Las cantidades de un intento cortado dejan de mirarse si la entrada se volvió a abrir; ahí queda solo el volumen.

## Decisiones y ambigüedades
- Al 2027-01-01, `d6810d712` ya tiene una corrida completa de CI en verde (53106603341).
- Día del tercer pase: sin fijar (orquestadora).
- Quiénes son las dos personas de cada operación (Accesos).
- Si entra el #1290 (orquestadora).
- Si `QR_INTEROP` está apagado y faltan las cuentas sintéticas, cómo se vuelve a activar (dueño).

## Código 1917a0e26d (2027-01-01, noche)
- **Códigos:** pase `1917a0e26de4612e144d4c5dd93e9ac0a9e7481d`, guiones `04eaa32b886415915da0967376264c19bc171fc7`, instalar `f1af9547a553c810948d9a7261a53e465977862f`.
- **Desde el 1/1 el código de antes no aplica su esquema.** La vuelta atrás y `abandonar` exigen ahora que `test` conserve los tres archivos del arreglo. Es un cambio de control: lo confirma la orquestadora.
- **Candados:** el cambio de base llegó a 15.908 a la vez; con `max_connections=300` caben 19.200 (dato del repositorio, no leído del servidor).
- **No cubierto:** el servidor y sus datos; la construcción de imágenes; `ultimo-construido` real antes de `abrir` del segundo pase; la cuenta real de administradores; las pantallas nuevas; los dos trabajos de macOS del CI seguían corriendo.

## Cambios de texto pedidos por la revisión (2027-01-01)
- Solo cambió `HOJA-CORTA.md`: bloque antes de `volver`, comprobación antes de `abrir`, orden de las dos bajas, candados leídos en el servidor (300 × 64 = 19.200, dato de la revisión), horas y «sin `confirmar`/`abrir` no se instala».
- Prueba de los dos bloques: `pruebas/probar_volver_imagenes.sh`, corrida 53225238946, 15 bien y 0 MAL (`evidencia/volver-imagenes.txt`).
- **Horas:** manda la hoja para el plan (07:00 y 09:00); los límites (12:00, 16:00, 18:00, 20:00) son los de la guía. La guía está fijada y todavía habla de 10:00 a 16:00.
- Lo fijado no cambió: pase `1917a0e26d`, guiones `04eaa32b88`, instalar `f1af9547a5`.
- Se sumó el bloque antes de `abandonar` (toma el commit de `ultimo-construido` y se niega con la base ya cambiada). La prueba vigente es la corrida 53225508602: 23 bien y 0 MAL.
- La hoja pone las bajas y la consulta en `6|4` como paso A0, antes de `confirmar`; la consulta trae sola su archivo. Prueba de los bloques repetida: corrida 53225978079, 0 MAL.
