# Plan — «Solicitudes escaladas» muestra la cola real

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo `apps/backoffice`) · Predecesor: `2026-12-08-impl3-decisiones-backoffice` (D7)
- Resultado observable: quien entra a Operación › Solicitudes escaladas ve las solicitudes que el organizador no respondió en 48 horas.
- Kill-test: con una solicitud escalada en el servidor, la pantalla dice «Todavía no hay una cola».

## Hallazgos (con ruta)
- `grupos.yaml` publica `listarSolicitudesEscaladas` (`GET /grupos/solicitudes-escaladas`, permiso `SOLICITUD_INGRESO_VER`).
- La consumía solo `rutas/admisiones/entrada-de-admision.ts` (filtro «Escalada»); la pantalla del menú decía que no existe.
- `ver:admisiones` es solo de `ADMIN_PLATAFORMA` (`nucleo/secciones.ts`), pero la pantalla del menú la abren también operación
  y soporte. **Redirigir a Admisiones los rebotaría**: la cola se pinta acá.

## Alcance
- IN: la pantalla `operacion/solicitudes-escaladas`, un input en `tabla-de-admisiones`, sus textos y su explicación.
- OUT: permisos, servidor, contrato, la bandeja de Admisiones, otras pantallas que digan «no disponible» (solo se listan).
- Ambigüedades: `SOLICITUD_INGRESO_RESOLVER` está sembrado, pero decidir exige `ADMIN_PLATAFORMA`. Supuesto: no se cambia;
  quien solo puede ver recibe la explicación. A confirmar: orquestadora y E13.

## H1 — La cola real en el menú
**CA:** Dado una solicitud escalada, cuando una persona de operación abre la pantalla, entonces la ve con su grupo y fecha.
**DoD:** unitarias, axe, lint, build y E2E del backoffice en verde; capturas en tres anchos y dos temas, miradas.
**Estado:** A MEDIAS

### H1.S1 — Pantalla
**CA:** cargando, con datos, vacío y error resueltos, y sin enlace a Admisiones para quien no puede entrar.
**DoD:** pruebas de la carpeta en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La pantalla pide y pinta la cola | la fila del servidor aparece | `vitest run solicitudes-escaladas` → PASS | HECHO |
| H1.S1.M2 | Sin acceso a Admisiones no hay enlaces al expediente | 0 enlaces `/admisiones/` | misma corrida | HECHO |
| H1.S1.M3 | La explicación de la vista describe la regla de 48 h | no habla de puntajes de riesgo | misma corrida | HECHO |

### H1.S2 — Cierre
**CA:** nada más se rompió.
**DoD:** suites completas en verde.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión del backoffice | sin rojos | unitarias, lint, build → EXIT 0 | A MEDIAS: falta terminar la corrida completa |
| H1.S2.M2 | E2E completos | sin rojos | `playwright test --trace off` → 0 failed | A MEDIAS: falta terminar la corrida completa |
| H1.S2.M3 | Prueba visual | sin recortes ni consola en rojo | capturas en 3 anchos × 2 temas, miradas | HECHO |
| H1.S2.M4 | Lista de pantallas del menú que dicen «no disponible» | cada una con su operación o su ausencia | tabla en `REPORTE.md` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otro PR toca `menu.ts` (#1023) | conflicto | esta rama no toca `menu.ts` |
