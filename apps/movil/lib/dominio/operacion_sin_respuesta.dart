import 'package:aportaya_diseno/errores.dart' show ErrorPresentable;

import '../proveedores/idempotencia.dart';
import 'cliente.dart';
import 'rechazos_definitivos.dart';

/// No se sabe si la operación se hizo. Lleva adentro el error que lo causó.
class ErrorEnDuda implements Exception, ErrorPresentable {
  const ErrorEnDuda(this.causa);
  final Object causa;

  ErrorPresentable? get _presentable => switch (causa) {
    final ErrorPresentable e => e,
    _ => null,
  };

  @override
  String get mensaje => _presentable?.mensaje ?? '';

  @override
  String? get trazaId => _presentable?.trazaId;

  @override
  bool get sinConexion => _presentable?.sinConexion ?? false;
}

/// El error de una operación con plata, diciendo si deja en duda el resultado.
///
/// Una vez [yaEnDuda], solo un rechazo definitivo la resuelve: una sesión vencida o un «probá más
/// tarde» no dicen nada del intento anterior. En el primer intento, en cambio, esos rechazos son
/// anteriores a ejecutar y se cuentan como lo que son.
Object errorDeOperacion(Object e, {required bool yaEnDuda}) {
  final error = errorDeDominio(e);
  if (esRechazoDefinitivo(e)) return error;
  if (!yaEnDuda && _noLlegoAEjecutarse(e)) return error;
  return ErrorEnDuda(error);
}

bool _noLlegoAEjecutarse(Object e) {
  final r = respuestaDelRechazo(e);
  return r != null &&
      (const {401, 403, 429}.contains(r.estado) ||
          (r.estado == 422 && codigosQueNoResuelven.contains(r.codigo)));
}
