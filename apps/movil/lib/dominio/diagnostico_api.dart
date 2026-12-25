import 'package:flutter/foundation.dart'
    show debugPrint, kDebugMode, kProfileMode;

/// Debug y profile: el profile es el modo de las corridas de rendimiento en teléfono y, sin esto, un login que
/// no llega a la billetera no deja ni una línea en el log (dec11 lote21, H1.S2.M2). Release nunca.
bool get _diagnosticoActivo => kDebugMode || kProfileMode;

/// Registra solo datos seguros para correlacionar rechazos API en builds debug.
void registrarRechazoApi({
  required String metodo,
  required String ruta,
  required int estado,
  required String codigo,
  required String traza,
}) {
  if (!_diagnosticoActivo) return;
  // debugPrint llega a flutter attach/logcat; developer.log queda solo en DevTools.
  debugPrint(
    'API rechazo $metodo ${_rutaSegura(ruta)} HTTP $estado codigo=$codigo '
    'traza=${traza.isEmpty ? "sin-traza" : traza}',
  );
}

/// El aviso no contiene credenciales ni identificadores y solo sale en debug.
void registrarAvisoRefrescoAusente() {
  if (!_diagnosticoActivo) return;
  debugPrint('El servidor no entregó tokenRefresco para la sesión móvil.');
}

/// Nunca registra query params ni IDs dinámicos de cuentas o grupos.
String _rutaSegura(String path) {
  if (path == '/billetera/cuentas/propia' || path == '/sesiones') return path;
  for (final recurso in ['saldo', 'movimientos', 'extracto']) {
    if (RegExp('^/billetera/[^/]+/$recurso\$').hasMatch(path)) {
      return '/billetera/{cuentaId}/$recurso';
    }
  }
  if (path == '/grupos' || path.startsWith('/grupos/')) return '/grupos/{ruta}';
  return '<ruta-omitida>';
}

/// Llegó un enlace externo al enrutador (en frío o con la app abierta). Solo el esquema y
/// el host: el resto del enlace de invitación lleva un secreto. Sirve para saber, en el
/// log del simulador, si el enlace llegó a Flutter y cuándo (intermitente de iOS, F12.1).
void registrarEnlaceRecibido(Uri uri) {
  if (!_diagnosticoActivo) return;
  debugPrint('Enlace recibido por el enrutador: ${uri.scheme}://${uri.host}');
}
