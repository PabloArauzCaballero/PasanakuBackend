import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    show ObligacionDelParticipanteEstadoEnum;
import 'package:aportaya_diseno/errores.dart';

import '../../cobro/dominio/mi_cobro.dart' show Importe;

export 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    show ObligacionDelParticipanteEstadoEnum;

/// Una cuota de la persona, tal como la da `aportes.yaml` 1.1.0 (`ObligacionDelParticipante`,
/// B-39): `obligacionId`, `grupoId`, `periodoId`, `pendiente` (Dinero), `estado` y `vence`.
/// El contrato NO trae el nombre del grupo (es dato de `grupos`): la app no lo muestra acá.
///
/// El monto es el que el SERVIDOR cobra (`saldo_pendiente`) con su moneda: nunca un número
/// tomado de la URL (reglas 91.1.5 y 90.2.2), ni un `0.00`/`BOB` puesto por la app (R3-02).
class ObligacionAbierta {
  const ObligacionAbierta({
    required this.obligacionId,
    required this.grupoId,
    required this.periodoId,
    required this.pendiente,
    required this.estado,
    required this.vence,
    this.pagoEnProceso = false,
    this.devolucionEnCamino,
    this.cuotaPorQr = false,
  });
  final String obligacionId;
  final String grupoId;
  final String periodoId;

  /// Lo que falta pagar de esta cuota, validado contra la forma del contrato.
  final Importe pendiente;

  final ObligacionDelParticipanteEstadoEnum estado;

  /// Fecha de calendario del vencimiento (`format: date`).
  final DateTime vence;

  /// Ya se mandó a pagar y falta el débito: no se puede pagar otra vez (`pagoEnProceso`, aportes 3.0.0).
  /// Cuando vuelve a falso, [estado] es el definitivo.
  final bool pagoEnProceso;

  /// Devolución aprobada que todavía no llegó a la billetera (aportes 4.16.0).
  final Importe? devolucionEnCamino;

  /// El servidor ofrece hoy pagarla con QR desde el banco (`cuotaPorQrDisponible`, aportes 5.5.0).
  /// Sin ese dato no se ofrece.
  final bool cuotaPorQr;

  /// Solo el estado `PAGADO` del servidor dice que está pagada (R3-02): un pendiente en cero
  /// no alcanza para afirmarlo.
  bool get pagada => estado == ObligacionDelParticipanteEstadoEnum.PAGADO;

  /// La fecha ya pasó y sigue debiéndose. P-22 (Pablo, 2026-12-02): una cuota PAGADA cuyo
  /// aporte se reversa vuelve a PENDIENTE, o a EN_MORA si ya venció; la app no inventa un
  /// estado «reversada» (el contrato no lo tiene): la muestra como cualquier cuota abierta.
  bool get vencida =>
      estado == ObligacionDelParticipanteEstadoEnum.EN_MORA ||
      estado == ObligacionDelParticipanteEstadoEnum.VENCIDO;

  /// «Abiertas» según el contrato: las que todavía se deben pagar.
  bool get admitePago => _abiertas.contains(estado);

  static const _abiertas = {
    ObligacionDelParticipanteEstadoEnum.PENDIENTE,
    ObligacionDelParticipanteEstadoEnum.PROGRAMADO,
    ObligacionDelParticipanteEstadoEnum.PAGADO_PARCIAL,
    ObligacionDelParticipanteEstadoEnum.VENCIDO,
    ObligacionDelParticipanteEstadoEnum.EN_MORA,
  };
}

abstract class _FallaDeCuota implements Exception, ErrorPresentable {
  const _FallaDeCuota();
  @override
  String? get trazaId => null;
  @override
  bool get sinConexion => false;
}

/// La lectura de la cuota no está en el gateway (la ruta responde AP-VAL-05).
class LecturaDeCuotaNoDisponible extends _FallaDeCuota {
  const LecturaDeCuotaNoDisponible();
  @override
  String get mensaje =>
      'Todavía no podemos mostrarte el monto de tu cuota en la app, '
      'así que no te dejamos pagar a ciegas.';
}

/// 404 del contrato: la cuota no existe o no es de quien pregunta. No se reintenta.
class CuotaNoEncontrada extends _FallaDeCuota {
  const CuotaNoEncontrada();
  @override
  String get mensaje =>
      'No encontramos esa cuota. Revisá tus grupos para ver lo que tenés por pagar.';
}

/// La respuesta no tiene la forma del contrato (falta el pendiente, el monto o la moneda, o
/// vienen mal): es una falla de contrato y se reintenta; nunca se completa con un valor
/// inventado.
class CuotaIlegible extends _FallaDeCuota {
  const CuotaIlegible();
  @override
  String get mensaje =>
      'No pudimos leer tu cuota. Probá de nuevo en un momento.';
}

/// El puerto de la cuota sobre `consultarMiObligacion` y `listarMisObligacionesAbiertas`.
abstract interface class PuertoDeObligaciones {
  Future<ObligacionAbierta> obligacion(String obligacionId);
  Future<List<ObligacionAbierta>> abiertas(String participanteId);
}
