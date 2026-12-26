import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';

/// Lo mínimo de Firebase que usa `AvisosPushFirebase`, detrás de una interfaz para
/// poder probar el adaptador sin el SDK nativo (en `flutter test` no hay plataforma).
abstract interface class PasarelaFirebase {
  /// `Firebase.initializeApp()` con la configuración nativa de la plataforma
  /// (`google-services.json` / `GoogleService-Info.plist`). Lanza si no está.
  Future<void> inicializar();

  /// `true` si la persona permitió los avisos (también el permiso provisorio de iOS).
  Future<bool> pedirPermiso();

  Future<String?> token();

  /// El token nuevo cada vez que FCM lo rota.
  Stream<String> get tokensNuevos;

  /// Los `data` de los avisos que la persona tocó con la app viva (en segundo plano).
  Stream<Map<String, Object?>> get toquesConLaAppViva;

  /// Los `data` del aviso que abrió la app desde cerrada, si fue así.
  Future<Map<String, Object?>?> toqueQueAbrioLaApp();
}

/// La pasarela real, sobre `firebase_core` y `firebase_messaging`.
class PasarelaFirebaseReal implements PasarelaFirebase {
  const PasarelaFirebaseReal();

  @override
  Future<void> inicializar() async {
    await Firebase.initializeApp();
  }

  @override
  Future<bool> pedirPermiso() async {
    final ajustes = await FirebaseMessaging.instance.requestPermission();
    return ajustes.authorizationStatus == AuthorizationStatus.authorized ||
        ajustes.authorizationStatus == AuthorizationStatus.provisional;
  }

  // `getToken`/`onTokenRefresh` están deprecados en firebase_messaging 17 a favor de
  // `register()`/`onRegistered`, que entregan el FID para el envío directo. Se usan a
  // propósito: el emisor del backend (PR #642, `ProveedorDePushFcm`) manda por la API
  // HTTP v1 a `message.token`, que es el token de registro de FCM, no el FID. Migrar
  // pide cambiar los dos lados juntos (ver REPORTE.md, decisiones).
  @override
  // ignore: deprecated_member_use
  Future<String?> token() => FirebaseMessaging.instance.getToken();

  @override
  // ignore: deprecated_member_use
  Stream<String> get tokensNuevos => FirebaseMessaging.instance.onTokenRefresh;

  @override
  Stream<Map<String, Object?>> get toquesConLaAppViva =>
      FirebaseMessaging.onMessageOpenedApp.map((mensaje) => mensaje.data);

  @override
  Future<Map<String, Object?>?> toqueQueAbrioLaApp() async =>
      (await FirebaseMessaging.instance.getInitialMessage())?.data;
}
