import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../billetera/confirmar_operacion.dart';

/// Pide la segunda confirmación de [operacion], mostrando a quién se le compra, y devuelve la
/// evidencia; `null` si la persona se arrepintió. Un código equivocado o vencido se resuelve adentro.
typedef PedirConfirmacion =
    Future<String?> Function(
      BuildContext context,
      OperacionAConfirmar operacion,
      String destinatario,
    );

/// Decisión del usuario (2026-12-25): **toda** compra se confirma, sin importar el monto. Es la hoja
/// común de lo que mueve plata; las pruebas la reemplazan.
final confirmacionDeCompraProvider = Provider<PedirConfirmacion>(
  (_) =>
      (context, operacion, destinatario) => confirmarOperacion(
        context,
        operacion: operacion,
        destinatario: destinatario,
        textos: TextosDeLoQueSeConfirma.compra,
      ),
);
