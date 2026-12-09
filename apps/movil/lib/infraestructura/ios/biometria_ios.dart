
import '../android/biometria_android.dart';

/// **Face ID / Touch ID en iOS** (2026-12-09, pedido de Pablo: «entrar con rostro en
/// iOS»). Habla por el mismo `MethodChannel('bo.aportaya/biometria')` y con el mismo
/// contrato que Android; lo atiende `DesbloqueoLocalIos` en `AppDelegate.swift` con
/// `LocalAuthentication` (`.deviceOwnerAuthentication`: Face ID, y el código del
/// teléfono si falla). Sin dependencia nueva: canal propio, como `ProteccionPantalla`.
///
/// Antes era «no soportado» a propósito (H2.S1.M2/M5) porque no había receptor nativo
/// ni decisión de agregar `local_auth`; el receptor propio resuelve las dos cosas.
class BiometriaIos extends BiometriaAndroid {
  BiometriaIos([super.canal]);
}
