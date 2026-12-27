import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/girador.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../dominio/cliente.dart' show baseDelGateway;
import '../../dominio/cu188_abrir_enlace.dart';
import '../../navegacion/enlace_corto.dart';
import '../pasanaku/dominio/enlace_para_compartir.dart';
import 'textos.dart';

/// Abre una dirección fuera de la app. Se sobreescribe en las pruebas.
final abrirAfueraProvider = Provider<Future<bool> Function(Uri)>(
  (ref) =>
      (uri) => launchUrl(uri, mode: LaunchMode.externalApplication),
);

/// El dominio de la app web propia: lo que apunte ahí puede ser una pantalla de la app.
final hostDeLaWebProvider = Provider<String?>(
  (ref) => Uri.tryParse(baseDeLaAppWeb(api: baseDelGateway) ?? '')?.host,
);

/// CU-188 · Lo que se ve mientras la app averigua a dónde lleva un enlace corto.
class PantallaEnlaceCorto extends ConsumerStatefulWidget {
  const PantallaEnlaceCorto({super.key, required this.enlace});
  final EnlaceCorto enlace;

  @override
  ConsumerState<PantallaEnlaceCorto> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaEnlaceCorto> {
  /// El destino externo que ya se intentó abrir: no se abre dos veces solo.
  Uri? _afuera;

  Future<void> _ir(Uri destino) async {
    final propia = rutaPropiaDe(
      destino,
      hostDeLaWeb: ref.read(hostDeLaWebProvider),
    );
    if (propia != null) return context.go(propia);
    setState(() => _afuera = destino);
    final abierto = await ref.read(abrirAfueraProvider)(destino);
    if (mounted && abierto) context.go('/billetera/inicio');
  }

  @override
  Widget build(BuildContext context) {
    final proveedor = destinoDeEnlaceProvider(widget.enlace);
    ref.listen(proveedor, (_, siguiente) {
      final destino = siguiente.asData?.value;
      if (destino != null && _afuera == null) _ir(destino);
    });
    final inicio = Boton(
      texto: TextosDeEnlace.alInicio,
      variante: BotonVariante.primario,
      onPressed: () => context.go('/billetera/inicio'),
    );
    final cuerpo = switch (ref.watch(proveedor)) {
      AsyncData(value: null) => EstadoVacio(
        titulo: TextosDeEnlace.noDisponible,
        mensaje: TextosDeEnlace.noDisponibleDetalle,
        accion: inicio,
      ),
      // Si el teléfono no abrió nada solo, queda el botón para insistir.
      AsyncData(:final value?) when _afuera != null => EstadoVacio(
        titulo: TextosDeEnlace.afuera,
        mensaje: value.host,
        accion: Boton(
          texto: TextosDeEnlace.abrir,
          variante: BotonVariante.primario,
          onPressed: () => _ir(value),
        ),
      ),
      AsyncError(:final error) => EstadoError(
        error: error,
        reintentar: () => ref.invalidate(proveedor),
      ),
      _ => const Center(child: Girador(etiqueta: TextosDeEnlace.abriendo)),
    };
    return Scaffold(
      body: SafeArea(child: Center(child: cuerpo)),
    );
  }
}
