# Entregas — Lote C (inventario de microservicios, solo lectura)

> **AVANCE: 6 / 6 — 100 %.** Ronda 2 (corrección del FAIL del revisor): H4.S1.M1, H4.S1.M2 y las 4 microtareas de corrección
> `HECHO` con su DoD re-ejecutado. H4.S1.M3 no cuenta: es la decisión de Pablo (en el PLAN, `HECHO` por él el 2026-12-02/03).
> **Listo para revisión 2; peldaño `DISCOVERED`, nada en runtime.**

- Fecha: 2026-12-03 (ronda 1 y ronda 2) · Rama: `claude/kong-c-inventario` · Rol: `sesiones/EJECUTOR.md` · Lote: `sesiones/lote-C.md`
- Peldaño de evidencia (regla 30): **`DISCOVERED`** para todo el lote. Es un inventario de solo lectura: se leyó el repo con un
  recolector reproducible; **nada se ejecutó en runtime**. Las afirmaciones sobre comportamiento están marcadas HIPÓTESIS.
- No se tocó código. Archivos escritos: `inventario/matriz.md`, `inventario/propuesta.md`, `evidencia/H4.S1.M1.txt`,
  `evidencia/H4.S1.M1-recolector.py`, `evidencia/H4.S1.M2.txt` y este archivo. El `PLAN.md` no se editó.

## Ronda 2 — corrección del veredicto FAIL (`sesiones/veredictos/C.md`) · EJEC-C2 · 2026-12-03

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1-R1 | F4 + etiqueta del anexo: el recolector cuenta la infraestructura que emite `generar_ddl.py` (`escribir_infra_*`) y rotula cada `REFERENCIA A OTRO ESQUEMA` con su servicio | 413/413 sin diferencias; el anexo MVP atribuye cada línea a su servicio | `sh evidencia/H4.S1.M1-generar.sh` → recolector `exit=0` | HECHO — `evidencia/H4.S1.M1.txt:23-24,955`: `TOTAL 363 50 413 413` · `diferencias: ninguna` · `exit=0`; anexo MVP rotulado por servicio (`:957-1000`) |
| H4.S1.M2-R1 | F1, F2, F3 y observaciones del veredicto corregidas en `propuesta.md` y `matriz.md` | cada bloqueante con su cita nueva y su comando | `python3 -I evidencia/H4.S1.M2-auditoria.py` → `fallas: 0` | HECHO — `evidencia/H4.S1.M2-auditoria.txt` (`exit=0`) |
| H4.S1.M2-R2 | Recorrido de cada afirmación HECHO de `propuesta.md` y `matriz.md` contra el código; lo no verificado se degrada a HIPÓTESIS o se corrige | toda cita `archivo:línea` resuelve y está en rango; las de contenido, con su patrón | ídem: 140 PASS, 0 FALLA, 103 citas `archivo:línea` distintas | HECHO — encontró **4 errores más** que el revisor no había listado (ver abajo) |
| H4.S1.M2-R3 | Scripts de los DoD pegados como archivo (chequeo por sección con guardas F1–F4, co-cambio) | el comando literal existe y reproduce los números de la ronda 1 | `python3 -I evidencia/H4.S1.M2-chequeo.py` → `exit=0`; `python3 -I evidencia/H4.S1.M2-cocambio.py ba21d557` → 372/356 commits, mismos Jaccard | HECHO — `evidencia/H4.S1.M2.txt` (sección "Ronda 2") |

### Qué corrigió la ronda 2

