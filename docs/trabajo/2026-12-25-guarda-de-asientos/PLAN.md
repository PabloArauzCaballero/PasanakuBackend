# Plan — Que núcleo no pueda correr sin asientos y en silencio

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h8` · Predecesor: ninguno
- Resultado observable: en producción, `nucleo-financiero` no arranca con el registro contable apagado; en desarrollo arranca y lo advierte; y una medida dice
  si está encendido.
- Kill-test: arrancar con el perfil `production` y `CONSUMO_DE_ASIENTOS_HABILITADO=false`; hoy arranca sin decir nada.

## Alcance
- IN: `GuardiaDeCuentasLogicas` y su prueba, `Interruptores` en `comun-web`, las pruebas de arranque en producción, `scripts/generar_compose.py` y el compose que genera, una línea del README.
- OUT: `application.yml`, los consumidores, el mapeo de cuentas (lo confirma Contabilidad), la alarma (va en `-h3`, ALR-12).

## Decisiones
| Decisión | Por qué |
|---|---|
| Se lee el texto `true`, igual que `@ConditionalOnProperty` | Con `on` o `1` el consumidor no se crea; una guarda que los tome por encendido mentiría |
| Vigila los asientos y los aportes; los de socios no | Esos nacen apagados por decisión (ADR-065) |

## H1 — Apagado se nota
**CA:** Dado el registro contable apagado, cuando arranca núcleo, entonces en producción se niega y fuera de producción lo advierte y lo informa.
**DoD:** pruebas de arranque. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | No arrancar en producción con un consumo apagado | Falla con un mensaje que no sugiere apagarlo | `GuardiaDeCuentasLogicasTest` | HECHO |
| H1.S1.M2 | Advertir fuera de producción | Una advertencia al arrancar | ídem | HECHO |
| H1.S1.M3 | Medida `aportaya.mayor.consumo_encendido` | 1 o 0 por consumo | ídem, y el nombre visto en Prometheus | HECHO |
| H1.S1.M4 | `CUENTAS_LOGICAS_APTO_PRODUCCION` desde el entorno | Se puede confirmar sin tocar código; por omisión, `false` | compose generado | HECHO |
| H1.S1.M5 | Suite, guardias, reporte y PR | Todo en verde | suite | HECHO |
| H1.S1.M6 | La guarda lee lo mismo que Spring, y un perfil desconocido es producción (R4) | «true » y `prod` no arrancan | `InterruptoresTest`, `GuardiaDeCuentasLogicasTest` e imagen real | HECHO |
