# Entregas — Lote C (inventario de microservicios, solo lectura)

> **AVANCE: 2 / 3 — 66,7 %.** H4.S1.M1 y H4.S1.M2 `HECHO`; H4.S1.M3 es `DECISION_REQUIRED` de Pablo (no es de este lote).

- Fecha: 2026-12-03 · Rama: `claude/kong-c-inventario` · Rol: `sesiones/EJECUTOR.md` · Lote: `sesiones/lote-C.md`
- Peldaño de evidencia (regla 30): **`DISCOVERED`** para todo el lote. Es un inventario de solo lectura: se leyó el repo con un
  recolector reproducible; **nada se ejecutó en runtime**. Las afirmaciones sobre comportamiento están marcadas HIPÓTESIS.
- No se tocó código. Archivos escritos: `inventario/matriz.md`, `inventario/propuesta.md`, `evidencia/H4.S1.M1.txt`,
  `evidencia/H4.S1.M1-recolector.py`, `evidencia/H4.S1.M2.txt` y este archivo. El `PLAN.md` no se editó.

## Ronda 2 — corrección del veredicto FAIL (`sesiones/veredictos/C.md`) · EJEC-C2 · 2026-12-03

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1-R1 | F4 + etiqueta del anexo: el recolector cuenta la infraestructura que emite `generar_ddl.py` (`escribir_infra_*`) y rotula cada `REFERENCIA A OTRO ESQUEMA` con su servicio | 413/413 sin diferencias; el anexo MVP atribuye cada línea a su servicio | `sh evidencia/H4.S1.M1-generar.sh` → recolector `exit=0` | HECHO — `evidencia/H4.S1.M1.txt:23-24,955`: `TOTAL 363 50 413 413` · `diferencias: ninguna` · `exit=0`; anexo MVP rotulado por servicio (`:957-1000`) |
| H4.S1.M2-R1 | F1, F2, F3 y observaciones del veredicto corregidas en `propuesta.md` y `matriz.md` | cada bloqueante con su cita nueva y su comando en `evidencia/H4.S1.M2-auditoria.txt` | `sh evidencia/H4.S1.M2-auditoria.sh` sin `FALLA` | EN CURSO |
| H4.S1.M2-R2 | Recorrido de cada afirmación HECHO de `propuesta.md` y `matriz.md` contra el código; lo no verificado se degrada a HIPÓTESIS | 0 afirmaciones HECHO sin comando | ídem (`H4.S1.M2-auditoria.txt`) | TODO |
| H4.S1.M2-R3 | Scripts de los DoD pegados como archivo (chequeo por sección, co-cambio) | el comando literal existe y reproduce | `python3 -I evidencia/H4.S1.M2-chequeo.py` `exit=0`; `python3 -I evidencia/H4.S1.M2-cocambio.py` | TODO |

## Completado

| ID | Qué se logró | Comando de verificación (DoD) | Resultado |
|---|---|---|---|
| H4.S1.M1 | Matriz contextos × servicios: tablas (por modelo, `sql/` y uso en código), 396 endpoints, 276 eventos producidos, 16 consumidores, 22 clientes HTTP y nivel de los 15 servicios, contrastada con `docs/entidades`, los CU (por tag de módulo) y la rama MVP | `python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py` | PASS del CA: 412/412 tablas del modelo (363 + 49 infra) con dueño; 413/413 de `sql/` con dueño; **1 diferencia listada** (`identidad.borrador_onboarding`, fuera del `.puml`) — por eso el script sale `exit=1`, a propósito. Ningún prefijo de ruta con dos dueños. `evidencia/H4.S1.M1.txt` |
| H4.S1.M2 | Propuesta: 9 candidatos + veredicto inverso; **1 servicio nuevo propuesto (`kyc`)**, 0 fusiones, 5 correcciones de frontera; lista corta ordenada por valor/riesgo | chequeo por sección de `inventario/propuesta.md` (script en `evidencia/H4.S1.M2.txt`) | Primera corrida `exit=1` (C7 sin evaluación 98.7 → corregido); re-corrida `exit=0`: 10/10 secciones con veredicto y 98.7; C1 con framework, nivel, contrato, eventos, dependencias, expand→contract, Kong y saga. `evidencia/H4.S1.M2.txt` |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M3 | `DECISION_REQUIRED` | Pablo aprueba (o no) la lista corta del final de `inventario/propuesta.md`. Es decisión de negocio/arquitectura: no se simula (regla 65 §1). |

## Evidencia

```text
$ python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py
...
TOTAL                   363    49      412   413
diferencias:
  SOLO EN SQL    identidad.borrador_onboarding  (sql/15_infra/borradores.sql:5)
...
operaciones OpenAPI en total: 396
prefijos de ruta con mas de un servicio dueño: ninguno
tipos de evento producidos: 276 · con al menos un consumidor en servicios/: 46
consumidos sin productor encontrado: ['aportes.periodo_recaudado', 'entregas.derecho_cedido']
exit=1  (1 = hay diferencia modelo vs sql/: identidad.borrador_onboarding, listada arriba)
```

```text
$ (chequeo DoD H4.S1.M2, re-corrida)
OK  C1 — KYC / debida diligencia → **servicio nuevo `kyc`** (PROPUESTO)  (98.7=True, veredicto=True)
... (10/10 OK)
lista corta final presente: True
exit=0
```

Índice: `evidencia/H4.S1.M1.txt` (salida completa, incluye cada endpoint y evento con `ruta:línea`, el diff contra la rama MVP,
la búsqueda de productores huérfanos y los `GRANT`), `evidencia/H4.S1.M1-recolector.py` (el recolector, solo lectura),
`evidencia/H4.S1.M2.txt` (co-cambio, CU-02 partido, eventos KYC, puerto SIN, precedente ADR-057 y el DoD).

## No cubierto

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

## Riesgos residuales

- **Entrega automática posiblemente muerta:** `entregas` espera `aportes.periodo_recaudado` y nadie lo publica (matriz §5).
- **Lecturas de esquema ajeno** en `erp`, `cumplimiento` y `publicidad` sin `GRANT`: o fallan en TEST o corren con otro rol (matriz §6).
- **Niveles ADR-037 invertidos** en el camino del cobro (`aportes` N1 → `grupos` N2).
- La propuesta C1 (`kyc`) choca con trabajo vivo del MVP en `identidad`: no ejecutar antes de su merge.

## Decisiones y ambigüedades

- AMB-C1 a AMB-C4 en `inventario/propuesta.md` (equipo de cumplimiento, nombre/prefijo `kyc`, dueño de `borrador_onboarding`,
  si los eventos huérfanos son defecto o alcance futuro). A confirmar con Pablo.
- Supuesto tomado: framework Spring Boot por defecto para todo (AMB-2 del PLAN); ningún candidato tiene razón técnica para otro.

## Procesos en background

Ninguno. El worktree temporal de la rama MVP se eliminó.
