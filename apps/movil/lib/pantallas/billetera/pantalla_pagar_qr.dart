import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import '../../dominio/cu12_pagar_qr.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../navegacion/acceso_a_rutas.dart' show rutaDePagarConQr;
import 'comprobante_de_pago.dart';
import 'comprobar_duda_anterior.dart';
import 'confirmar_pago.dart';
import 'textos_de_pago.dart';

/// CU-12 · pagarle a un negocio con su QR. Tres momentos: leer el cobro, **confirmar viendo a
/// quién y cuánto**, y el comprobante. Escanear nunca paga: paga el botón que lleva el importe
/// escrito. Una vez confirmado, el pago es inmediato (decisión del usuario, 2026-12-25).
class PantallaPagarQr extends ConsumerStatefulWidget {
  const PantallaPagarQr({super.key});

  @override
  ConsumerState<PantallaPagarQr> createState() => _PantallaPagarQrState();
}

class _PantallaPagarQrState extends ConsumerState<PantallaPagarQr>
    with ConProteccionDePantalla<PantallaPagarQr> {
  void _escanear() => context.pushReplacement(rutaDePagarConQr);

  @override
  Widget build(BuildContext context) {
    final cobro = ref.watch(cobroLeidoProvider);
    final pago = ref.watch(pagarQrProvider);
    return PopScope(
      // Con el pago en vuelo no se sale: hay que ver cómo terminó.
      canPop: !pago.isLoading,
      child: Scaffold(
        body: SafeArea(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const CabeceraDeSeccion(titulo: TextosDePago.pagar),
                Expanded(
                  child: pago.value != null
                      ? _Pagado(pago: pago.value!)
                      : ComprobarDudaAnterior(hijo: _lectura(cobro)),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _lectura(AsyncValue<CobroLeido?> cobro) {
    if (cobro.hasError && !cobro.isLoading) {
      // Un QR rechazado no se arregla reintentando: la salida es escanear otro.
      return Center(
        child: SingleChildScrollView(
          child: Column(
            children: [
              EstadoError(
                titulo: TextosDePago.noSeLeyo,
                error: cobro.error!,
                reintentar: () => ref.invalidate(cobroLeidoProvider),
              ),
              Boton(
                texto: TextosDePago.escanearOtro,
                variante: BotonVariante.enlace,
                onPressed: _escanear,
              ),
            ],
          ),
        ),
      );
    }
    if (cobro.hasValue && cobro.value == null) {
      return EstadoVacio(
        titulo: TextosDePago.sinQr,
        mensaje: TextosDePago.sinQrDetalle,
        accion: Boton(
          texto: TextosDePago.escanear,
          variante: BotonVariante.primario,
          onPressed: _escanear,
        ),
      );
    }
    return EstadoDePantalla<CobroLeido?>(
      valor: cobro,
      etiquetaDeCarga: TextosDePago.leyendo,
      mensajeVacio: TextosDePago.sinQr,
      reintentar: () => ref.invalidate(cobroLeidoProvider),
      exito: (c) => ConfirmarPago(cobro: c!, alEscanearOtro: _escanear),
    );
  }
}

class _Pagado extends StatelessWidget {
  const _Pagado({required this.pago});
  final ComprobanteDePago pago;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Expanded(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(vertical: Espacio.s5),
          child: ComprobanteDePagoVista(pago: pago),
        ),
      ),
      Padding(
        padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
        child: Boton(
          texto: TextosDePago.listo,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => context.go('/billetera/inicio'),
        ),
      ),
    ],
  );
}
