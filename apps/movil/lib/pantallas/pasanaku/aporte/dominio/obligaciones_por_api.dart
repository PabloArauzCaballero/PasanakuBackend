import 'package:dio/dio.dart';

import '../../../../dominio/cliente.dart';
import '../../../../dominio/errores.dart';
import '../../cobro/dominio/mi_cobro.dart' show Importe;
import 'obligacion_abierta.dart';

/// El adaptador real sobre `aportes`, con las rutas PROPUESTAS. Cuando el gateway contesta que
/// la ruta no existe (`AP-VAL-05`), se dice eso y no «no tenés cuotas».
class ObligacionesPorApi implements PuertoDeObligaciones {
  ObligacionesPorApi(this._dio);
  final Dio _dio;

  Future<T> _leer<T>(String ruta, T Function(Object? json) mapear) async {
    try {
      final r = await _dio.get<Object?>(ruta);
      return mapear(r.data);
    } catch (falla) {
      final error = errorDeDominio(falla);
      if (error is ErrorDeApi &&
          (error.codigo == 'AP-VAL-05' || error.estado == 405)) {
        throw const LecturaDeCuotaNoDisponible();
      }
      throw error;
    }
  }

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) => _leer(
    '/aportes/obligaciones/$obligacionId',
    (j) => obligacionDesdeJson((j as Map).cast<String, dynamic>()),
  );

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) => _leer(
    '/aportes/participantes/$participanteId/obligaciones-abiertas',
    (j) => [
      for (final o in (j as List? ?? const []))
        obligacionDesdeJson((o as Map).cast<String, dynamic>()),
    ],
  );
}

ObligacionAbierta obligacionDesdeJson(Map<String, dynamic> j) {
  final p = (j['pendiente'] as Map?) ?? const {};
  return ObligacionAbierta(
    obligacionId: '${j['obligacionId']}',
    grupoId: '${j['grupoId']}',
    nombreDelGrupo: j['nombreDelGrupo'] as String?,
    pendiente: Importe(
      monto: '${p['monto'] ?? '0.00'}',
      moneda: '${p['moneda'] ?? 'BOB'}',
    ),
    estado: '${j['estado']}',
    vence: j['vence'] as String?,
  );
}
