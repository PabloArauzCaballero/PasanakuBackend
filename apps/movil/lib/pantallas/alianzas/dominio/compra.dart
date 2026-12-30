import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';

import 'lectura_de_la_tienda.dart';
import 'reclamo_de_entrega.dart';
import 'sucursal.dart';

/// Una compra propia: lo que da el contrato ([MiCompra]) más lo del retiro (publicidad 3.0.0).
class Compra {
  const Compra({
    required this.base,
    this.venceEn,
    this.entregadaEn,
    this.puedeRetirar = false,
    this.sucursal,
    this.reclamo,
  });

  factory Compra.desde(Json j) {
    DateTime? fecha(Object? v) => v is String ? DateTime.tryParse(v) : null;
    return Compra(
      // El reclamo se lee aparte: un estado nuevo no puede dejar sin leer toda la compra.
      base: MiCompra.fromJson({...j}..remove('reclamo')),
      venceEn: fecha(j['venceEn']),
      entregadaEn: fecha(j['entregadaEn']),
      puedeRetirar: j['puedeRetirar'] == true,
      sucursal: sucursalDesde(j['sucursal']),
      reclamo: reclamoDesde(j['reclamo']),
    );
  }

  final MiCompra base;

  /// Hasta cuándo queda apartada la plata: después vuelve sola.
  final DateTime? venceEn;
  final DateTime? entregadaEn;

  /// Si corresponde ofrecer el código de entrega; el servidor lo vuelve a verificar.
  final bool puedeRetirar;

  /// Dónde se retira; `null` si se acuerda por mensaje.
  final SucursalDeRetiro? sucursal;

  /// El reclamo del comercio por una entrega sin código, si lo hay.
  final ReclamoDeEntrega? reclamo;

  String get id => base.compraId;
  MiCompraEstadoEnum get estado => base.estado;

  /// Las entregadas: lo único que habilita calificar (CU-141) y sugerir (CU-142). El servidor
  /// lo vuelve a exigir (R-PUB-10/11); esto solo decide qué botón se dibuja.
  bool get entregada =>
      estado == MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
      estado == MiCompraEstadoEnum.PAGADA;

  bool get calificable =>
      base.puedeCalificar && entregada && base.resenaId == null;

  bool get apartada => estado == MiCompraEstadoEnum.RETENIDA;
  bool get conReclamo => reclamo?.vivo ?? false;

  /// Soporte ya decidió y la plata todavía no se movió.
  bool get aplicandoLaDecision => apartada && reclamo != null && !conReclamo;

  /// Se cancela solo mientras la plata está apartada (CU-139; después, AP-CU139-06) y sin reclamo:
  /// ahí decide soporte, y lo decidido ya no se cambia desde acá.
  bool get cancelable => apartada && reclamo == null;
}
