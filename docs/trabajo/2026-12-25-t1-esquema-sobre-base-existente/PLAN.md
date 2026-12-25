# Plan — CI prueba el esquema sobre una base que ya existe (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: hallazgo de R4 en #1007 · Revisa: R4
- Resultado observable: un PR cuyo SQL no puede actualizar una base con datos queda en rojo antes de entrar.
- Kill-test: agregar un índice único que las filas viejas no cumplen. Si CI sigue en verde, no sirve.

## Alcance
- IN: `scripts/ci/esquema_sobre_base_existente.sh` y su paso en `boveda-y-esquema.yml`.
- OUT: `despliegue/aplicar-esquema.sh`, que es de D1, y el SQL de cada servicio.
- Ambigüedades registradas: ninguna. El caso de R4 en #1007 solo falla con `aplicar.sql` directo; se prueban los dos.

## H1 — La actualización se prueba, no solo la instalación
**CA:** Dada una base con el esquema y los datos de dev o de test, cuando se aplica dos veces el SQL del PR, entonces
termina bien, no pierde filas y no le falta nada de lo que tiene una base nueva.
**DoD:** verde sobre dev y rojo en seis roturas a propósito. **Estado:** HECHO

### H1.S1 — El control
**CA:** usa el guion real del despliegue. **DoD:** las corridas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El guion, con su limpieza | Verde sobre dev y sobre test | `esquema_sobre_base_existente.sh <commit>` → 0 | HECHO |
| H1.S1.M2 | Se pone rojo cuando debe | Las roturas dan 1 y dicen qué falló | lo mismo con cada rotura → 1 | HECHO |
| H1.S1.M3 | El paso de CI | Corre sobre la base del PR y sobre test | YAML válido; se ve en el PR | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un retiro legítimo de una tabla con filas | Rojo | Es a propósito: se decide a la vista, no de paso |
