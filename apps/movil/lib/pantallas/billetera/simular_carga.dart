import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show CobroQrRecargaOrigenEnum;
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu10_cotizar_recarga.dart';
import '../../dominio/cu10_pago_de_prueba.dart';
import '../../dominio/cu10_recargar_saldo.dart';
import '../../proveedores/pagos_de_prueba.dart';
import 'panel_de_prueba.dart';
import 'textos.dart';
import 'textos_de_prueba.dart';

/// «Simular carga» desde la primera pantalla de Cargar, sin tener que generar el QR para
/// encontrarlo. **No es un atajo en el servidor**: hace por la persona los tres pasos de siempre
/// (ver el costo, crear la orden, darla por pagada), con las mismas claves de idempotencia, y
/// termina en la pantalla del resultado.
///
/// Si la carga tiene costo, se detiene a mostrarlo y pide confirmar: también en prueba, nada se
/// acepta sin haberlo visto.
class SimularCarga extends ConsumerStatefulWidget {
  const SimularCarga({
    super.key,
    required this.cuentaId,
    required this.monto,
    required this.cotizada,
  });
  final String cuentaId;
  final String? monto;

  /// La cotización vigente para [monto], si ya se pidió.
  final CotizacionDeRecarga? cotizada;

  @override
  ConsumerState<SimularCarga> createState() => _SimularCargaState();
}

class _SimularCargaState extends ConsumerState<SimularCarga> {
  bool _enCurso = false;

  Future<void> _simular() async {
    if (!pagosDePruebaCompilados || _enCurso) return;
    final monto = widget.monto!;
    final recargar = ref.read(recargarSaldoProvider.notifier);
    // La orden creada reemplaza a esta pantalla por la del QR; el contenedor sigue vivo.
    final contenedor = ProviderScope.containerOf(context, listen: false);
    final mensajes = ScaffoldMessenger.maybeOf(context);
    setState(() => _enCurso = true);
    var cotizada = widget.cotizada;
    if (cotizada == null) {
      await ref
          .read(cotizarRecargaProvider.notifier)
          .cotizar(cuentaId: widget.cuentaId, monto: monto);
      if (!mounted) return;
      cotizada = ref.read(cotizarRecargaProvider).value;
      if (cotizada == null || !cotizada.cotizacion.gratuita) {
        return setState(() => _enCurso = false);
      }
    }
    // Mientras dura la simulación nadie más escucha el pago: sin esto se liberaría a mitad.
    final pago = contenedor.listen(pagarRecargaDePruebaProvider, (_, _) {});
    try {
      await recargar.enviar(
        cuentaId: widget.cuentaId,
        monto: monto,
        cotizacionId: cotizada.cotizacionId,
      );
      if (mounted) setState(() => _enCurso = false);
      final orden = contenedor.read(recargarSaldoProvider).value;
      if (orden == null) return;
      if (orden.cobroQr?.origen != CobroQrRecargaOrigenEnum.PRUEBA) {
        mensajes?.showSnackBar(
          const SnackBar(content: Text(TextosDePrueba.sinSimulador)),
        );
        return;
      }
      await contenedor
          .read(pagarRecargaDePruebaProvider.notifier)
          .pagar(cuentaId: widget.cuentaId, ordenId: orden.ordenRecargaId);
    } finally {
      pago.close();
    }
  }

  @override
  Widget build(BuildContext context) {
    final hayMonto = widget.monto != null;
    return PanelDePrueba(
      detalle: TextosDePrueba.simularCargaDetalle,
      acciones: [
        Boton(
          key: const ValueKey('simular-carga'),
          texto: widget.cotizada?.cotizacion.gratuita ?? true
              ? TextosDePrueba.simularCarga
              : TextosDePrueba.confirmarSimulacion,
          variante: BotonVariante.secundario,
          expandido: true,
          cargando: _enCurso,
          motivoDeBloqueo: hayMonto ? null : TextosBilletera.motivoRecarga,
          onPressed: hayMonto ? _simular : null,
        ),
      ],
    );
  }
}
