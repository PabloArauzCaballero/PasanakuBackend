import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/compra_en_duda.dart';
import 'dominio/cu139_comprar_a_aliado.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// Por qué no salió la compra y qué se puede hacer. Si puede haber una hecha, ofrece verla; otra
/// compra tiene su propio botón, para que un doble toque en «Comprar» no la haga sin leer esto.
class AvisoDeLaCompra extends StatelessWidget {
  const AvisoDeLaCompra({
    super.key,
    required this.error,
    required this.yendo,
    required this.alVerMisCompras,
    required this.alHacerOtra,
  });

  final Object error;

  /// Ya se están trayendo «Mis compras».
  final bool yendo;
  final VoidCallback alVerMisCompras;
  final VoidCallback alHacerOtra;

  @override
  Widget build(BuildContext context) {
    final otraPosible = error is CompraSinConfirmar;
    final enDuda =
        otraPosible || error is CompraYaMandada || error is CompraSinRespuesta;
    return Alerta(
      key: const ValueKey('compra-error'),
      titulo: _mensaje(error),
      tono: enDuda ? Tono.aviso : Tono.error,
      accion: enDuda
          ? Wrap(
              spacing: Espacio.s2,
              runSpacing: Espacio.s2,
              children: [
                Boton(
                  key: const ValueKey('compra-ver-mis-compras'),
                  texto: TextosDeMisCompras.abrir,
                  variante: BotonVariante.secundario,
                  cargando: yendo,
                  onPressed: yendo ? null : alVerMisCompras,
                ),
                if (otraPosible)
                  Boton(
                    key: const ValueKey('compra-hacer-otra'),
                    texto: TextosDeLaTienda.hacerOtra,
                    variante: BotonVariante.enlace,
                    onPressed: yendo ? null : alHacerOtra,
                  ),
              ],
            )
          : null,
    );
  }

  static String _mensaje(Object error) => switch (error) {
    SinBilleteraActiva() => TextosDeLaTienda.sinBilletera,
    CompraSinConfirmar() => TextosDeLaTienda.compraSinConfirmar,
    CompraYaMandada() => TextosDeLaTienda.compraYaMandada,
    CompraSinRespuesta() => TextosDeLaTienda.compraSinRespuesta,
    CompraNoMandada() => TextosDeLaTienda.compraNoMandada,
    ErrorPresentable(:final mensaje) => mensaje,
    _ => 'No pudimos completar la compra. Probá de nuevo en un momento.',
  };
}
