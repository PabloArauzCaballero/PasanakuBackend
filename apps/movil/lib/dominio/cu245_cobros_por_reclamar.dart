import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'cliente.dart';

/// En qué está un cobro por un pago anulado, visto por quien debe.
enum EstadoDelCobro {
  /// Todavía se puede reclamar.
  porReclamar,
  plazoVencido,
  enRevision,
  reclamoAceptado,
  reclamoRechazado,
}

/// Un cobro propio (`CobroPorReclamar`, nucleo-financiero 4.8.0). El importe es la cadena del
/// servidor. Se lee a mano, como los retiros propios.
class CobroPorReclamar {
  const CobroPorReclamar({
    required this.reversoId,
    required this.monto,
    required this.moneda,
    required this.fechaLimite,
    this.delNegocio = false,
    this.estado,
    this.motivo,
  });

  factory CobroPorReclamar.desdeJson(Map<String, dynamic> j) {
    final plata = j['porCobrar'] as Map<String, dynamic>;
    return CobroPorReclamar(
      reversoId: j['reversoId'] as String,
      monto: plata['monto'] as String,
      moneda: plata['moneda'] as String,
      fechaLimite: DateTime.parse(j['fechaLimite'] as String),
      delNegocio: j['delNegocio'] as bool? ?? false,
      estado: j['estado'] as String?,
      motivo: j['motivo'] as String?,
    );
  }

  final String reversoId;
  final String monto;
  final String moneda;
  final DateTime fechaLimite;

  /// El cobro es del negocio que la persona representa, no suyo.
  final bool delNegocio;
  final String? estado;
  final String? motivo;

  /// El plazo lo hace valer el servidor; acá solo decide si se ofrece el botón.
  EstadoDelCobro en(DateTime ahora) => switch (estado) {
    'ABIERTO' => EstadoDelCobro.enRevision,
    'ACEPTADO' => EstadoDelCobro.reclamoAceptado,
    'RECHAZADO' => EstadoDelCobro.reclamoRechazado,
    _ =>
      fechaLimite.isAfter(ahora)
          ? EstadoDelCobro.porReclamar
          : EstadoDelCobro.plazoVencido,
  };
}

final cobrosPorReclamarProvider =
    FutureProvider.autoDispose<List<CobroPorReclamar>>((ref) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .watch(dioProvider)
            .get<Map<String, dynamic>>('/billetera/restituciones/por-reclamar');
        return [
          for (final j in r.data!['items'] as List<dynamic>)
            CobroPorReclamar.desdeJson(j as Map<String, dynamic>),
        ];
      } catch (e) {
        throw errorDeDominio(e);
      }
    });

/// Lo mínimo que pide el servidor para aceptar un reclamo.
const largoMinimoDelMotivo = 20;
const largoMaximoDelMotivo = 300;

typedef PresentarReclamo =
    Future<void> Function(String reversoId, String motivo);

/// Presenta el reclamo. Repetirlo devuelve el mismo: no hace falta clave de idempotencia.
final presentarReclamoProvider = Provider<PresentarReclamo>(
  (ref) => (reversoId, motivo) async {
    try {
      await ref
          .read(dioProvider)
          .post<void>(
            '/billetera/restituciones/$reversoId/reclamo',
            data: {'motivo': motivo},
          );
    } catch (e) {
      throw errorDeDominio(e);
    }
  },
);
