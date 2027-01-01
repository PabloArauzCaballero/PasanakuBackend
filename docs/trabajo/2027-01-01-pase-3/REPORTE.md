> **AVANCE: 8 / 8 — 100 %.** De la guía; el pase no se ejecutó ni se ensayó de punta a punta.

# Reporte — guía del tercer pase a TEST

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pase-test-3-20270101`
- Peldaño: `TESTED` por partes (bloques y guiones con dobles). Sin `VERIFIED`: nada corrió contra un servidor, real o simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diferencia `a2d579fdc6..d6810d7127`, en la guía («Qué cambia con este pase») | `git diff`, `scripts/listar_topicos.py` en las dos puntas | 667 → 669 canales; compose sin cambios |
| H1.S1.M2, M3 | La guía parte del segundo pase; se suman las consultas de dos personas y `QR_INTEROP` | `pruebas/probar_guia.sh`; `piezas . origin/dev` | `TODO BIEN`; `SEGUIR` |
| H1.S1.M4 | Copia de `prometheus.yml` con respaldo | `pruebas/probar_guia.sh` | 7 casos bien |
| H1.S1.M5 | Hoja corta sin código final; `fijar.sh` se niega sin commit nuevo | ensayo en copia descartable | `evidencia/ensayo-fijar.txt` |
| H1.S2.M1–M3 | Guion, unidad, prueba y «Paso 9» | `despliegue/host/pruebas/probar_ip_de_la_base.sh`; `shellcheck` | `TODO BIEN`; sin avisos |

## A medias
Ninguna.

## Pendiente
| Qué | Quién |
|---|---|
| Fijar el código final: `fijar.sh <commit de 40>` y subir. Regenera `MIRAR.md`, que todavía es el del segundo pase | Orquestadora |
| Ensayo con servidor simulado (Docker apagado): `cd docs/trabajo/2026-12-25-d1-pases/ensayo/servidor-simulado && bash todo.sh a2d579fdc6 <código del pase> <commit de los guiones> <carpeta de salidas>` | Quien tenga Docker |
| Instalar el guion del reinicio (Paso 9) | Con el sí de la orquestadora |

## Evidencia
`evidencia/guia.txt`, `ip-de-la-base.txt`, `piezas.txt`, `ensayo-fijar.txt`. `bash -n` de los guiones y de los bloques extraídos: sin fallas.

## No cubierto
- systemd real, Docker real, Prometheus real, SQL de las dos consultas nuevas (escrito contra el DDL, no ejecutado).
- `instalar.sh` entero (pide bash 4; la Mac tiene 3.2): solo se probó su freno nuevo, extraído.
- El simulador puede tener supuestos del segundo pase en sus datos.
- `scripts/test_listar_topicos.py` da 3 fallas con el código de esta rama (nace de la del segundo pase) y `OK` con `origin/dev`.

## Desvíos del plan
- El primer guion se escribió después del plan; el análisis fue anterior y de solo lectura.
- Se agregó un freno a `instalar.sh` (no cambiar de código con un pase a medias) y otro a `fijar.sh`.
- Se quitó el salto de avisos de Kafka, que fue de una sola vez.

## Riesgos residuales
- En `dev`, `sql/40_reglas/restricciones.sql` trae repetidos los bloques `R-GRP-16` y `R-GRP-18`. Se reaplican sin daño por su forma (`DROP IF EXISTS`, `IF NOT EXISTS`), leído y no ejecutado; el ensayo 3-B lo confirma.
- Volver atrás solo se puede restaurando la base.

## Decisiones y ambigüedades
- Día del tercer pase: sin fijar (orquestadora).
- Quiénes son las dos personas de cada operación (Accesos).
- Si entra el #1290 (orquestadora).
- Si `QR_INTEROP` está apagado y faltan las cuentas sintéticas, cómo se vuelve a activar (dueño).