| Veredicto | Corrección | Dónde |
|---|---|---|
| **F1** | El webhook **no** está en biblioteca: vive en `servicios/aportes` (`CU100RecibirWebhookPasarela`, `VerificadorDeFirmaWebhook`, `WebhookRepositorio`; 0 archivos en `plataforma/comun-web` en HEAD, `origin/dev` y MVP). C4 re-evaluado: 98.7 (c) **se cumple en parte** (superficie pública que acredita dinero dentro de un N1); igual **no conviene**, y el motivo es la **transacción**: `CU21CobrarAporte` escribe pago y obligación bajo un `@Transactional`, y con ADR-055 E1 el webhook pasa a ser el que acredita; separarlo vuelve saga cada cobro. Coincide con `pagos` DESCARTADO | `propuesta.md` C4; `matriz.md` §3 |
| **F2** | Quitado "ya replicado". **Hallazgo de riesgo 6:** el nivel de la billetera se escribe fijo en `SIMPLIFICADA` (`AperturaDeBilleteras.java:118-126`), nadie hace `UPDATE` de la columna ni consume los eventos de diligencia (HEAD y MVP): **hoy, elevar la diligencia no cambia los topes de la billetera.** Entra como punto 7 de la lista corta y como consumidor obligatorio del diseño `kyc` | `propuesta.md` C1, hallazgo 6, lista punto 7 |
| **F3** | `disputa_pago` **en uso** (`DisputaPagoRepositorio.java:18,42`, `CU19ReembolsarPago.java:258`); el veredicto de C6 se mantiene y se refuerza | `propuesta.md` C6; `matriz.md` §3 |
| **F4** | `borrador_onboarding` **no es deriva**: infraestructura emitida por `generar_ddl.py:1295`. El recolector ahora la cuenta (413/413, `diferencias: ninguna`, `exit=0`); se mantiene la observación de PII y `TEXT` | recolector; `matriz.md` §1; hallazgo 5 |
| R-14 | Clon superficial declarado en matriz §3/§8, propuesta C1/F/No cubierto y `H4.S1.M2.txt` | — |
| Etiqueta del anexo | Cada `REFERENCIA A OTRO ESQUEMA` lleva su servicio; el anexo MVP se rotula por sección y lo genera `H4.S1.M1-generar.sh` | `H4.S1.M1.txt:957-1000` |
| Scripts no pegados | `H4.S1.M2-chequeo.py`, `H4.S1.M2-cocambio.py`, `H4.S1.M1-generar.sh` como archivos | `evidencia/` |
| Hallazgo 2 | Cita `entregas/application.yml:57-59` (consumo APAGADO, productores inexistentes) y `grupos/application.yml:115-118` (`derecho_cedido` ENCENDIDO); estado según el PLAN: defecto → MVP; alcance retirado P-17.1 | propuesta hallazgo 2; matriz §5 |
| Hallazgo 3 | `garantia.restriccion_levantada` existe (`CU27RestringirDeudor.java:146`), sin consumidor | propuesta hallazgo 3; matriz §5 |
| "9 usos" / "6 usos" | Reemplazados por conteo de archivos con su comando (4 y 3 archivos Java de `main`) | propuesta C2, C6 |
| `IdentidadPorHttp.java:27` | La llamada `/kyc` está en `:35`; `:27` configura el cliente | propuesta C1 |
| `claude/kong-b-*` "no publicada" | Retirado; hoy `git ls-remote` lista `claude/kong-b-gateway` | propuesta C1 |
| **Nuevo (R2)** | `cesion_derecho` se lee (`CesionRepositorio.java:22`): no estaba sin uso | propuesta C3; matriz §3, §5 |
| **Nuevo (R2)** | `garantia.descargo_participante` se usa (`CU25…:190,245`, `ExpedienteRepositorio.java:188`) | propuesta C5; matriz §3 |
| **Nuevo (R2)** | `organizador.sancion_organizador` y `apelacion_sancion_org` se usan (`CU93…:107,229`, `DesempenoRepositorio.java:93,138,163`) | propuesta C5; matriz §3 |
| **Nuevo (R2)** | ADR-054 D6 **ya no rige**: ADR-055 E5 (aceptada) dice que el organizador profesional no existe. La pregunta sobre `organizador` es retirarlo, no fusionarlo → punto 8 de la lista (`DECISION_REQUIRED`) | propuesta F, C5, lista |
| Decisiones de Pablo | Lista corta con columna de estado: `kyc` aprobado; `pagos` DESCARTADO; 1 y 4 aprobados; 3 transferido al MVP; mercado de turnos sin objeto (P-17.1) | propuesta encabezado y lista |

## Completado

