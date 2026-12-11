import 'package:flutter/foundation.dart' show kReleaseMode;
import 'package:flutter/services.dart';

import '../../dominio/puertos/proteccion_pantalla.dart';

/// `--dart-define=CAPTURAS_PERMITIDAS=true`: SOLO para builds de prueba (debug/profile), para que las
/// capturas de `scripts/verificar_en_telefono.sh` no salgan negras. En release se ignora (regla 90).
const bool _capturasPermitidasCompilado = bool.fromEnvironment(
  'CAPTURAS_PERMITIDAS',
);

/// `true` solo si el define está puesto Y el build NO es release: en producción FLAG_SECURE siempre se activa.
bool capturasPermitidasEnBuild({required bool define, required bool release}) =>
    define && !release;

/// `FLAG_SECURE` es de la API de Android y no pide ningún paquete de pub: el canal
/// lo atiende `MainActivity.kt` llamando a `window.addFlags` / `clearFlags`.
class ProteccionPantallaAndroid implements ProteccionPantalla {
  ProteccionPantallaAndroid([MethodChannel? canal, bool? capturasPermitidas])
    : _canal = canal ?? const MethodChannel('bo.aportaya/proteccion_pantalla'),
      _capturasPermitidas =
          capturasPermitidas ??
          capturasPermitidasEnBuild(
            define: _capturasPermitidasCompilado,
            release: kReleaseMode,
          );

  final MethodChannel _canal;
  final bool _capturasPermitidas;

  @override
  Future<void> activar() async {
    if (_capturasPermitidas) return;
    try {
      await _canal.invokeMethod<void>('activar');
    } on MissingPluginException {
      // No hay plataforma detrás (prueba de widget): sin efecto, no falla.
    }
  }

  @override
  Future<void> desactivar() async {
    try {
      await _canal.invokeMethod<void>('desactivar');
    } on MissingPluginException {
      // idem
    }
  }
}
