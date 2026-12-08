# Reporte — Implementación de lo abierto de tanda2

> **AVANCE: 2 / 5 — 40,0 %** de este plan (M1 y M2 HECHO; M3 BLOQUEADO por decisión; M4 y M5 A MEDIAS). Sobre los planes tanda2: L1 14→15/20; L3L5, L4L6, L2 sin cambio de conteo; ejec15 29→33/33 (corrección del parser, no de código).

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl-tanda2-20261208` (desde `origin/dev` `be48b6ed7`)
- Peldaño de evidencia: **`TESTED`** para el DDL (PG16 local, `aplicar.sql` + semillas + dev, inserts negativos). Sin `VERIFIED`: ningún servicio Java ejercitado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | ejec15 cuenta 33/33 | `python3 .claude/hooks/plan_status.py --root .` | PASS: «33/33 (100.0%)» |
| H1.S1.M2 | `CanalPago` = QR_INTEROPERABLE, BILLETERA_MOVIL; INSERT con FONDO_GARANTIA/EFECTIVO_AL_ORGANIZADOR/TARJETA → `violates check constraint "ck_pago_canal"` | `psql` (ver evidencia de L1) | PASS (`../2026-11-21-tanda2-l1/evidencia/H2.S1.M4-canales-solo-qr-y-billetera.txt`) |

## A medias
### H1.S1.M4 — CHECK >= 0 en importes de grupos (L3L5 H1.S1.M6)
- Qué anda: 8 columnas con `CHECK >= 0` en el modelo y el DDL; UPDATE a -1 falla en las 3 tablas con filas dev.
- Qué no anda: 5 tablas sin fila dev (solo definición verificada); sin columna `moneda` en 6 tablas; `liquidacion_calculada` sin CHECK.
- Qué falta exactamente: `moneda CHAR(3)` en esas tablas con migración e INSERT de `servicios/grupos`; decidir signo de `liquidacion_calculada`; suite de `grupos` con Testcontainers.
- Dónde quedó: rama indicada; DDL aplica; Java sin tocar.

### H1.S1.M5 — Resto de los TODO
- Qué anda: nada nuevo.
- Qué no anda: L3L5 H1.S1.M5/M7, H1.S2.M1/M6/M7/M9–M11, H2.S1.M1/M2, H3.S1.M4; L4L6 H1.S3.M2/M4/M5/M6/M8/M9, H1.S4.M4, H2.S1.M1–M3/M13; L2 H1.S2.M6/M8, M7; L1 H1.S1.M3/M5/M13, L3L5 H1.S1.M4, H3.S1.M3.
- Qué falta exactamente: sus filas dicen «no declarado en el plan original» en CA y DoD y el anexo de origen no está en el repo; implementar sin CA es inventar el requisito (regla 00 §1). Hace falta que el dueño del carril escriba el CA/DoD de cada una. Varias tocan `apps/movil`, `plataforma` o contratos de otros servicios; las de L1 H1.S1.M3/M5/M13 y L2 M4/M7 piden TEST/dispositivo o contraer contratos con consumidores.
- Dónde quedó: sin cambios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| L1 H2.S1.M3 | BLOQUEADO (DECISION_REQUIRED) | Pablo/contabilidad: ¿con qué cuentas reales (con procedencia) se reemplazan las 9.x, o solo se retira CAJA_EMPRESA? |
| Resto | ver A medias | CA/DoD por microtarea |

## Evidencia
- `docs/trabajo/2026-11-21-tanda2-l1/evidencia/H2.S1.M4-canales-solo-qr-y-billetera.txt`
- `docs/trabajo/2026-11-21-tanda2-l3l5/evidencia/H1.S1.M6-importes-no-negativos-grupos.txt`

## No cubierto
- Suites Java (sin dockerd en esta sesión; no se corrió Gradle). `aportes.yaml:1013` conserva el enum ancho de `canal`. Verificación de deriva contra entidades del ORM (97.2): no se corrió; los servicios usan jOOQ/SQL y no se tocaron. Dinero (91.6): el cambio no calcula importes; sin asientos ni idempotencia que probar.

## Desvíos del plan
- El plan se escribió al final de la sesión; el código (puml/DDL) se hizo antes. Violación de la regla 20 declarada.

## Riesgos residuales y deuda
- Estrechar `ck_pago_canal` puede romper un test de integración de `aportes` que inserte otro canal; la búsqueda por `grep` no encontró inserts, pero no se corrió la suite.

## Decisiones y ambigüedades
- Se tomó que «solo QR y billetera» incluye retirar TARJETA, TRANSFERENCIA_BANCARIA, COMPENSACION_INTERNA del canal de pago; confirmar con Pablo.
- `liquidacion_calculada` queda sin CHECK hasta decidir su signo; confirmar con el dueño de L3.
