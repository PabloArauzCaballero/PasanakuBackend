import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';

import '../../../dominio/errores.dart';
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

/// La orden que ya no se puede pagar: pagada, vencida o anulada.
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
    OrdenDeCobroDeCuotaEstadoEnum.PAGADA => EstadoVacio(
      titulo: TextosDeLaCuotaPorQr.pagada,
      mensaje: TextosDeLaCuotaPorQr.pagadaDetalle,
      accion: _volver(context),
    ),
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
