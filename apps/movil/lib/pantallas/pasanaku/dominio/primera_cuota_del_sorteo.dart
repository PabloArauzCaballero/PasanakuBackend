import 'package:aportaya_diseno/errores.dart';
import 'package:dio/dio.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';

/// R-GRP-20 (M-04): el sorteo se compromete con la cuota 1 COBRADA en cada cupo. Si falta,
/// `grupos` responde 422 `AP-CU60-11` con `detalle.cuposPendientes` (los NÚMEROS de cupo,
/// nunca importes). La app conserva esos números para decir quién falta; `errorDeDominio`
/// los perdería porque `ErrorDeApi` solo guarda `detalle.campo`.
///
/// El detalle del grupo todavía no expone este dato antes de intentar sortear
/// (`consultarPrimeraCuota` de `aportes` es solo para `SERVICIO_GRUPOS`): hueco registrado
/// en el REPORTE de EJEC-3 para EJEC-1/2.
class PrimeraCuotaPendiente implements Exception, ErrorPresentable {
  const PrimeraCuotaPendiente({required this.cupos, this.trazaId});

  /// Números de cupo (1..N) sin la cuota 1 acreditada, ordenados.
  final List<int> cupos;

  @override
  final String? trazaId;

  @override
  String get mensaje => mensajeDe('AP-CU60-11', estado: 422);

  @override
  bool get sinConexion => false;
}

/// Traduce una falla del sorteo: `AP-CU60-11` con sus cupos, el resto como siempre.
Object errorDelSorteo(Object falla) {
  if (falla is DioException) {
    final cuerpo = falla.response?.data;
    if (cuerpo is Map && cuerpo['codigo'] == 'AP-CU60-11') {
      final detalle = cuerpo['detalle'];
      final crudos = detalle is Map ? detalle['cuposPendientes'] : null;
      final cupos = [
        for (final c in (crudos is List ? crudos : const <Object?>[]))
          if (c is num) c.toInt(),
      ]..sort();
      return PrimeraCuotaPendiente(
        cupos: cupos,
        trazaId: cuerpo['trazaId'] as String?,
      );
    }
  }
  return errorDeDominio(falla);
}