| ID | Qué se logró | Comando de verificación (DoD) | Resultado |
|---|---|---|---|
| H4.S1.M1 | (ronda 2: recolector corregido y re-corrido, `exit=0`, 413/413) Matriz contextos × servicios: tablas (por modelo, `sql/` y uso en código), 396 endpoints, 276 eventos producidos, 16 consumidores, 22 clientes HTTP y nivel de los 15 servicios, contrastada con `docs/entidades`, los CU (por tag de módulo) y la rama MVP | `python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py` | PASS del CA: 413/413 tablas esperadas (363 de dominio + 50 de infraestructura, incluida `identidad.borrador_onboarding` que emite `generar_ddl.py`) con dueño y en `sql/`; `diferencias: ninguna`; `exit=0`. *(Ronda 1 decía 412 + 1 "deriva": era una omisión del recolector, F4.)* Ningún prefijo de ruta con dos dueños. `evidencia/H4.S1.M1.txt` |
| H4.S1.M2 | Propuesta: 9 candidatos + veredicto inverso; **1 servicio nuevo propuesto (`kyc`)**, 0 fusiones, correcciones de frontera; lista corta con el estado de las decisiones de Pablo y 2 puntos nuevos (7: nivel de diligencia; 8: `organizador` tras ADR-055 E5) | `python3 -I evidencia/H4.S1.M2-chequeo.py` (ronda 2: con guardas F1–F4) | Primera corrida `exit=1` (C7 sin evaluación 98.7 → corregido); re-corrida `exit=0`: 10/10 secciones con veredicto y 98.7; C1 con framework, nivel, contrato, eventos, dependencias, expand→contract, Kong y saga. Ronda 2: `exit=0` con las 6 guardas en `False`. `evidencia/H4.S1.M2.txt` |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M3 | `DECISION_REQUIRED` | Pablo aprueba (o no) la lista corta del final de `inventario/propuesta.md`. Es decisión de negocio/arquitectura: no se simula (regla 65 §1). |

## Evidencia

```text
$ sh docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-generar.sh   (escribe H4.S1.M1.txt)
$ python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py
...
identidad                36     4       40    40
TOTAL                   363    50      413   413
diferencias: ninguna
infra emitida por el generador fuera de modelo.INFRA_* (1): identidad.borrador_onboarding (scripts/generar_ddl.py:1295 escribir_infra_borradores)
...
operaciones OpenAPI en total: 396
tipos de evento producidos: 276 · con al menos un consumidor en servicios/: 46
consumidos sin productor encontrado: ['aportes.periodo_recaudado', 'entregas.derecho_cedido']
exit=0
```

```text
$ python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-auditoria.py
...
PASS  C4 CU21 @Transactional: servicios/aportes/.../CU21CobrarAporte.java:58-58
PASS  F2 apertura fija SIMPLIFICADA: servicios/nucleo-financiero/.../AperturaDeBilleteras.java:118-126
PASS  F3 disputa_pago INSERT: servicios/aportes/.../DisputaPagoRepositorio.java:42-42
PASS  F1 'webhook' en plataforma/comun-web (HEAD|origin/dev|MVP) → 0 líneas
PASS  F2 UPDATE de nivel_debida_diligencia (HEAD|MVP) → 0 líneas
PASS  F2 consumidor de eventos de diligencia fuera de cumplimiento (HEAD|MVP) → 0 líneas
citas archivo:línea distintas revisadas: 103
fallas: 0
exit=0
```

```text
$ python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-chequeo.py
OK    C1 … OK    F — Veredicto inverso: fusiones → **ninguna**   (10/10)
guardas ronda 2 (deben ser False): F1 False · F2 False · F3 False · C3/C5 False · F4 False · usos False
exit=0
$ python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-cocambio.py ba21d557
ref: ba21d557 (ba21d557c) · clon superficial: true
commits con código main de servicios: 372 · más viejo contado: 2026-09-23 · más nuevo: 2026-11-30
  erp+publicidad: juntos=6 jaccard=0.40 … (sin excluir) · erp+publicidad: juntos=2 jaccard=0.20 (excluyendo barridos)
```

Índice: `evidencia/H4.S1.M1.txt` (salida completa + anexo MVP rotulado + productores huérfanos + `GRANT`),
`evidencia/H4.S1.M1-recolector.py`, `evidencia/H4.S1.M1-generar.sh`, `evidencia/H4.S1.M2.txt` (co-cambio, CU-02, eventos KYC,
puerto SIN, ADR-057, DoD de ronda 1 y ronda 2), `evidencia/H4.S1.M2-auditoria.py` + `.txt`, `evidencia/H4.S1.M2-chequeo.py`,
`evidencia/H4.S1.M2-cocambio.py`.

## No cubierto

- **Clon superficial**: co-cambio truncado (372 commits del 2026-09-23 al 2026-11-30); el veredicto F se apoya en eso.
- Hallazgo 6 (nivel de diligencia) solo estático: no se ejecutó CU-02 para observar el tope antes y después.
- La auditoría verifica que cada cita exista, esté en rango y, en 140 casos, que contenga el patrón; no relee cada fila de
  la matriz §2 (conteos del recolector) ni las 396 operaciones una a una.

