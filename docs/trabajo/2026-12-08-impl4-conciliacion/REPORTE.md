> **AVANCE: 11 / 12 — 91,7 %.** (H3.S1.M1, abrir el PR, se cierra con su número; ver el final de este archivo.) Solo se tocó `docs/trabajo/**`: ningún código de producto.

# Reporte — Conciliar las filas BLOQUEADO que destrabó Pablo y cerrar planes chicos

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl4-conciliacion-20261208` (desde `origin/dev`; `git merge origin/dev` → «Already up to date»)
- Peldaño de evidencia alcanzado: **`TESTED`** para lo que se re-corrió (tests web y unitarios de cinco servicios y el test del generador de permisos); **`WRITTEN`** para el resto, que es actualización documental. Nada llegó a `VERIFIED`: no se levantó ningún servicio.
- Fuente de las decisiones: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`. Evidencia de implementación citada: `2026-12-08-impl3-decisiones-rls` (#791, en `dev`), `2026-12-08-impl3-decisiones-producto` (#790, en `dev`) y `2026-12-08-impl3-decisiones-backoffice` (#792, **abierto**, no está en `dev`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Re-corridos hoy los tests citados por impl3 que no necesitan Docker, sobre un esquema de `dev` aplicado en una base descartable | `./gradlew :servicios:cumplimiento:webTest --tests '*AmbitoDeLaPersonaWebTest*' :servicios:garantia:webTest --tests '*IncumplimientosControllerWebTest*' :servicios:transparencia:webTest --tests '*AgregadosWebTest*' :servicios:tarifas:test --tests '*ConversionConTipoDeCambioOficialTest*' :servicios:entregas:webTest --tests '*SubastaYMercadoFueraDelContratoWebTest*'` | BUILD SUCCESSFUL; 8, 19, 3, 11 y 9 tests, 0 fallos, 0 omitidos ([conteos](./evidencia/conteos-tests.txt), [salida](./evidencia/gradle-web-unit.txt)); `python3 scripts/test_generar_permisos.py` → `OK · 1 BORRABLES, 5 NO_BORRABLES, 63 APPEND_ONLY verificadas`, exit 0 ([D8](./evidencia/d8-test-generar-permisos.txt)); `psql -f sql/aplicar.sql` exit 0 ([esquema](./evidencia/aplicar-esquema.txt)) |
| H1.S1.M2 | campania H6.S4.M1 (D1): BLOQUEADO → HECHO | `python3 .claude/hooks/plan_status.py --path …/2026-10-03-campania-cu-principales/PLAN.md` | 83 → 84 de 117 ([antes/después](./evidencia/plan-status-antes-despues.txt)) |
| H1.S1.M3 | campania H3.S6.M1 (alias resuelto, sigue B28) y H5.S5.M1 (D2 cierra B17; B18 y B19 siguen) → A MEDIAS con las cuatro respuestas | idem | sin BLOQUEADO en esas filas |
| H1.S1.M4 | D16: H3.S15.M2, H3.S15.M3, H6.S9.M1, H7.S3.M1 y H5.S3.M1 → DESCARTADO por la decisión, cada una con la ruta que la reemplaza; H5.S3.M3 reescrita para citar el cierre de H6.S4.M1 | idem | ver ambigüedad 1 |
| H1.S1.M5 | ejec2 H2.S1.M10 (D3) → HECHO; ejec6 H3.M2 (D8) y H6.S4.M4 (D4) → HECHO | `plan_status.py --path` | ejec2 30 → 31 de 32; ejec6 37 → 38 de 38 |
| H1.S2.M1 | arenas H2.S2.M1 (D10) → HECHO | idem | 25 → 26 de 36 |
| H1.S2.M2 | atlas H5.S1.M1 (D11) → DESCARTADO por la decisión | idem | sin BLOQUEADO |
| H1.S2.M3 | carril A H7.S4.M1 y H7.S5.M1 (D7, D9) y acceso por correo H5.S1.M1 (D6) → A MEDIAS apuntando a #792 | idem | sin BLOQUEADO en esas filas |
| H2.S1.M1 | endurecimiento-integral: H3.S1.M4 (antes BLOQUEADO sin texto), H12.S1.M2, H12.S1.M4 y H14.S1.M1 con las cuatro respuestas | idem | 97 / 118, sin cambio de avance |
| H2.S1.M2 | Revisión de alta-atlas, tableros-por-rol y backoffice-correccion-y-atlas | lectura del plan + `plan_status.py` | todas siguen A MEDIAS: exigen TEST, teléfono o Mac de Pablo (ver «A medias») |
| H2.S1.M3 | catálogo de metadata y escáner sin filas abiertas; kong H1.S3.M5 cita D20; impl-backoffice-viejos M2/M3 apuntan a #788; impl2-sueltos H1.S2.M3 ya estaba completa | idem | ver «A medias» |

## A medias
Las filas de origen no cerradas **no se reportan como hechas**. Cada una, con las cuatro respuestas (el detalle literal está en su fila):

### D6/D7/D9 — carril A H7.S4.M1 y H7.S5.M1, acceso por correo H5.S1.M1
- Qué anda: #792 los implementa con tests en verde según su propio reporte (13/13 microtareas de su plan; no se miró su CI; escalamiento a 48 h con mutación roja, rastro de lectura desde el servidor, 20 roles de Atlas sembrados).
- Qué no anda: **#792 está abierto**: nada de eso está en `dev`, así que no se cerró ninguna de las tres filas con una evidencia que esta rama no contiene. Además los 8 roles nuevos de Atlas no tienen permisos (no hay tabla de equivalencia Atlas → Pasanaku; no se infirió, regla 97.5.2).
- Qué falta exactamente: que #792 entre a `dev`; entonces estas tres filas pasan a HECHO citando su evidencia (H5.S1.M1 solo cuando exista el reparto de permisos).
- Dónde quedó: filas en A MEDIAS en esta rama, sin código.

### D2 (parte B18/B19) — campania H5.S5.M1 · D1 (parte B28) — campania H3.S6.M1
- Qué anda: B17 (billetera ajena) y la resolución del alias, por D2 y D1.
- Qué no anda: B18 (`SOLICITUD_INGRESO_VER` no existe en el catálogo) y B28 (500 del libro por los triggers de UIF): ninguna decisión de Pablo los cubre.
- Qué falta: decisión de negocio sobre el permiso `SOLICITUD_INGRESO_VER` y su rol, y sobre B28.
- Dónde quedó: filas en A MEDIAS.

### Tarea 2 — filas que exigen TEST real, teléfono, Flutter o la Mac de Pablo
- 2026-10-08 endurecimiento: H3.S1.M4 (cableado de los tres clientes contra el dominio), H12.S1.M2 y H12.S1.M4 (capturas con cifras reconciliadas; WCAG con lector de pantalla), H14.S1.M1/M4/M5 (ciclo F01–F21, capturas del mismo commit, instalación limpia), H17.S9.M4–M7 (Flutter y capturas a 360 px) y H17.S7.M3 (clave SSH de TEST, con su simulación en tres niveles); H15–H16 no se tocaron (son de Pablo).
- 2026-10-11 alta-atlas (13 filas), 2026-10-16 tableros-por-rol (6) y 2026-10-24 backoffice-correccion-y-atlas (5): teléfono real, perfilado en Android, TEST con credencial del operador, stack con Kafka. Varias las reescribe #788 (abierto), por lo que no se editaron aquí para no pisarlo.
- 2026-12-08 impl-backoffice-viejos M2 (textos de vacío de ~49 pantallas) y M3 (`POST` de sesionar el comité): ambas están en #788 (abierto).
- 2026-12-02 kong H1.S3.M5: D20, la ejecuta Pablo (ticket a GitHub Support y reclonado de 4 máquinas); H6.S1.M10: sin causa demostrada del intermitente.
- 2026-12-08 impl2-sueltos H1.S2.M3: falta `flutter build apk --release` (no hay Flutter).
- Qué falta en todas: la corrida contra TEST o el dispositivo; no se puede hacer desde esta sesión. Dónde quedó: sin cambios de código; rama que solo toca `docs/`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 | EN PROCESO → HECHO al abrir el PR | número del PR en este archivo |

## Evidencia
Índice de `evidencia/`: `aplicar-esquema.txt`, `conteos-tests.txt`, `gradle-web-unit.txt`, `d8-test-generar-permisos.txt`, `gates.txt` (los cuatro candados con `--self-test` en 11, 14, 11 y 31 PASS), `plan-status-antes-despues.txt`, `intento-gradle-webtest.txt` (primer intento, falló por la base de jOOQ ausente: `ENVIRONMENT`, resuelto levantando PostgreSQL 16 en el puerto 5433).

```text
BUILD SUCCESSFUL in 1m 12s · 61 actionable tasks
AmbitoDeLaPersonaWebTest tests=8 · SubastaYMercadoFueraDelContratoWebTest tests=19 · AgregadosWebTest tests=9
ConversionConTipoDeCambioOficialTest tests=11 · IncumplimientosControllerWebTest (H13.S1.M6) tests=3  → failures=0 errors=0 skipped=0
OK · 1 BORRABLES, 5 NO_BORRABLES, 63 APPEND_ONLY verificadas
```

## No cubierto
- **Los tests de integración de impl3 no se re-corrieron** (`AliasDeTransferenciaRepositorioTest`, `CU03RecursoAjenoRolRealTest`, `CU13BilleteraAjenaTest`, `AgregadosRepositorioTest`, los de D3): Testcontainers necesita imágenes de Docker y el registro respondió `429 Too Many Requests` al bajar `postgres:16` (`ENVIRONMENT`, no un fallo del producto). Las filas de D1, D2, D3, D4 y D10 se cierran citando la evidencia de impl3 y el CI de #790/#791 y lo dicen en su texto; **no** son `VERIFIED`.
- D12, D13 y D14: no tenían una fila de origen en los planes asignados (viven en `tanda2-*` y `plan-correcciones`, fuera de alcance); solo se re-corrieron sus tests web como control.
- Ningún camino de punta a punta por HTTP, ninguna prueba visual ni de accesibilidad: no hubo cambio de interfaz.
- No se leyó cada fila de los planes largos más allá de las abiertas.

## Desvíos del plan
- Se trabajó en un `git worktree` (`/home/user/impl4`): el checkout principal tenía `gradlew.bat` modificado y el clasificador de permisos denegó descartarlo. El cambio sigue ahí, intacto.
- Se levantó un PostgreSQL 16 desechable (clúster `scr`, puerto 5433) para que jOOQ genere las clases y para aplicar el esquema; no es parte del repo y se baja al terminar.
- El plan decía que las filas de #792 se cerraban «citando impl3»; como #792 sigue abierto, se dejaron A MEDIAS (decisión de honestidad, ver «A medias»).

## Riesgos residuales
- Las filas cerradas por D1–D4 dependen de CI de #790/#791 que esta sesión no pudo reproducir; si alguien las contrasta, que corra los `integrationTest` citados donde haya Docker.
- #788, #792 y #793 tocan los mismos `PLAN.md`: habrá conflictos de texto al fusionar. Se resuelven conservando la versión más reciente de cada fila.
- `plan_status.py` clasifica por la primera palabra de estado que aparece en la celda, en el orden TODO, EN CURSO, HECHO…: un texto de A MEDIAS que contenga «hecho» se cuenta como HECHO. Se cuidó en las filas editadas; la fila H9.S1.M4 de carril A, preexistente, se cuenta como TODO por el mismo motivo (no se tocó: la reescribe #788).

## Decisiones y ambigüedades
1. **D16 dice «5 filas superadas» y la campaña tiene 19 DESCARTADO con «confirmar con Pablo».** Supuesto: las cinco cuya ruta de reemplazo es un plan completo y existente (cuatro de la app → `ejec3-movil-ciclo`, y H5.S3.M1 → `ejec5-punta-a-punta`/`ejec6`). Las otras 14 conservan su «confirmar con Pablo». A confirmar con Pablo cuáles eran las cinco.
2. **D6, D7, D9 vs #792 abierto**: supuesto: no se cierra una fila con evidencia que no está en `dev`. A confirmar cuando #792 se fusione.
3. **D11**: la fila de voz queda DESCARTADO («no por ahora»); si Pablo la retoma se reabre con un plan nuevo.
