import 'package:aportaya_diseno/errores.dart';

import '../../cobro/dominio/mi_cobro.dart' show Importe;

/// Una cuota que la persona tiene que pagar (UX-M-01/M-02). Tipo propio de la app porque la
/// LECTURA no existe en `aportes.yaml`: `EstadoDelParticipante` no trae `obligacionId`, monto
/// ni vencimiento. La forma sale del contrato de consumidor propuesto por EJEC-3
/// (`docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/contrato-propuesto-obligaciones.yaml`)
/// y copia las columnas de `aportes.obligacion_aporte`.
///
/// El monto es el que el SERVIDOR cobra (`saldo_pendiente`) con su moneda: nunca un número
/// tomado de la URL (reglas 91.1.5 y 90.2.2).
class ObligacionAbierta {
  const ObligacionAbierta({
    required this.obligacionId,
    required this.grupoId,
    required this.pendiente,
    required this.estado,
    this.nombreDelGrupo,
    this.vence,
  });
  final String obligacionId;
  final String grupoId;
  final String? nombreDelGrupo;

  /// Lo que falta pagar de esta cuota.
  final Importe pendiente;

  /// `PENDIENTE`, `VENCIDO`, `PAGADO_PARCIAL`, `PAGADO`… tal como lo guarda `obligacion_aporte`.
  final String estado;

  /// Fecha de calendario (`AAAA-MM-DD`) del vencimiento.
  final String? vence;

  bool get pagada =>
      estado == 'PAGADO' || RegExp(r'^0+(\.0+)?$').hasMatch(pendiente.monto);
}

/// La lectura de la cuota todavía no existe en el servidor (la ruta responde AP-VAL-05).
class LecturaDeCuotaNoDisponible implements Exception, ErrorPresentable {
  const LecturaDeCuotaNoDisponible();

  @override
  String get mensaje =>
      'Todavía no podemos mostrarte el monto de tu cuota en la app, '
      'así que no te dejamos pagar a ciegas.';

  @override
  String? get trazaId => null;

  @override
  bool get sinConexion => false;
}

/// El puerto de la cuota. `obligacion` y `abiertas` son lecturas PROPUESTAS.
abstract interface class PuertoDeObligaciones {
  Future<ObligacionAbierta> obligacion(String obligacionId);
  Future<List<ObligacionAbierta>> abiertas(String participanteId);
}
