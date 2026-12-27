# Plan — Cerrar el código escrito que no entró a dev

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-27-tanda-cinco`
- Rama: `claude/f1-cierre-ramas-20261227`, desde `dev` 84c61c883. Sin PR: lo une la coordinadora.
- Resultado observable: siete trabajos que estaban a medias en ramas sueltas quedan sobre el `dev` de hoy, con sus pruebas en verde.
- Kill-test: buscar en la rama la prueba de cada punto y correrla; si falta o da rojo, ese punto no está.

## Alcance
- IN: los siete planes de origen que nombra la tabla.
- OUT: `1e8b4b37d`, `3e5991fe2`, `f4ba6eaa7`, `0c9c8e696`. Pagar la cuota con saldo y comprar entre personas no piden código.
- Ambigüedades registradas: en `REPORTE.md`.

## Hallazgos
- `AP-CU00-05` ya significa en `dev` «demasiados archivos a la vez» (503). La clave cerrada usa `AP-CU00-06`.
- `R-BIL-58` la usa otra rama de cierre: acá se usan `R-BIL-60` y `R-BIL-61`.
- `dev` ya tiene «cuánto se puede todavía» (AP-CU40-02 con dato) y la consulta pública del costo; no se duplican.

## H1 — Los siete puntos
**CA:** Dado cada plan de origen, cuando se corre su prueba en esta rama, entonces da verde y su fila dice HECHO.
**DoD:** los comandos de la tabla y la regresión de los módulos tocados. **Estado:** HECHO

### H1.S1 — Uno por uno
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Movimientos legibles | El texto de un movimiento no trae identificadores | `*TextoDelMovimiento*`, web de movimientos → verde | HECHO |
| H1.S1.M2 | La bitácora, sin importes | Un rechazo deja su código y nada más; el disponible, solo a su dueño | `*BitacoraDeErroresSinContenido*`, `*CU40*` → verde | HECHO |
| H1.S1.M3 | Cerrar una clave, en el núcleo | Nunca cerrada y hecha; un pedido tardío no mueve plata | `*CU11CerrarClave*`, `*CU149CerrarClave*` → verde | HECHO |
| H1.S1.M4 | Cerrar una clave, en la cuota | Ídem | `*CU21CerrarClave*` → verde | HECHO |
| H1.S1.M5 | Retención en reclamo | Con un reclamo abierto la plata no vence sola | `*CU13Reclamo*` → verde | HECHO |
| H1.S1.M6 | Simulador de costos en la web | Un visitante ve un costo que contestó el tarifario | `playwright test tarifas`, `vitest` → verde | HECHO |
| H1.S1.M7 | Destinos vivos en la app | Ningún destino lleva a una ruta que no existe | `flutter test test/unidad/destinos_vivos_test.dart` → 3 de 3 | HECHO |
| H1.S1.M8 | Lista de invitaciones, en el servidor | Quien administra ve las que siguen vivas; otro, 403 | pruebas de `grupos` → verde | HECHO |
| H1.S1.M9 | Anular desde otra sesión, en la app | La lista del servidor permite anular | prueba de pantalla → verde | HECHO |
| H1.S1.M10 | Movimientos con la frase del extracto (pedido de la coordinadora) | La lista muestra la frase que manda el servidor, no la glosa del libro | `*CU13DescripcionDeMovimiento*`, `descripcion_del_movimiento_test` → verde | HECHO |
| H1.S1.M11 | Botón «Invitar a un número» desde el grupo (ídem) | Lo ve solo quien el servidor deja invitar | `boton_invitar_a_un_numero_test` → 3 de 3 | HECHO |
| H1.S1.M12 | Grupos pasa a 3.20.0 (ídem: la 3.19.0 la usa otra rama) | El contrato no repite una versión ajena | `:servicios:grupos:contractTest` → verde | HECHO |
| H1.S1.M13 | Unir la sexta tanda y renumerar contratos | Sin choques; aportes 4.16.0, núcleo 3.55.0 | regresión de núcleo, grupos, aportes, auditoría | HECHO |
| H1.S1.M14 | `AP-CU00-06` suelta la clave en app y backoffice | Una clave cerrada no traba | `idempotencia_por_intento_test`, `rechazos-definitivos.spec` | HECHO |
| H1.S1.M15 | Cada organizador ve solo sus invitaciones | Prueba con dos en el mismo grupo | `CU69PendientesTest` → 3 de 3 | HECHO |
| H1.S1.M16 | El pago por QR en un local no se lee como compra en la tienda | Movimientos y extracto dicen la frase del local | `DescripcionDeMovimientoTest` | HECHO |

### H1.S2 — Comprobar y entregar
**CA:** nada se rompe. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Generados | Sin divergencia | `bash scripts/regenerar.sh` → 0 | HECHO |
| H1.S2.M2 | Regresión de los módulos tocados | 0 fallas | Gradle, yarn y Flutter → verde | HECHO |
| H1.S2.M3 | Verificadores | 0 hallazgos nuevos | `verificar_*.py` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otras ramas de cierre tocan los mismos generados | Conflictos al unir | Se regeneran con `scripts/regenerar.sh`, no se resuelven a mano |
