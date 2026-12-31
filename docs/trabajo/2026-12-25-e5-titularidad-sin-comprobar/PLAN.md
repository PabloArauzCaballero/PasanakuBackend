# Plan — «No pudimos comprobarlo» no es «no coincide» (CU-18)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/entregas`, `apps/movil`) · Predecesor: `2026-12-25-e5-cuentas-por-verificar`
- Resultado observable: si `kyc` no contesta al registrar una cuenta, la persona lee que no se pudo comprobar ahora y que
  pruebe más tarde; su cuenta no se toca y queda una métrica para la alarma.
- Kill-test: `kyc` responde 401 y la app dice que el titular no coincide.

## Hallazgos (con ruta)
- `TitularPorHttp.esElMismo` devolvía `false` tanto para «kyc dijo que no» como para sin credencial, 401, 403, 5xx y caída.
- `CuentasBancariasController` traduce `false` a AP-CU18-01. La plataforma ya tiene `ServicioNoDisponible` (503 + `Retry-After`).

## Alcance
- IN: el adaptador, el código nuevo en contrato y bóveda, el texto de la app, la métrica.
- OUT: la regla de alarma (la agrega E6 en `despliegue/alertas`, que su rama está cambiando), `kyc`.
- Ambigüedades: el código es provisorio (AP-CU18-21); F1 da el final al unir #1073.

## H1 — La persona recibe el motivo verdadero
**CA:** Dado que `kyc` no puede contestar, cuando una persona registra su cuenta, entonces recibe 503 con AP-CU18-21, no se crea
ninguna cuenta y no se le dice que el titular no coincide.
**DoD:** suites de `entregas` y prueba de la app en verde; controles del CI.
**Estado:** HECHO

### H1.S1 — Servidor y app
**CA:** «no» solo sale de una respuesta de `kyc`.
**DoD:** las pruebas de abajo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El adaptador distingue «no» de «no se sabe» | 401, 403, 429, 500, ilegible, caída y sin credencial no dan `false` | `TitularPorHttpTest` → PASS | HECHO (2026-12-30): `TitularPorHttpTest` 10/10; `TitularPorHttp.java:96-134`; `evidencia/verificacion.txt` |
| H1.S1.M2 | La ruta responde 503 y no toca la cuenta | caso de uso sin llamar, `Retry-After` presente | `CuentasBancariasControllerWebTest` → PASS | HECHO (2026-12-30): `CuentaSinTitularComprobadoWebTest:70-82` (la ruta quedó probada ahí); `evidencia/verificacion.txt` |
| H1.S1.M3 | Métrica por causa, sin datos de la persona | el contador sube con su causa | `TitularPorHttpTest` → PASS | HECHO (2026-12-30): `entregas_titularidad_sin_comprobar_total{causa}` y ALR-29 (`despliegue/alertas/reglas.yml`); `evidencia/verificacion.txt` |
| H1.S1.M4 | Texto de la app, sin señalar un campo | el mensaje no pide corregir nada | prueba de `campos_de_cuenta` → PASS | HECHO (2026-12-30): `apps/movil/lib/dominio/errores_catalogados.dart:113`, `cobro_adaptador_test.dart`; `evidencia/verificacion.txt` |

Al traerlo (2026-12-29) el código se renumeró a AP-CU18-21: AP-CU18-18 ya estaba usado.
