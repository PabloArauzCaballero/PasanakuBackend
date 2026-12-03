> **AVANCE: 4 / 10 — 40,0 %.** Merge `--no-ff` de nice-mayer hecho y empujado (8f19fdfa9, sin force); 7 conflictos resueltos; merge inverso limpio. Regresión, CI local y front EN CURSO.

# Reporte — EJEC-11 relevo f · merge de nice-mayer en ejec11

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec11-orden-por-calificacion` · Base mezclada: `origin/claude/nice-mayer-29szbv` @ `d89dcaed1`
- Peldaño: `WRITTEN` (código), `RUNS` esquema (×2 rc 0). Se actualiza al cerrar.

## Archivos resueltos

| Archivo | Resolución |
|---|---|
| `docs/Seguridad.md`, `planes/00`, `planes/05`, `planes/06` | Cifras: **116 CU · 57 ADR** (ejec11 suma CU-137/ADR-059) y **203 restricciones** (194 base +1 ejec11 +8 nice-mayer). Confirmado por `verificar_boveda.py`: «cifras vigentes: 116 casos de uso · 363 tablas · 341 entidades · 203 restricciones · 57 ADR · TODO OK». |
| `scripts/metadata_enriquecida.json` (generado) | No se editó: se tomó cualquier lado y se regeneró con `python3 scripts/generar_semillas.py` (→ `inyectar_metadata.generar()`): `columnas_explicadas` **3965** (base 3960, ejec11 −1 = 3959, nice-mayer +6 = 3966 → 3960−1+6). El resto de lo que escribe el generador (sql/60_semillas, guiones de ensayo) salió idéntico (sin diff). |
| `servicios/grupos/.../aplicacion/CU69IniciarGrupo.java` | ver abajo |
| `servicios/transparencia/.../infraestructura/ReputacionRepositorio.java` | ver abajo |

### `CU69IniciarGrupo.java`, línea por línea (dentro de `iniciarEnTransaccion`)

| Línea(s) | Qué quedó | De qué lado |
|---|---|---|
| 1–150 (firma, constructor con `TransactionTemplate`/`CalificacionesParaOrden`/`CU137AsignarOrdenPorCalificacion`, `iniciar` sin `@Transactional`, `aCalificar`, `iniciarEnTransaccion`) | sin cambios del merge | ejec11 (CU-137, R11-02, R11H9-*) — nice-mayer no tocó esas líneas |
| 187–188 `calendario.generar(dsl, grupoId, reloj.hoy())` + comentario R8-06 | fecha de Bolivia para el calendario | nice-mayer (EJEC-8 R8-06), entró sin conflicto |
| 189–191 comentario B-15/R8-01 | texto de nice-mayer (menciona `grupos.periodo_abierto`) | nice-mayer |
| 192–199 `calendario.abrirElPrimero(dsl, grupoId).ifPresent(periodo -> PublicacionDePeriodoAbierto.emitir(dsl, outbox, periodo, ahora, correlationId))` | el periodo 1 abre y publica `grupos.periodo_abierto` por outbox en la misma transacción | nice-mayer (R8-01) — reemplaza la llamada sin evento de ejec11 |
| 200 `EventoDeInicio.emitir(dsl, outbox, grupoId, g, ocupados, ahora, ctx)` | `grupos.grupo_iniciado` | ejec11 (extrajo `emitirInicio` a `EventoDeInicio`; nice-mayer llamaba `emitirInicio`, que en ejec11 ya no existe y cuyo cuerpo nice-mayer no modificó) |
| 201–209 `orden.asignar(dsl, grupoId, calificadas, ahora, correlationId, usuarioId)` | orden de cobro por calificación con su foto; si falla (AP-CU137-01) revierte todo, **incluido el `periodo_abierto`** | ejec11 (CU-137/ADR-059) |
| 210 `return new Iniciado(...)` | igual en ambos | común |

Orden elegido: periodo_abierto → grupo_iniciado → orden. El payload de `periodo_abierto` (`CalendarioDeAportesRepositorio.deLosCupos`) lee cupos OCUPADO por `numero`, no `grupos.turno`, así que no depende de que el orden ya esté asignado; todo va en una transacción.

### `ReputacionRepositorio.java`, línea por línea

| Línea(s) | Qué quedó | De qué lado |
|---|---|---|
| 166–189 javadoc + `puntajeDe(...).and(vigente_hasta IS NULL)` | solo el puntaje vigente | nice-mayer (R9-01/R9-05), entró sin conflicto |
| 191–202 `componentesDe(dsl, puntajeId)` | componentes de UN puntaje, ordenados por código | ejec11 (ADR-059, lo usa `ConsultarCalificacionesParaOrden`) |
| 204–223 `cerrarVigencia(dsl, usuarioId, ahora)` | cierra la vigencia (UPDATE con `vigente_hasta IS NULL` en la escritura), no borra | nice-mayer — reemplaza `borrarPuntaje` (ejec11 no lo usaba en código propio; el único llamador, CU-71, ya llama a `cerrarVigencia` en nice-mayer) |
| 302 `record Componente` | | ejec11 |

Interacción comprobada: `ConsultarCalificacionesParaOrden` (ejec11) lee el puntaje por `ConsultarPuntaje.puntajeVisible → puntajeDe` (ya filtrado por vigente) y los factores con `componentesDe(p.id())` (del puntaje vigente), así que tras un recálculo de CU-71 no mezcla componentes del histórico.

### Tests agregados (ambos lados)
- `servicios/grupos/src/test/java/bo/aportaya/grupos/CU69InicioConPeriodoYOrdenTest.java`: (correcto) un inicio deja 1 `grupos.periodo_abierto` del periodo 1 ABIERTO **y** el orden REPUTACION con 4 fotos **y** 1 `grupos.grupo_iniciado`; (inválido) transparencia caída → AP-CU137-01 y **no** queda `periodo_abierto` ni periodos.
- `CalificacionesParaOrdenRepositorioTest.trasRecalculoElVigenteConSusComponentes`: puntaje 300 → `cerrarVigencia` (=1) → puntaje 640; la calificación para orden entrega 640 con factores que suman 640, y quedan 2 filas (historia).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | docs/planes/JSON resueltos | `python3 scripts/verificar_boveda.py` · `python3 scripts/generar_semillas.py` | TODO OK · sin diff residual |
| H1.S3.M4 (parcial: aplicar) | esquema ×2 | `psql -f sql/aplicar.sql` ×2 | rc 0 ×2 · `evidencia/esquema-x2.txt` |
| H1.S3.M5 (merge-tree) | nice-mayer ← ejec11 limpio | `git merge-tree --write-tree --name-only origin/claude/nice-mayer-29szbv HEAD` | rc 0, sin archivos en conflicto; nice-mayer es ancestro de HEAD |

## A medias
Ninguna todavía (se completa al cerrar).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2/M3, H1.S2.*, H1.S3.M1 | EN CURSO | regresión gradle corriendo |
| H1.S3.M2 ci_pasos, H1.S3.M3 yarn test:front, deriva | TODO | serie tras la regresión |

## Evidencia
`evidencia/esquema-x2.txt` (más al cierre).

## No cubierto
Stack entre servicios (grupos→transparencia real por HTTP, broker); `transparencia` es doble en las pruebas de grupos.

## Desvíos del plan
- `git pull --rebase` antes del primer push intentó linealizar el merge (reaplicar commits de nice-mayer); se abortó con `git rebase --abort` sin cambios (origin no había avanzado) y el push salió sin force. Desde ahí: `git fetch` + comprobar que origin es ancestro de HEAD en vez de `pull --rebase` sobre un commit de merge.
- `gradlew.bat` aparecía modificado por renormalización CRLF en el checkout; se descartó (no es cambio real) para poder cambiar de rama.

## Riesgos residuales
Ninguno nuevo identificado hasta ahora.

## Decisiones y ambigüedades
- Cifra 203 de restricciones: no elegida, calculada por `verificar_boveda.py`.
