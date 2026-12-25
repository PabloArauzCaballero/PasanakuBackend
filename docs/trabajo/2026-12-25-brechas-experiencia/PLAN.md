# Plan — Orquestación de las brechas de experiencia

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: [INVENTARIO.md](./INVENTARIO.md)
- Resultado observable: las brechas del inventario quedan resueltas en `dev`, cada una revisada por una sesión distinta de la que la escribió.
- Kill-test: `git log origin/dev` no contiene los PR de las ejecutoras.

## Alcance
- IN: repartir, revisar, devolver correcciones y fusionar a `dev`.
- IN desde las 04:55 UTC, por orden del usuario: pase a `test` y después a `main`, uno solo, con `dev` completo (H4).
- OUT: el servidor de TEST y los PR de otras sesiones.
- Autorización del usuario: fusionar a `dev` los PR con revisión aprobada y CI en verde; después `test` y `main`.
- Ambigüedad: la cuenta de retiro se asume igual a la de cobro; confirmar con el usuario.
- Dependencias entre ejecutoras: cada una trabaja contra un doble del contrato (correcto, límite e inválido, regla 65) hasta que exista el real.
- El detalle de cada lote vive en el `PLAN.md` de su rama.

## H1 — Primera tanda
**CA:** Dado un lote terminado, cuando la revisora lo aprueba y el CI está en verde, entonces queda fusionado en `dev`.
**DoD:** cada PR fusionado, con su revisión aprobada y su CI en verde.
**Estado:** EN CURSO

### H1.S1 — Dinero
**CA:** los lotes de la subtarea están en `dev` sin P0 ni P1 abiertos.
**DoD:** todas sus filas en HECHO.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | E1: Servidor: retiro, asientos y pago a negocio | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e1-dinero-servidor-20261225` | EN CURSO |
| H1.S1.M2 | E2: App: cargar, pagar, retirar e inicio | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e2-app-dinero-20261225` | EN CURSO |

### H1.S2 — Marketplace
**CA:** los lotes de la subtarea están en `dev` sin P0 ni P1 abiertos.
**DoD:** todas sus filas en HECHO.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | E3: Servidor y portal: sucursales, galería, entrega, chat | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e3-marketplace-servidor-20261225` | EN CURSO |
| H1.S2.M2 | E4: App: tienda, ficha, chat y compras | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e4-app-marketplace-20261225` | EN CURSO |
| H1.S2.M3 | E7: Alta KYP, paquetes, accesos y subusuarios | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e7-kyp-proveedores-20261225` | EN CURSO |

### H1.S3 — Operación
**CA:** los lotes de la subtarea están en `dev` sin P0 ni P1 abiertos.
**DoD:** todas sus filas en HECHO.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | E5: Tickets y chat con operador | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e5-soporte-20261225` | EN CURSO |
| H1.S3.M2 | E6: Grafana, alertas y proveedores externos | PR aprobado y fusionado | `git branch -r --merged origin/dev` → incluye `claude/e6-observabilidad-proveedores-20261225` | EN CURSO |

## H2 — Segunda tanda
**CA:** Dado un cupo libre, cuando se lanza el lote, entonces termina fusionado en `dev` con las mismas condiciones de H1.
**DoD:** igual que H1.
**Estado:** EN CURSO

### H2.S1 — Lotes pendientes
**CA:** los seis lotes están en `dev`.
**DoD:** todas sus filas en HECHO.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Autenticador y usuarios por correo (después de #970) | PR aprobado y fusionado | `git log origin/dev` → muestra la fusión del PR | EN CURSO |
| H2.S1.M2 | Campañas push y publicidad | PR aprobado y fusionado | `git log origin/dev` → muestra la fusión del PR | EN CURSO |
| H2.S1.M3 | Motor de links | PR aprobado y fusionado | `git log origin/dev` → muestra la fusión del PR | EN CURSO |
| H2.S1.M4 | Registro de errores de app y webs | PR aprobado y fusionado | `git log origin/dev` → muestra la fusión del PR | EN CURSO |
| H2.S1.M5 | Pantalla del libro de asientos (después de E1) | PR aprobado y fusionado | `git log origin/dev` → muestra la fusión del PR | EN CURSO |
| H2.S1.M6 | Prueba general con el rol real de base en todos los servicios: E1 y E3 hallaron que las políticas de fila bloquean QR y compras, y las pruebas no lo ven porque corren como dueño de la base. **Primera de la tanda** | cada operación de una persona funciona con su `svc_*` y la ajena se rechaza | `./gradlew integrationTest` con roles `svc_*` → verde | EN CURSO |

## H3 — Auditoría contra el pedido original y pasada final
**CA:** Dado el pedido original de 11 puntos y lo agregado después, cuando se audita y se prueba cada flujo en tres escenarios, entonces no queda nada pedido sin hacer ni P0 o P1 abierto.
**DoD:** todas las filas en HECHO.
**Estado:** EN CURSO

### H3.S1 — Auditoría y matriz
**CA:** cada frase del pedido tiene un veredicto con evidencia.
**DoD:** todas sus filas en HECHO.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | A1: auditoría del pedido original | Cada frase con veredicto y evidencia | `AUDITORIA.md` de A1 sin filas vacías | EN CURSO |
| H3.S1.M2 | A1: matriz de flujos por tres escenarios | Cada flujo con camino feliz, peor caso y límite | `MATRIZ.md` de A1 sin celdas vacías | TODO |

### H3.S2 — Pasada final sobre `dev` completo
**CA:** cada celda de la matriz se ejecutó contra servicios reales.
**DoD:** todas sus filas en HECHO.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Dinero: tres escenarios por flujo | 0 P0 y 0 P1 abiertos | salida de cada celda en la evidencia de su sesión | TODO |
| H3.S2.M2 | Marketplace, proveedores y links | 0 P0 y 0 P1 abiertos | ídem | TODO |
| H3.S2.M3 | Soporte, avisos, autenticador y operación | 0 P0 y 0 P1 abiertos | ídem | TODO |
| H3.S2.M4 | Repetir lo corregido y la regresión | todas las celdas en PASS | segunda corrida de la matriz | TODO |

## H4 — Pase a `test` y a `main`
**CA:** Dado `dev` completo y H3 cerrado, cuando se fusiona, entonces TEST queda comprobado y después producción.
**DoD:** todas las filas en HECHO.
**Estado:** TODO

### H4.S1 — Pases
**CA:** las 21 condiciones cerradas o declaradas como decisión del usuario.
**DoD:** todas sus filas en HECHO.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Pase a `test` | PR de D1 fusionado | `git log origin/test` contiene el pase | TODO |
| H4.S1.M2 | Pase a `main` | PR de D1 fusionado | `git log origin/main` contiene el pase | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Archivos compartidos (`publicidad.yaml`, `identidad.yaml`, `generar_compose.py`) | Conflictos | Cambios localizados, fusión de a uno y rama actualizada desde `dev` |
| Más de 8 sesiones simultáneas (el usuario lo pidió el 2026-12-25 para acelerar) | CI saturado y conflictos | Archivos disjuntos según `REGLAS-SESIONES.md`, prueba local antes de subir, una sola fusionadora |
