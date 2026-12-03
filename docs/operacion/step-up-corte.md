# Runbook — corte del segundo factor (step-up) de operadores

Qué es: desde la fecha de corte, autorizar una entrega, emitir su orden de desembolso (entregas) y aprobar o rechazar
un retiro en revisión (nucleo-financiero) EXIGEN la evidencia step-up v2 de quien firma. Antes del corte
(«convivencia»), una firma SIN evidencia pasa con un WARN en la bitácora; una evidencia presente se valida siempre.

- Origen: B-20 / REV-10 (R10-03, R10-04, R10-16), trabajo `docs/trabajo/2026-12-01-ejec10-entregas-stepup/`.
- Quién decide la fecha: **Pablo (P-18)**. Fecha de partida que fija el entorno: `2026-12-15T00:00:00Z`.
  **Sin valor por omisión** (R10-20): ni `application.yml` ni el compose desplegado la inventan.

## Configuración

| Servicio | Propiedad | Variable de entorno |
|---|---|---|
| entregas | `aportaya.step-up.operadores.exigido-desde` | `ENTREGAS_STEP_UP_EXIGIDO_DESDE` |
| nucleo-financiero | `aportaya.step-up.operadores.exigido-desde` | `NUCLEO_STEP_UP_EXIGIDO_DESDE` |

- Formato: ISO-8601 **con zona** (`2026-12-15T00:00:00Z`, `2027-01-31T04:00:00-04:00`). Ausente, vacía, sin zona o ilegible:
  **el servicio no arranca** (regla 90.3.4). Al arrancar, cada servicio registra en INFO la fecha efectiva:
  `Step-up de operadores obligatorio desde <fecha>`.
- Compose/Coolify: `scripts/generar_compose.py` (valor local fijo; desplegado `${VAR}` a secas:
  Coolify la pide siempre y, sin ella, el servicio no arranca). Antes de desplegar esta versión hay que cargar
  `ENTREGAS_STEP_UP_EXIGIDO_DESDE` y `NUCLEO_STEP_UP_EXIGIDO_DESDE` en el entorno.

## Antes del corte: qué tiene que estar listo (si no, la firma queda paralizada, falla cerrado)

1. **identidad emite la evidencia v2** (aud por servicio + `acto`, `recurso`, `monto`, `moneda`):
   `docs/auditoria-produccion/contratos/step-up-jwt.md` §v2. Sin ella, ninguna firma con evidencia pasa.
2. **grupos publica `turnos[].titularUsuarioId`** (`contratos/pactos/grupos-entregas-turnos-asignados.json` v2): sin él
   no se emite ninguna orden (AP-CU28-13) y la bandeja omite esas entregas.
3. **Hay verificador de titularidad de cuentas (P-25)**: sin él, ninguna cuenta queda VERIFICADA y no hay desembolso.
4. **El backoffice manda `evidenciaMfa`** en autorizar, emitir y aprobar retiro, y muestra el estado de
   `GET /desembolsos/estado-de-las-firmas` (corte, convivencia, entregas sin titular, verificador) en vez de una caída.

## Mover la fecha (prórroga o adelanto)

1. Decisión registrada de Pablo (P-18) con el motivo.
2. Cambiar la variable en el entorno (no el código) y reiniciar el servicio.
3. Verificar en el log de arranque la línea INFO con la fecha nueva y en `GET /desembolsos/estado-de-las-firmas`
   el campo `stepUpExigidoDesde`.
4. Avisar a los consumidores (backoffice, portal): la fecha es parte del contrato (entregas 2.5.0, núcleo 1.7.0).

## Síntomas y qué hacer

| Síntoma | Causa | Acción |
|---|---|---|
| El servicio no arranca: `exigido-desde es obligatorio` / `no es una fecha ISO-8601 con zona` | variable vacía o mal escrita | corregir la variable |
| `AP-CU22-13` / `AP-CU28-10` / `AP-CU11-02` después del corte | la firma no trae evidencia | el operador confirma con su segundo factor |
| `AP-CU22-14` / `AP-CU28-11` / `AP-CU11-07` | evidencia v1, de otro acto, recurso, monto o servicio, vencida o reusada | pedir una evidencia nueva para ESE acto; si identidad todavía emite v1, es el punto 1 de arriba |
