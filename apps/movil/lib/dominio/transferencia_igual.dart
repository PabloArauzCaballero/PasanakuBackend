import 'package:aportaya_diseno/errores.dart' show ErrorPresentable;
import 'package:dio/dio.dart' show DioException, Response;

import '../proveedores/idempotencia.dart' show respuestaDelRechazo;
import 'cliente.dart';

/// `AP-CU12-25` (condición 286): hace minutos salió una igual a la misma persona y el servidor no
/// movió nada. No prohíbe: si es otra, se repite con la MISMA clave y la MISMA evidencia, que no
/// se gastó. Por eso no es un rechazo definitivo: no suelta la clave.
class TransferenciaIgual implements Exception, ErrorPresentable {
  const TransferenciaIgual(this._error, this.ejecutadaEn);
  final Object _error;

  /// Cuándo salió la otra, según el servidor.
  final DateTime? ejecutadaEn;

  /// `null` si el error es otro.
  static TransferenciaIgual? desde(Object e) {
    if (respuestaDelRechazo(e)?.codigo != 'AP-CU12-25') return null;
    final cuando = switch (e) {
      DioException(
        response: Response(data: {'detalle': {'ejecutadaEn': final String d}}),
      ) =>
        DateTime.tryParse(d),
      _ => null,
    };
    return TransferenciaIgual(errorDeDominio(e), cuando);
  }

  ErrorPresentable? get _presentable => switch (_error) {
    final ErrorPresentable e => e,
    _ => null,
  };

  @override
  String get mensaje => _presentable?.mensaje ?? '';
  @override
  String? get trazaId => _presentable?.trazaId;
  @override
  bool get sinConexion => false;
}
