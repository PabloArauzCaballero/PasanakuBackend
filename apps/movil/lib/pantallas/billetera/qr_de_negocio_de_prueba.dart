import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/pagos_de_prueba.dart';
import 'panel_de_prueba.dart';
import 'textos_de_prueba.dart';

/// Hace de caja del local en un ambiente de prueba: genera el QR de un negocio y lo entrega como
/// si la cámara lo hubiera leído. Desde ahí el pago es el de siempre.
class QrDeNegocioDePrueba extends ConsumerStatefulWidget {
  const QrDeNegocioDePrueba({super.key, required this.alGenerar});
  final ValueChanged<String> alGenerar;

  @override
  ConsumerState<QrDeNegocioDePrueba> createState() =>
      _QrDeNegocioDePruebaState();
}

class _QrDeNegocioDePruebaState extends ConsumerState<QrDeNegocioDePrueba> {
  /// El importe del cobro de prueba; el texto del panel lo dice.
  static const _importe = '10.00';
  bool _enCurso = false;

  Future<void> _generar() async {
    if (_enCurso) return;
    setState(() => _enCurso = true);
    String? contenido;
    String? aviso;
    try {
      contenido = await ref
          .read(pagosDePruebaDelServidorProvider)
          .qrDeNegocio(_importe);
      if (contenido == null) aviso = TextosDePrueba.sinNegocio;
    } catch (e) {
      aviso = e is ErrorPresentable ? e.mensaje : TextosDePrueba.noSePudo;
    }
    if (!mounted) return;
    setState(() => _enCurso = false);
    if (contenido != null) return widget.alGenerar(contenido);
    mostrarSnackbar(context, aviso!);
  }

  @override
  Widget build(BuildContext context) => PanelDePrueba(
    detalle: TextosDePrueba.qrDeNegocioDetalle,
    acciones: [
      Boton(
        key: const ValueKey('qr-de-negocio-de-prueba'),
        texto: TextosDePrueba.qrDeNegocio,
        variante: BotonVariante.secundario,
        expandido: true,
        cargando: _enCurso,
        onPressed: _generar,
      ),
    ],
  );
}
