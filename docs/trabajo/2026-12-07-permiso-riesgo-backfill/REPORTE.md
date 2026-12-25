> **AVANCE: 6 / 6 — 100,0 %.** (microtareas H1.S1.M1-M4 y H2.S1.M1-M2)

# Reporte — Backfill de permiso.nivel_riesgo + asercion CORS de humo-kong

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/permiso-riesgo-backfill`
- Peldaño de evidencia alcanzado: **TESTED / VERIFIED sobre Postgres 16 efimero con el esquema real** (comportamiento de la semilla observado con datos persistidos). **No se verifico en la base de TEST ni `GET /api/v1/permisos` real** (sin acceso): para ese camino el peldaño es WRITTEN. No se declara "cerrado" (regla 30): falta aplicar en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Generador `scripts/generar_semillas.py`: clave opcional `completar` {si_nulo, columnas} → `DO UPDATE SET … WHERE tabla.si_nulo IS NULL`; bloques sin la clave generan SQL identico | `python3 scripts/generar_semillas.py` | exit 0, sin diff en otros SQL (evidencia/H1.S1.M4-gates.txt) |
| H1.S1.M2 | JSON `infra/seeders/minimos/10-roles-y-permisos.json` (bloque permiso) + SQL regenerado | `git diff origin/dev -- sql/60_semillas/10-roles-y-permisos.sql` | `ON CONFLICT (codigo) DO UPDATE SET nivel_riesgo = EXCLUDED.nivel_riesgo, exige_motivo = EXCLUDED.exige_motivo WHERE permiso.nivel_riesgo IS NULL` |
| H1.S1.M3 | Simulacion de TEST en Postgres 16: 41 filas NULL → 0 NULL tras 1a corrida; 2a corrida 0 filas cambiadas (xmin identico); fila completa distinta (PORTAL_SOCIO BAJO/true vs catalogo MEDIO/false) intacta | `psql` (ver evidencia) | PASS: evidencia/H1.S1.M3-parte1.txt y parte2.txt |
| H1.S1.M4 | Gates: `generar_ddl.py`, `generar_semillas.py`, `generar_gateway.py` sin diff adicional; `verificar_boveda.py` TODO OK; `verificaciones.sql` y `prueba_humo.sql` exit 0, 0 FALLA | ver evidencia | PASS: evidencia/H1.S1.M4-*.txt |
| H2.S1.M1 | `scripts/generar_gateway.py` (la coleccion es generada): ACAO usa `pm.variables.get('origen_permitido')`; la guarda de `token` pasa de `environment||collectionVariables` a `pm.variables.get('token')` (mismo patron de scope, resolucion superset) | `python3 scripts/generar_gateway.py; python3 -m json.tool …` | json-ok; 6 lineas cambiadas |
| H2.S1.M2 | newman 6 contra un eco local con `--env-var origen_permitido=https://backoffice.ejemplo.test`: coleccion nueva `✓ ACAO = origen`; coleccion de dev falla esa asercion (70 → 69 aserciones fallidas) | `newman run …` | PASS: evidencia/H2.S1.M2-newman.txt |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Aplicar en TEST y comprobar `GET /api/v1/permisos` 200 | TODO (fuera de mi acceso) | Que quien despliega corra `sembrar.sql` en TEST (idempotente) y repita la llamada con el token de ADMIN_PLATAFORMA |

## Evidencia
Carpeta `evidencia/`: `H1.S1.M3-parte1.txt` (esquema real, simulacion TEST, 1a corrida), `H1.S1.M3-parte2.txt` (2a corrida, conteos, huerfanos, nivel limite), `H1.S1.M4-gates.txt`, `H1.S1.M4-verificaciones.txt`, `H2.S1.M2-newman.txt`. Extracto clave:
```text
## 2. estado previo      41 | 81      (nulos | total)
## 3. 1a corrida         0 | 81
## 4. 2a corrida         xmin antes == despues → 0 filas cambiadas
## 5.                    81 total | 0 nulos | 0 duplicados | 0 huerfanos rol_permiso
## 6.                    PORTAL_SOCIO | BAJO | t   (no se piso)
```
Nota: en la parte1 aparece un `ERROR: relation "rol" does not exist` por haber ejecutado el archivo suelto sin `search_path`; fue un descuido mio de la prueba, no del cambio. La semilla se aplico bien via `sembrar.sql` (exit 0).

## No cubierto
- Base de TEST real y el endpoint `/api/v1/permisos` (el 500 AP-INT-01 no se reprodujo aqui; la causa se acoto por inspeccion del SQL y la simulacion, no por el stack de identidad).
- Las 41 filas simuladas son una eleccion mia (las 5 citadas + las primeras por codigo): no son las 41 reales de TEST; el comportamiento es independiente de cual sea el subconjunto.
- Newman corrio contra un eco local, no contra Kong; las demas aserciones fallan ahi por diseño del eco, no por el cambio.
- Aplicacion real de `expandir_columnas()` (se simulo su efecto: columna nullable). No se ejecuto el stack completo.
- Un permiso cuyo catalogo cambie de nivel despues de completado NO se actualiza (decision del pedido: solo completar lo que falta).

## Desvíos del plan
- Se trabajo en un `git worktree` en lugar de cambiar de rama en el arbol principal: este tiene un cambio ajeno sin commitear (`gradlew.bat`, solo fin de linea) y descartarlo fue denegado; no se toco.
- Se ajusto tambien la guarda `token` de dos items de la coleccion (mismo patron `environment||collectionVariables`), como pedia el encargo.

## Riesgos residuales
- **Hallazgo (no corregido, fuera de alcance):** `expandir_columnas()` (despliegue/aplicar-esquema.sh) agrega columnas sin NOT NULL cuando no tienen DEFAULT, y los 65 bloques de catalogo minimo con `ON CONFLICT … DO NOTHING` (p. ej. `rol_permiso`, `politica_token`, `parametro_financiero`, `proveedor_pago`, …; lista en el comando de inventario) nunca rellenan una columna agregada despues. No verifique cuales tablas tienen hoy filas NULL: conviene una consulta en TEST sobre columnas NOT NULL del DDL que sean nullable en la base. Cada caso puede resolverse con `completar` en su JSON.
- Mientras no se aplique en TEST, `/api/v1/permisos` sigue en 500.

## Decisiones y ambigüedades
- Guarda `nivel_riesgo IS NULL` (no `exige_motivo`, que es NOT NULL DEFAULT false y no distingue "falta" de "false"). Confirmar con quien opera TEST si hay filas con `nivel_riesgo` completo pero `exige_motivo` desactualizado: este cambio no las toca.
- Valores salen exclusivamente del JSON del catalogo; no se invento ninguno.
