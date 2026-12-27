import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/material.dart';

import '../../dominio/errores.dart';
import 'aviso_de_retiro_igual.dart';
import 'fallo_del_pago.dart' show pagoEnDuda;
import 'textos.dart';
import 'textos_de_duda.dart';
import 'textos_del_segundo_factor_de_retiro.dart';

/// Qué pasó con el último intento, o cómo sigue un retiro si todavía no hubo ninguno.
class AvisoDelRetiro extends StatelessWidget {
  const AvisoDelRetiro({
    super.key,
    required this.error,
    required this.alReintentar,
  });
  final Object? error;
  final VoidCallback alReintentar;

  @override
  Widget build(BuildContext context) => switch (error) {
    null => const Alerta(
      titulo: TextosBilletera.comoSigueElRetiro,
      detalle: TextosBilletera.comoSigueElRetiroDetalle,
    ),
    final ErrorDeApi e when AvisoDeRetiroIgual.es(e) => AvisoDeRetiroIgual(
      mensaje: e.mensaje,
    ),
    // Se reintenta con el botón de abajo, que manda ESTE mismo retiro.
    final e when pagoEnDuda(e) => const Alerta(
      titulo: TextosDeDuda.retiroEnDuda,
      detalle: TextosDeDuda.retiroEnDudaDetalle,
      tono: Tono.aviso,
    ),
    final e => EstadoError(error: e, reintentar: alReintentar),
  };
}

/// La evidencia ya se verificó pero el retiro no confirmó (timeout o 5xx): se reintenta con la
/// MISMA evidencia y la MISMA clave, sin pedir otro código.
class ReintentarElRetiro extends StatelessWidget {
  const ReintentarElRetiro({
    super.key,
    required this.cargando,
    required this.alReintentar,
  });
  final bool cargando;
  final VoidCallback? alReintentar;

  @override
  Widget build(BuildContext context) => Boton(
    texto: TextosSegundoFactorDeRetiro.reintentarRetiro,
    variante: BotonVariante.primario,
    expandido: true,
    cargando: cargando,
    motivoDeBloqueo: cargando
        ? null
        : TextosSegundoFactorDeRetiro.reintentarRetiroDetalle,
    onPressed: alReintentar,
  );
}
