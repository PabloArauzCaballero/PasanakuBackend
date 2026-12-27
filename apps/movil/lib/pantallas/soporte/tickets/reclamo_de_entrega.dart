import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_tickets.dart';

/// CU-162 · Un negocio dice que entregó una compra y no recibió el código. Mientras no
/// termine, el dinero sigue retenido: lo decide una persona de soporte.
class ReclamoDeEntrega {
  const ReclamoDeEntrega({
    required this.motivo,
    required this.monto,
    required this.moneda,
    required this.estado,
    required this.venceRespuestaEn,
    this.resolucion,
  });

  /// Nulo si no hay reclamo o si no se entiende: el ticket se tiene que poder leer igual.
  static ReclamoDeEntrega? desde(Object? j) => switch (j) {
    {
      'motivo': final String motivo,
      'monto': final String monto,
      'moneda': final String moneda,
      'estado': final String estado,
      'venceRespuestaEn': final String vence,
    } =>
      ReclamoDeEntrega(
        motivo: motivo,
        monto: monto,
        moneda: moneda,
        estado: estado,
        venceRespuestaEn: vence,
        resolucion: j['resolucion'] as String?,
      ),
    _ => null,
  };

  /// Lo que escribió el negocio.
  final String motivo;
  final String monto;
  final String moneda;
  final String estado;
  final String venceRespuestaEn;
  final String? resolucion;

  bool get abierto => estado == 'ESPERANDO_CLIENTE' || estado == 'EN_REVISION';

  /// Qué pasa y qué puede hacer la persona, en vez del aviso común del ticket.
  ({String titulo, String detalle, Tono tono}) get aviso => switch ((
    estado,
    resolucion,
  )) {
    ('ESPERANDO_CLIENTE', _) => (
      titulo: TextosDeTickets.reclamoContesta,
      detalle: TextosDeTickets.reclamoHasta(Fecha.formatear(venceRespuestaEn)),
      tono: Tono.aviso,
    ),
    ('EN_REVISION', _) => (
      titulo: TextosDeTickets.reclamoRevision,
      detalle: TextosDeTickets.reclamoRetenido,
      tono: Tono.info,
    ),
    (_, 'NEGOCIO') => (
      titulo: TextosDeTickets.reclamoNegocio,
      detalle: TextosDeTickets.reclamoNegocioDetalle,
      tono: Tono.neutro,
    ),
    (_, 'CLIENTE') => (
      titulo: TextosDeTickets.reclamoCliente,
      detalle: TextosDeTickets.reclamoClienteDetalle,
      tono: Tono.ok,
    ),
    _ => (
      titulo: TextosDeTickets.reclamoCerrado,
      detalle: TextosDeTickets.reclamoCerradoDetalle,
      tono: Tono.neutro,
    ),
  };
}

/// Lo que dijo el negocio y cuánto dinero está en juego, arriba de la conversación.
class TarjetaDelReclamoDeEntrega extends StatelessWidget {
  const TarjetaDelReclamoDeEntrega({super.key, required this.reclamo});
  final ReclamoDeEntrega reclamo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(TextosDeTickets.reclamoDice, style: chico),
          const SizedBox(height: Espacio.s1),
          Text(reclamo.motivo, style: Tipo.cuerpo.copyWith(color: t.text)),
          const SizedBox(height: Espacio.s3),
          Text(TextosDeTickets.reclamoImporte, style: chico),
          Text(
            formatearMonto(monto: reclamo.monto, moneda: reclamo.moneda),
            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
          ),
        ],
      ),
    );
  }
}
