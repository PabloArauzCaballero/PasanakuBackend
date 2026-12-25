import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// A qué queda atada la segunda confirmación de una compra: esta cuenta, este negocio y esta
/// oferta ([destino], lo da el servidor), este importe y esta clave. Con otra cosa no sirve.
typedef LigaduraDeCompra = ({
  String cuentaBilleteraId,
  String destino,
  String monto,
  String moneda,
  String claveIdempotencia,
});

/// Pide la segunda confirmación (PIN, huella o código) y devuelve la evidencia, o `null` si la
/// persona se arrepintió. Un código equivocado o vencido se resuelve adentro.
typedef PedirConfirmacion =
    Future<String?> Function(BuildContext context, LigaduraDeCompra ligadura);

/// Decisión del usuario (2026-12-25): **toda** compra se confirma, sin importar el monto. El
/// componente es el común de la app (E2). Sin él no se compra: falla cerrado, nunca de largo.
final confirmacionDeCompraProvider = Provider<PedirConfirmacion>(
  (_) =>
      (_, _) => throw StateError(
        'Falta enchufar el componente común de confirmación.',
      ),
);
