# H3 — Inventario del marketplace (2026-12-04, contra `origin/dev`)

## (a) Mercado de turnos dentro del grupo (CU-64 traspaso)

| Pieza | Dónde | Estado |
|---|---|---|
| Contrato | `servicios/grupos/src/main/resources/openapi/grupos.yaml:519` `POST /grupos/{grupoId}/cupos/{cupoId}/traspasos` (`traspasarCupo`) | vigente; exige votación APROBADA (`TRASPASO_CUPO`), idempotencia, 422 AP-CU64-01…06 |
| Implementación | `servicios/grupos/.../web/GruposController.java:189`, `aplicacion/CU64TraspasarCupo.java`; test `CU64TraspasoConcurrenteTest.java` | vigente (no 410) |
| Cliente Dart | `clientes/dart/grupos` (`DefaultApi.traspasarCupo`, `EntradaTraspaso`, `SalidaTraspaso`) | generado |
| Dominio app | `apps/movil/lib/pantallas/pasanaku/dominio/cu64_traspasar_cupo.dart` | cableado al cliente real |
| Pantallas | `pantalla_traspaso.dart`, `pantalla_traspaso_envio.dart`, `pasos_del_traspaso.dart`, `condiciones_del_traspaso.dart`, `comprobante_del_traspaso.dart` | existen |
| Ruta | `rutas_operacion.dart:17` `/pasanaku/grupos/:grupoId/cupos/:cupoId/traspaso`; exige identidad (`acceso_a_rutas.dart:24`) | existe |
| Acceso | `acceso_al_traspaso.dart` (`AccesoAlTraspaso`), test `test/pasanaku/acceso_al_traspaso_test.dart` | **existe pero nadie lo instancia** |

### Por qué Pablo no lo veía

```text
$ git log --oneline -G "AccesoAlTraspaso\(detalle" -- apps/movil
94b25c7a9 feat(movil): subastar el cupo y pujar — reemplaza el traspaso con votación
30531e4ac feat(movil): traspasar el cupo (CU-64) con forma de orden P2P y sin precio

$ git show 94b25c7a9 | grep -n "AccesoAlTraspaso"
941:-        AccesoAlTraspaso(detalle: d),

$ git log --oneline --diff-filter=D -- apps/movil/lib/pantallas/pasanaku/acceso_a_la_subasta.dart
d445f620e refactor(movil, simulado): F2 — retirar la subasta de la app y los ejemplos de exito de lo que responde 410
  (diff en seccion_del_grupo.dart: -  AccesoALaSubasta(detalle: d),)
```

El 2026-10-30 la subasta reemplazó al acceso del traspaso en `VistaDelGrupo`; el 2026-11-21 se
retiró la subasta (sus operaciones responden 410) y se borró su acceso **sin reponer el del
traspaso**. No dependía de estado ni de rol: la puerta no estaba en el árbol.

## (b) Tienda de aliados

| Buscado | Resultado |
|---|---|
| Catálogo de productos/publicaciones para el participante en `publicidad.yaml` | **no existe**. Operaciones: socios (alta, verificación), anunciantes, campañas, piezas, anuncios, entrega/clic/conversión («interno del motor»), consumo y liquidación. Todas de backoffice o internas |
| Precio de producto en `sql/10_tablas/14_publicidad_campanas/` | **no existe** (único importe: `factura_publicidad.monto_total`) |
| Cliente Dart de publicidad (`clientes/dart`) | **no existe** (hay aportes, cumplimiento, entregas, garantia, grupos, identidad, notificaciones, nucleo-financiero, organizador, tarifas, transparencia) |
| Compra o canje con débito de saldo (`publicidad`, `nucleo-financiero`, `aportes`, `grupos`) | **no existe** (`grep -i "canje\|voucher\|aliado\|publicacion.comercial"`: solo `canjearInvitacion` de grupos) |
| `planes/21 Crecimiento Financiero y Alianzas …` | `CommercialPublication`, `Voucher`, `VoucherInstance`, `VoucherRedemption`, `Partnership` son M16 sin modelar; §3: su carril no puede abrir antes de cerrar M14 |
| Maqueta `docs/Views/Maqueta-Crecimiento/app/mis-vales.html` | modelo de **vales**: el participante reclama un vale (descuento), lo muestra en caja con QR dinámico; el comercio asume el beneficio. No hay pago con saldo |

Conclusión: la tienda no tiene contrato de lectura ni de pago al que cablearse, y el modelo de
dinero (D1 «pagar con saldo» vs maqueta «vale de descuento») es una decisión de negocio abierta.
