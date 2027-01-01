> **AVANCE: 12 / 12 — 100 %.** Guía ensayada en un servidor simulado; el pase no se ejecutó en TEST.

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
| H2 | Ensayo simulado sin `MAL`; en `preparar`, solo los cuatro `PARAR` del simulador (ver `LEER.md`) | corrida [53119508997](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53119508997) | 138 `bien`, 0 `MAL`; cortes repetidos x4: 32 y 0 |
| H1.S2.M1–M3 | Guion, unidad, prueba y «Paso 9» | `despliegue/host/pruebas/probar_ip_de_la_base.sh`; `shellcheck` | `TODO BIEN`; sin avisos |

## A medias
Ninguna.

## Pendiente
| Qué | Quién |
|---|---|
| Fijar el código final: `fijar.sh <commit de 40>` y subir. Regenera `MIRAR.md`, que todavía es el del segundo pase | Orquestadora |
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
| Dos `MAL` de «solo falta el CI» | Simulador: preguntaba al GitHub real | `armar.sh` |
| Error suelto en la primera instalación | `instalar.sh` | Orden de las redirecciones |

Referencia: la batería del segundo pase (corrida 53108383515) ya daba las de «Qué cargar» y los cortes sin efecto.

## No cubierto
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
- El paso 4-B solo importa si la base de TEST no tiene `init: true`; no se pudo mirar (sin acceso al servidor).

## Decisiones y ambigüedades
- Al 2027-01-01, `d6810d712` ya tiene una corrida completa de CI en verde (53106603341).
- Día del tercer pase: sin fijar (orquestadora).
- Quiénes son las dos personas de cada operación (Accesos).
- Si entra el #1290 (orquestadora).
- Si `QR_INTEROP` está apagado y faltan las cuentas sintéticas, cómo se vuelve a activar (dueño).
