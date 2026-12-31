import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart';
import 'dominio/proveedores_de_obligaciones.dart';
import 'textos_de_la_cuota_por_qr.dart';

Widget _volver(BuildContext context) => Boton(
  texto: TextosDeLaCuotaPorQr.volver,
  variante: BotonVariante.secundario,
  onPressed: () => Navigator.of(context).maybePop(),
);

Widget _pedirOtro(VoidCallback alPedir) => Boton(
  texto: TextosDeLaCuotaPorQr.pedirOtro,
  variante: BotonVariante.primario,
  onPressed: alPedir,
);

/// La orden que ya no se puede pagar: vencida o anulada. La pagada es [CuotaPagada].
class OrdenCerrada extends StatelessWidget {
  const OrdenCerrada({
    super.key,
    required this.estado,
    required this.alPedirOtro,
  });
  final OrdenDeCobroDeCuotaEstadoEnum estado;
  final VoidCallback alPedirOtro;

  @override
  Widget build(BuildContext context) => switch (estado) {
    OrdenDeCobroDeCuotaEstadoEnum.ANULADA => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.anulado,
      mensaje: TextosDeLaCuotaPorQr.anuladoDetalle,
      accion: _pedirOtro(alPedirOtro),
    ),
    _ => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.vencido,
      mensaje: TextosDeLaCuotaPorQr.vencidoDetalle,
      accion: _pedirOtro(alPedirOtro),
    ),
  };
}

/// El pago llegó. Que la cuota quede saldada lo dice su lectura, no la orden: un recargo
/// posterior al QR deja un resto, y se muestra con la forma de pedirlo.
class CuotaPagada extends ConsumerWidget {
  const CuotaPagada({
    super.key,
    required this.obligacionId,
    required this.ordenCobroId,
    required this.alPedirOtro,
  });
  final String obligacionId;
  final String ordenCobroId;
  final VoidCallback alPedirOtro;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = saldoTrasElPagoProvider((
      obligacionId: obligacionId,
      ordenCobroId: ordenCobroId,
    ));
    return ref
        .watch(proveedor)
        .when(
          loading: () => const Esqueleto(filas: 3),
          error: (e, _) => EstadoError(
            error: e,
            reintentar: () => ref.invalidate(proveedor),
          ),
          data: (c) {
            if (!c.admitePago || c.pendiente.monto == '0.00') {
              return EstadoVacio(
                titulo: TextosDeLaCuotaPorQr.pagada,
                mensaje: TextosDeLaCuotaPorQr.pagadaDetalle,
                accion: _volver(context),
              );
            }
            final falta = formatearMonto(
              monto: c.pendiente.monto,
              moneda: c.pendiente.moneda,
            );
            return EstadoVacio(
              titulo: TextosDeLaCuotaPorQr.pagadaEnParte,
              mensaje: TextosDeLaCuotaPorQr.todaviaFalta(falta),
              accion: c.cuotaPorQr && !c.pagoEnProceso
                  ? _pedirOtro(alPedirOtro)
                  : _volver(context),
            );
          },
        );
  }
}

/// No hay QR: apagado, nada por pagar, una regla que lo impide o una falla que se reintenta.
class SinCuotaPorQr extends StatelessWidget {
  const SinCuotaPorQr({
    super.key,
    required this.error,
    required this.reintentar,
    required this.alPedirOtro,
  });
  final Object error;
  final VoidCallback reintentar;
  final VoidCallback alPedirOtro;

  @override
  Widget build(BuildContext context) => switch (error) {
    ErrorDeApi(codigo: 'AP-CU21-21') => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.apagado,
      mensaje: TextosDeLaCuotaPorQr.apagadoDetalle,
      accion: _volver(context),
    ),
    ErrorDeApi(codigo: 'AP-CU21-01') => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.sinDeuda,
      mensaje: TextosDeLaCuotaPorQr.sinDeudaDetalle,
      accion: _volver(context),
    ),
    ErrorDeApi(codigo: 'AP-CU21-02') => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.anulado,
      mensaje: TextosDeLaCuotaPorQr.anuladoDetalle,
      accion: _pedirOtro(alPedirOtro),
    ),
    // Pasajero: `grupos` no contestó.
    final ErrorDeApi e
        when e.estado >= 400 && e.estado < 500 && e.codigo != 'AP-CU21-07' =>
      EstadoVacio(mensaje: e.mensaje, accion: _volver(context)),
    _ => EstadoError(error: error, reintentar: reintentar),
  };
}