- Nada en runtime: cadenas sincrónicas reales, la falla `42501` supuesta en las lecturas de esquema ajeno y el efecto de los
  eventos huérfanos son HIPÓTESIS.
- Eventos armados en tiempo de ejecución (salvo `indicador_calculado`) no los ve el recolector.
- Cruce endpoint ↔ CU uno a uno: no se hizo (`scripts/inventario_endpoints.py` escribe fuera del lote).
- Clientes HTTP que no siguen el sufijo `*PorHttp*`.
- Despliegues conjuntos (98.7 "siempre se despliegan juntos"): no hay historial de despliegues en el repo; se midió co-cambio de commits.

## Desvíos del plan

- `sesiones/lote-C.md` dice crear la rama desde `origin/dev`; el encargo de esta sesión dice desde
  `origin/pablo/plataforma/kong-capturas-microservicios`. Se siguió el encargo (es la rama que tiene el `PLAN.md` y los lotes).
- Al cambiar de rama, `gradlew.bat` aparecía modificado solo por fin de línea (`git diff --ignore-cr-at-eol` vacío); se descartó
  ese cambio de CRLF para poder cambiar de rama. No había contenido.
- Se escribió un recolector (`evidencia/H4.S1.M1-recolector.py`) en vez de inventariar a mano, para que el conteo sea
  reproducible. Vive en `evidencia/H4.*`, dentro del lote.
- La rama MVP se inspeccionó con un `git worktree` temporal en el scratchpad (eliminado al cerrar).
- Ronda 2: el checkout principal tenía otra vez `gradlew.bat` modificado solo por CRLF; **no se descartó** (el clasificador
  de la sesión rechazó el checkout forzado). Se trabajó en un `git worktree` aparte (`/home/user/wt-c`) para la rama. El
  `git stash` que se intentó antes guardó un `stash@{0}` "crlf-noise" con ese cambio de fin de línea, sin contenido.
- Ronda 2: el encargo nombraba un `H4.S1.M2-auditoria.sh`; se escribió en Python (`.py`) por robustez del parseo.

## Riesgos residuales

- **Nivel de debida diligencia que no llega a la billetera (hallazgo 6, nuevo):** los topes se aplican siempre como
  `SIMPLIFICADA`. Riesgo de cumplimiento. Pendiente de decisión (punto 7).
- **`organizador` tras ADR-055 E5:** servicio N2 con 25 operaciones cuyo dominio la ADR retira (punto 8).
- `aportes.periodo_recaudado` sin productor: el repo ya apaga el consumo (`entregas/application.yml:57-59`); el MVP lo corrige.
- **Lecturas de esquema ajeno** en `erp`, `cumplimiento` y `publicidad` sin `GRANT`: o fallan en TEST o corren con otro rol (matriz §6).
- **Niveles ADR-037 invertidos** en el camino del cobro (`aportes` N1 → `grupos` N2).
- La propuesta C1 (`kyc`) choca con trabajo vivo del MVP en `identidad` (82 archivos en su diff): no ejecutar antes de su merge.
- `identidad.borrador_onboarding`: no es deriva (F4), pero guarda PII del alta y un `monto_mensual_estimado TEXT`: observación
  para el dueño de `identidad`.

## Decisiones y ambigüedades

- AMB-C1 a AMB-C3 en `inventario/propuesta.md` (equipo de cumplimiento, nombre/prefijo `kyc`, dueño de `borrador_onboarding`);
  AMB-C4 **resuelta** por el PLAN (defecto / alcance retirado). Nuevas: **AMB-C5** (el arreglo del nivel de diligencia, ¿propio
  o dentro de `kyc`?) y **AMB-C6** (¿se retira `organizador` por ADR-055 E5?). A confirmar con Pablo.
- Supuesto tomado: framework Spring Boot por defecto para todo (AMB-2 del PLAN); ningún candidato tiene razón técnica para otro.

## Procesos en background

Ninguno. Los worktrees temporales de la rama MVP (ronda 1 y los de `H4.S1.M1-generar.sh`) se eliminaron; queda el worktree
de trabajo `/home/user/wt-c` de la rama `claude/kong-c-inventario`, sin procesos.
