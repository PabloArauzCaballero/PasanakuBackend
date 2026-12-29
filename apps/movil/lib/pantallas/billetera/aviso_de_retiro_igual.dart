import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_retirar_saldo.dart';
import '../../dominio/errores.dart';
import 'a_la_vista.dart';
import 'textos_de_retiro.dart';

/// `AP-CU11-25`: ya hay un retiro igual y el servidor no pidió otro. Repetir lo mismo no va a
/// funcionar, así que se explica qué hacer y no se ofrece reintentar.
class AvisoDeRetiroIgual extends StatelessWidget {
  const AvisoDeRetiroIgual({super.key, required this.mensaje});
  final String mensaje;

  static bool es(Object? error) =>
      error is ErrorDeApi && error.codigo == 'AP-CU11-25';

  /// El aviso habla de un intento: al empezar otro, o con otro importe o cuenta, ya no corresponde.
  static void quitar(WidgetRef ref) {
    if (es(ref.read(retirarSaldoProvider).error)) {
      ref.invalidate(retirarSaldoProvider);
    }
  }

  @override
  Widget build(BuildContext context) => ALaVista(
    child: Alerta(
      titulo: TextosDeRetiro.noSePidioOtro,
      detalle: mensaje,
      tono: Tono.aviso,
    ),
  );
}
