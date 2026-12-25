# Reparto del resto de la matriz — dos lotes parejos para las dos testeadoras nuevas

Pedido de la orquestadora: repartir **el resto** de `MATRIZ.md` (todo lo que NO es P1·Dinero, que
lo cubren A1 y T2) en **dos lotes disjuntos y parejos**, con **duración estimada por fila**, para
las otras dos sesiones probadoras que se lanzan cuando `dev` esté completo.

- Alcance del "resto": **P2** (Marketplace/proveedores/publicidad/links, `M1–M12`) + **P3**
  (Soporte/avisos/autenticador/operación/grupos, `O1–O14`). 24 flujos, 78 celdas (3 por flujo: feliz/peor/límite).
- **Fuera de este reparto** (ya resueltos o aparte): `G1,G2,G3,G5,G6` ya los ejecutó A1 (dueñas E17/E6/E11/landing);
  `D1–D13` son P1·Dinero (A1 + T2). **Pendientes de dueña, los listo aparte al final**: `G4` (reembolso de aporte)
  y `ST1–ST5` (RBAC raíz, correos a superusuarios, asiento+extracto, ERP, motor de tableros) — la orquestadora decide si entran a estos lotes o a Dinero.

## Cómo estimé la duración (es ESTIMACIÓN, no medición)

No corrí estos flujos; estimo por: montaje de personas/datos del flujo + las 3 celdas. La celda **peor (P)**
—concurrencia, caída de servicio, doble gasto— es la más cara; **feliz (F)** media; **límite (L)** corta.
Sube el estimado el daño 1 (toca plata, exige cuadre y asientos) y las integraciones externas; baja el daño 3/4
(búsqueda, catálogo, chat). Minutos por flujo (cubre sus 3 celdas), redondeados a tramos de 5.

## Lote A — 13 flujos · **400 min estimados** (≈ Marketplace + un flujo de operación para emparejar)

De mayor a menor daño dentro del lote (regla de la matriz).

| Fila | Flujo | Daño | Estimado (min) | Por qué ese costo |
|---|---|---|---|---|
| M1 | Comprar en la tienda | 1 | 45 | Plata + asiento + estados; P con concurrencia de compra |
| M2 | Entregar con código y cobrar | 1 | 45 | Plata al negocio + código; P con cobro repetido |
| M6 | Billetera y retiro del negocio | 1 | 45 | Retiro (MFA, enfriamiento, banco); P con caída/rechazo |
| M3 | Cancelar, vencer y reclamar | 1 | 35 | Máquina de estados + reversa de plata |
| M11 | Crear publicidad y medir el consumo | 1 | 35 | Consumo con plata; medición y topes |
| M4 | Alta del proveedor (KYP) | 2 | 35 | Onboarding con documentos y verificación |
| M10 | Sucursales, fotos y productos | 3 | 30 | CRUD + subida de archivos (tipo/tamaño) |
| M5 | Accesos y subusuarios | 2 | 30 | RBAC del negocio + matriz de autorización negativa |
| O12 | Proveedores externos | 3 | 25 | Enrutado/doble de integración (para emparejar el lote) |
| M12 | Enlaces cortos y QR | 2 | 20 | Tokens de propósito único + vencimiento |
| M8 | Chat con el proveedor | 2 | 20 | Mensajería idempotente |
| M7 | Paquetes de productos | 3 | 20 | Catálogo |
| M9 | Buscar, filtrar y guardar | 4 | 15 | Búsqueda/filtrado; sin plata |

## Lote B — 13 flujos · **400 min estimados** (≈ Soporte/operación/grupos)

| Fila | Flujo | Daño | Estimado (min) | Por qué ese costo |
|---|---|---|---|---|
| O6 | Grupos: crear, invitar y entrar | 1 | 40 | Ciclo de grupo (cupos, reglamento, concurrencia de cupo) |
| O7 | Sorteo | 1 | 40 | Orden de cobro verificable + no manipulable |
| O10 | Avisos por hechos de la cuenta | 1 | 30 | Entrega multicanal idempotente, sin datos sensibles |
| O1 | Alta de una persona | 2 | 35 | KYC + OTP + fotos |
| O3 | Recuperar el acceso de una persona | 2 | 35 | Recuperación con token de propósito único (P0 histórico) |
| O2 | Ingreso y sesión | 2 | 30 | Auth, freno por intentos, dispositivos |
| O4 | Primer ingreso al backoffice con autenticador | 2 | 30 | TOTP operador |
| O5 | Recuperar el autenticador de un operador | 2 | 30 | Recuperación TOTP con doble control |
| O9 | Reclamo formal | 2 | 30 | Debido proceso (plazo, descargo, estado) |
| O14 | Velocidad y falta de conexión | 3 | 30 | Rendimiento + offline |
| O11 | Campañas al teléfono | 2 | 25 | Notificaciones masivas, supresión/consentimiento |
| O13 | Errores, pendientes y tableros | 3 | 25 | Tableros y colas de pendientes |
| O8 | Tickets de soporte | 2 | 20 | CRUD de soporte |

## Resumen

- **Lote A: 400 min · Lote B: 400 min** (parejos). Disjuntos: ningún flujo aparece en ambos.
- Única mezcla de dominio: `O12` (Proveedores externos) va al Lote A solo para emparejar (P2 sumaba 375, P3 425).
  Si se prefiere separación limpia de dominio, la alternativa es Lote A = P2 (M1–M12, 375 min) y Lote B = P3 (O1–O14, 425 min); 50 min de diferencia.
- Aislamiento (como ya fija `MATRIZ.md`): cada sesión con su propio contenedor, sus personas y su prefijo (`p2-`, `p3-`); ninguna prueba lo que escribió.
- **Caveat de honestidad:** las duraciones son **estimadas**, no medidas; A1 no ejecutó estos flujos. Se ajustan con la primera corrida real.
- **Pendientes de ubicar** (no están en ningún lote todavía): `G4` (reembolso de aporte, daño 1 — por plata, quizá a Dinero), `ST1–ST5` (daño 1–3). Decidir dueña.
