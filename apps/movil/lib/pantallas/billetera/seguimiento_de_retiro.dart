import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu11_mis_retiros.dart';
import '../../dominio/cu11_seguimiento_de_retiro.dart';
import '../../dominio/errores.dart';
import '../../proveedores/pagos_de_prueba.dart';
import 'comprobante_de_retiro.dart';
import 'desembolso_de_prueba.dart';
import 'reanudar_al_volver.dart';
import 'textos_de_retiro.dart';

/// `/billetera/retiros/:ordenId` — un retiro ya pedido y en qué está. Se llega desde «Tus
/// últimos retiros»: salir de la pantalla no pierde el rastro de la plata.
class PantallaDeSeguimientoDeRetiro extends StatelessWidget {
  const PantallaDeSeguimientoDeRetiro({super.key, required this.retiro});
  final RetiroSeguido retiro;

  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const CabeceraDeSeccion(titulo: TextosDeRetiro.seguimiento),
            Expanded(child: SeguimientoDeRetiroVista(retiro: retiro)),
          ],
        ),
      ),
    ),
  );
}

/// El estado del retiro, siguiendo al servidor. Con [recienPedido] muestra eso mientras llega la
/// primera consulta (y si falla): el retiro ya se pidió y no puede parecer que no.
class SeguimientoDeRetiroVista extends ConsumerWidget {
  const SeguimientoDeRetiroVista({
    super.key,
    required this.retiro,
    this.recienPedido,
  });
  final RetiroSeguido retiro;
  final RetiroPropio? recienPedido;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = seguimientoDeRetiroProvider(retiro);
    final leido = ref.watch(proveedor);
    final error = leido.error;
    final conocido = leido.value ?? recienPedido;
    if (conocido == null) {
      if (error is ErrorDeApi && error.estado == 404) {
        return const EstadoVacio(
          titulo: TextosDeRetiro.noEncontrado,
          mensaje: TextosDeRetiro.noEncontradoDetalle,
        );
      }
      return EstadoDePantalla<RetiroPropio>(
        valor: leido,
        etiquetaDeCarga: TextosDeRetiro.buscandoRetiro,
        mensajeVacio: TextosDeRetiro.noEncontrado,
        reintentar: () => ref.invalidate(proveedor),
        exito: (_) => const SizedBox.shrink(),
      );
    }
    return ReanudarAlVolver(
      alVolver: () => ref.read(proveedor.notifier).actualizar(),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Expanded(
            child: SingleChildScrollView(
              padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
              child: ComprobanteDeRetiro(
                retiro: conocido,
                accion:
                    pagosDePruebaCompilados &&
                        ref.watch(pagosDePruebaProvider) &&
                        !conocido.etapa.esFinal
                    ? DesembolsoDePrueba(retiro: retiro)
                    : null,
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
            child: _pie(context, ref, conocido),
          ),
        ],
      ),
    );
  }

  Widget _pie(BuildContext context, WidgetRef ref, RetiroPropio conocido) {
    final volver = Boton(
      texto: TextosDeRetiro.volver,
      variante: BotonVariante.primario,
      expandido: true,
      onPressed: () => context.go('/billetera/inicio'),
    );
    if (conocido.etapa.esFinal) return volver;
    final actualizar = Boton(
      texto: TextosDeRetiro.actualizar,
      icono: IconosDeMarca.reintentar,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: () =>
          ref.read(seguimientoDeRetiroProvider(retiro).notifier).actualizar(),
    );
    if (esTextoGrande(context)) {
      return Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          actualizar,
          const SizedBox(height: Espacio.s2),
          volver,
        ],
      );
    }
    return Row(
      children: [
        Expanded(child: actualizar),
        const SizedBox(width: Espacio.s2),
        Expanded(child: volver),
      ],
    );
  }
}
