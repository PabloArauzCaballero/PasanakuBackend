import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart';
import '../../dominio/errores.dart';
import 'cobro_de_recarga.dart';
import 'textos.dart';
import 'textos_de_recarga.dart';

/// `/billetera/recargas/:ordenId` — volver a una orden de recarga ya creada (desde un aviso, o
/// al reabrir la app) sin crear otra: lee la orden y la sigue. Los cuatro estados: cargando,
/// con datos (el cobro), vacío (la orden no existe o no es tuya) y error con reintento.
class PantallaQrDeRecarga extends ConsumerWidget {
  const PantallaQrDeRecarga({
    super.key,
    required this.cuentaId,
    required this.ordenId,
  });
  final String cuentaId;
  final String ordenId;

  void _otra(BuildContext context) =>
      context.go('/billetera/recargar?cuenta=$cuentaId');

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final orden = ref.watch(seguimientoDeRecargaProvider(ordenId));
    final Widget cuerpo;
    if (orden.value != null) {
      cuerpo = CobroDeRecarga(
        orden: orden.value!,
        cuentaId: cuentaId,
        generarOtro: () => _otra(context),
      );
    } else if (orden.hasError) {
      final e = orden.error;
      cuerpo = e is ErrorDeApi && e.estado == 404
          ? EstadoVacio(
              titulo: TextosDeRecarga.recargaNoEncontrada,
              mensaje: TextosDeRecarga.recargaNoEncontradaDetalle,
              accion: Boton(
                texto: TextosDeRecarga.hacerOtraRecarga,
                variante: BotonVariante.primario,
                onPressed: () => _otra(context),
              ),
            )
          : EstadoError(
              error: e!,
              reintentar: () =>
                  ref.invalidate(seguimientoDeRecargaProvider(ordenId)),
            );
    } else {
      cuerpo = Center(
        child: Semantics(
          label: TextosDeRecarga.cargandoLaRecarga,
          liveRegion: true,
          child: const CircularProgressIndicator(),
        ),
      );
    }
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosBilletera.recargar),
              Expanded(child: cuerpo),
            ],
          ),
        ),
      ),
    );
  }
}
