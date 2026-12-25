import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_seguimiento_de_retiro.dart';
import '../../dominio/pagos_de_prueba.dart';
import 'panel_de_prueba.dart';
import 'textos_de_prueba.dart';

/// «Hacer de banco» con un retiro propio en un ambiente de prueba: acreditarlo o rechazarlo.
class DesembolsoDePrueba extends ConsumerStatefulWidget {
  const DesembolsoDePrueba({super.key, required this.retiro});
  final RetiroSeguido retiro;

  @override
  ConsumerState<DesembolsoDePrueba> createState() => _DesembolsoDePruebaState();
}

class _DesembolsoDePruebaState extends ConsumerState<DesembolsoDePrueba> {
  bool _enCurso = false;

  Future<void> _resolver({required bool pagar}) async {
    if (_enCurso) return;
    setState(() => _enCurso = true);
    String? aviso;
    try {
      final hecho = await ref
          .read(pagosDePruebaDelServidorProvider)
          .desembolsar(widget.retiro, pagar: pagar);
      if (!hecho) aviso = TextosDePrueba.sinDesembolso;
    } catch (e) {
      aviso = e is ErrorPresentable ? e.mensaje : TextosDePrueba.noSePudo;
    }
    if (!mounted) return;
    setState(() => _enCurso = false);
    if (aviso != null) mostrarSnackbar(context, aviso);
  }

  @override
  Widget build(BuildContext context) => PanelDePrueba(
    detalle: TextosDePrueba.desembolso,
    acciones: [
      Boton(
        texto: TextosDePrueba.simularAcreditacion,
        variante: BotonVariante.secundario,
        expandido: true,
        cargando: _enCurso,
        onPressed: () => _resolver(pagar: true),
      ),
      Boton(
        texto: TextosDePrueba.simularRechazo,
        variante: BotonVariante.enlace,
        expandido: true,
        onPressed: _enCurso ? null : () => _resolver(pagar: false),
      ),
    ],
  );
}
