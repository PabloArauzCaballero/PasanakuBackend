# Plan — Todas las pruebas de identidad con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-01-ejec2-seguridad-rls` (el modo barrido)
- Resultado observable: las pruebas de integración de identidad corren con `svc_identidad`, y cada operación del contrato tiene
  una que la ejercita así.
- Kill-test: quitarle a un caso de uso la sesión de sistema y que la suite siga en verde.

## Alcance
- IN: pruebas de identidad, el control `verificar_rol_real.py` y su tope.
- OUT: código de producción, contrato y esquema. Notificaciones y nucleo-financiero van aparte.
- Ambigüedades registradas: ninguna.

## H1 — Identidad se prueba como corre en producción
**CA:** Dado un caso de uso que escribe donde la política de fila no lo deja, cuando corre su prueba, entonces da rojo.
**DoD:** `integrationTest` completa en verde y el control sin huecos en identidad.
**Estado:** HECHO

### H1.S1 — El modo real, por omisión
**CA:** Dada una prueba nueva, cuando usa la base común, entonces corre con el rol real sin pedirlo.
**DoD:** la suite completa de identidad.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Clasificar las rojas con el rol real | Cada una es del producto o de la prueba | `integrationTest -Paportaya.pruebas.rol=svc_identidad` → lista | HECHO |
| H1.S1.M2 | El rol real deja de ser optativo | Sin propiedades, el caso de uso corre como `svc_identidad` | `:servicios:identidad:integrationTest` → 0 rojas | HECHO |
| H1.S1.M3 | Las operaciones sin prueba con rol real la tienen | Identidad queda en 0 huecos | `verificar_rol_real.py` → huecos 0 | HECHO |
| H1.S1.M4 | La suite detecta el defecto que busca | Sin la sesión de sistema da rojo | sabotaje de dos casos de uso → rojas | HECHO |
