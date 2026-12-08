# Reporte — Cuentas de servicio en TEST y E2E del portal del socio en verde

> **AVANCE: 13 / 13 — 100 %.**

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/cuentas-servicio-e2e-portal` (código previo en #751/#752)
- Peldaño de evidencia alcanzado: `VERIFIED` contra el backend real de TEST (portal local → API de TEST); regresión del portal en verde.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El compose de Coolify propaga `NUCLEO_FINANCIERO_SERVICIO_CLAVE` | `generar_compose.py --coolify` + grep | PASS — `evidencia/H1.S1.M1-M2.txt` |
| H1.S1.M2 | El guion de aprovisionamiento conoce `nucleo-financiero` | `--estado` en el VPS | PASS — `evidencia/H1.S1.M1-M2.txt` |
| H1.S1.M6 | El generador de DDL repara un único de UNA columna opcional que quedó con `NULLS NOT DISTINCT` | ensayo en base descartable | PASS — `evidencia/ensayo-deriva-nnd.txt` |
| H1.S1.M7 | La reparación llegó a TEST por el despliegue normal (`db33488`) | `pg_indexes` en TEST | PASS — 8 índices NND, todos multi-columna y declarados; `uq_usuario_correo` = f — `evidencia/H1.S1.M2c-indices-test.txt` |
| H1.S1.M3 | Las 7 cuentas de servicio existen | guion ×2 + `--estado` | PASS — «creadas: 7», luego «creadas: 0 · completadas: 0», las 7 filas en `si` — `evidencia/H1.S1.M3-M4-cuentas-y-variables.txt` |
| H1.S1.M4 | Las 21 variables llegan a los contenedores | carga en Coolify app 13 + despliegue | PASS — despliegue `finished`, 0 `[aviso]` |
| H1.S1.M5 | La billetera del socio responde | gateway durante el E2E | PASS — `GET /billeteras-de-socio/<socio demo> 200` ×3 — `evidencia/e2e-3-con-cuentas.txt` |
| H1.S2.M1 | El helper de sesión no pierde el cuerpo de `/sesiones` | E2E `ingreso real` | PASS |
| H1.S2.M6 | Un reingreso no reusa la ventana TOTP | E2E `--workers=1` con fallos previos | PASS — `evidencia/e2e-3-con-cuentas.txt` |
| H1.S2.M3 | Un 400 de esquema en el alta de producto vuelve al único campo fuera del contrato | spec nueva + E2E `productos…` | PASS — `evidencia/H1.S2.M3-M4-specs.txt`, `evidencia/e2e-5-verde.txt` |
| H1.S2.M4 | El retiro abre el desafío con el contrato v1 (`{proposito: RETIRO}`) | spec del retiro + E2E `step-up real…` | PASS — mismas evidencias |
| H1.S2.M5 | La planilla del E2E de importación usa los 8 encabezados de la plantilla | E2E `importación…` | PASS — `evidencia/e2e-5-verde.txt` |
| H1.S2.M2 | E2E del portal contra TEST en verde | `test:e2e:test-env --workers=1` | PASS — 15 passed, 0 failed; regresión 126/126, lint y tsc en 0 — `evidencia/regresion-portal.txt` |

## A medias

ninguna

## Pendiente

ninguna

## Evidencia

```text
$ yarn workspace @aportaya/portal-socios test:e2e:test-env --workers=1
  15 passed (51.1s)
exit=0
$ yarn workspace @aportaya/portal-socios test:front
 Test Files  16 passed (16)
      Tests  126 passed (126)
$ yarn lint
 Tasks:    12 successful, 12 total
```

Índice: `evidencia/e2e-1-antes.txt`, `e2e-2-helper.txt`, `e2e-3-con-cuentas.txt`, `e2e-5-verde.txt`,
`H1.S1.M1-M2.txt`, `ensayo-deriva-nnd.txt`, `H1.S1.M2c-indices-test.txt`, `H1.S1.M3-M4-cuentas-y-variables.txt`,
`H1.S2.M3-M4-specs.txt`, `regresion-portal.txt`. Todas sin credenciales: el correo de la cuenta sintética está
enmascarado, la clave y la semilla están removidas, y los códigos de 6 dígitos están reemplazados por `<codigo>`.

## No cubierto

- La ruta del portal desplegado en TEST: el E2E sirve el portal LOCAL contra la API de TEST. Los arreglos de UI
  llegan a TEST con este PR y el despliegue; después de eso falta volver a correr el E2E contra la URL desplegada.
- El retiro con saldo real: la cuenta demo tiene saldo cero, así que solo se ejercitó el rechazo y el reintento
  idempotente. No se confirmó ningún retiro.
- Firma de operador v2 (`ADMIN` con atadura): no se tocó.

## Desvíos del plan

- Aparecieron tres microtareas: H1.S2.M3 (productos), H1.S2.M4 (retiro) y H1.S2.M5 (fixture de la importación).
  Las detectó el E2E apenas TEST quedó con las cuentas: antes, los mismos tests fallaban antes o no llegaban a correr.
- Se renumeraron M2b→H1.S1.M6, M2c→H1.S1.M7 y M1b→H1.S2.M6, porque `plan_status.py` no cuenta IDs con sufijo.

## Riesgos residuales

- El desafío de RETIRO no queda atado al monto: es lo que hoy admite el contrato. Nucleo solo exige
  `proposito=RETIRO`, `aud` y un `jti` de un solo uso. Si negocio quiere evidencia atada al monto para el socio,
  hay que cambiar el contrato de identidad (v3) y nucleo; el portal no puede inventarlo.
- La asignación de un 400 `AP-VAL-*` al campo es una inferencia del cliente (solo cuando hay un único campo fuera
  de los topes del contrato). La solución de fondo es que el manejador común devuelva `detalle.campo`.

## Decisiones y ambigüedades

- **Ambigüedad:** el plan MKT Ola 2 L4 (commit `63bb9a51f`) describía el desafío como «atado al monto», pero el
  contrato vigente (`identidad.yaml` → `EntradaDesafioDeStepUp`, AP-CU04-12) solo admite la atadura con `ADMIN`.
  Decisión: gana el contrato real (regla 00 §8, prioridad 2). Hay que confirmarle a Pablo si quiere el v3.
- Las variables de las cuentas se cargaron en Coolify con `/opt/aportaya/bin/cargar-vars-cuentas-servicio.sh`.
  El guion lee los `.env` del VPS y nunca imprime valores.
