import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';

import '../dominio/puertos/avisos_push.dart';
import '../dominio/puertos/registro_de_dispositivo.dart';

/// La clave de `data` que trae la pantalla a abrir. La fija el emisor del backend
/// (`EnrutadorDePush`, PR #642: `"ruta" -> "/conversaciones"`). Lo que llegue acá se
/// trata como no confiable: `navegacion/ruta_del_aviso.dart` decide si es un destino
/// de la casa.
const claveDeRutaDelAviso = 'ruta';

/// Lo mínimo de Firebase que usa [AvisosPushFirebase], detrás de una interfaz para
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

/// **`AvisosPush` sobre Firebase Cloud Messaging**, para Android y para iOS.
///
/// Todo fallo degrada, nunca rompe: sin `google-services.json` /
/// `GoogleService-Info.plist` (CI sin secreto, otra máquina), sin Google Play
/// Services, con el permiso denegado o con el SDK lanzando, [token] devuelve `null`
/// y [toques] no emite — exactamente el "sin push, la bandeja alcanza" que ya
/// declara el puerto (ADR-035).
///
/// Con token, se lo registra en el backend por [RegistroDeDispositivo] y se lo vuelve
/// a registrar cada vez que FCM lo rota. **El token nunca se loguea** (regla 90.2.1):
/// este archivo no escribe a ningún log.
class AvisosPushFirebase implements AvisosPush {
  AvisosPushFirebase({
    required this.plataforma,
    this._pasarela = const PasarelaFirebaseReal(),
    required this._registro,
    this.plazo = const Duration(seconds: 10),
  });

  /// `android` o `ios`: viaja con el token para que el backend sepa por dónde mandar.
  final String plataforma;

  /// Tope para pedir permiso, pedir el token y registrarlo en el backend.
  final Duration plazo;

  final PasarelaFirebase _pasarela;
  final RegistroDeDispositivo _registro;
  final _toques = StreamController<String>.broadcast();
  final _campanas = StreamController<String>.broadcast();

  Future<bool>? _inicio;
  StreamSubscription<String>? _refresco;
  StreamSubscription<Map<String, Object?>>? _toquesVivos;
  ResultadoDeRegistro? _ultimoRegistro;

  /// Lo que contestó el último registro en el backend (`null` si no hubo ninguno).
  ResultadoDeRegistro? get ultimoRegistro => _ultimoRegistro;

  @override
  Future<String?> token() async {
    if (!await _iniciar()) return null;
    try {
      final permitido = await _pasarela.pedirPermiso().timeout(plazo);
      if (!permitido) return null;
      final token = await _pasarela.token().timeout(plazo);
      if (token == null || token.isEmpty) return null;
      await _registrar(token);
      _refresco ??= _pasarela.tokensNuevos.listen((nuevo) {
        if (nuevo.isNotEmpty) unawaited(_registrar(nuevo));
      }, onError: (Object _) {});
      return token;
    } catch (_) {
      return null;
    }
  }

  /// Suscribirse ya inicializa Firebase (sin pedir permiso): el toque que abrió la app
  /// desde cerrada tiene que llegar aunque todavía no haya sesión.
  @override
  Stream<String> get toques {
    unawaited(_iniciar());
    return _toques.stream;
  }

  @override
  Stream<String> get campanasTocadas {
    unawaited(_iniciar());
    return _campanas.stream;
  }

  /// Corta las suscripciones al SDK. La app real no lo llama (el adaptador vive lo que
  /// vive el proceso); existe para las pruebas.
  Future<void> cerrar() async {
    await _refresco?.cancel();
    await _toquesVivos?.cancel();
    await _toques.close();
    await _campanas.close();
  }

  Future<bool> _iniciar() => _inicio ??= _inicializar();

  Future<bool> _inicializar() async {
    try {
      // Sin `.timeout` a propósito: nadie espera este futuro en un camino de la
      // interfaz (los llamadores no lo esperan), así que un SDK colgado solo deja la app
      // sin push. Un temporizador acá quedaría vivo en cada prueba widget que arma la
      // app real, donde el canal nativo de Firebase nunca contesta.
      await _pasarela.inicializar();
    } catch (_) {
      // Sin configuración de Firebase o SDK caído: la app sigue sin push.
      return false;
    }
    _toquesVivos = _pasarela.toquesConLaAppViva.listen(
      _alTocar,
      onError: (Object _) {},
    );
    try {
      final inicial = await _pasarela.toqueQueAbrioLaApp().timeout(plazo);
      if (inicial != null) _alTocar(inicial);
    } catch (_) {
      // Sin aviso inicial legible: no hay nada que abrir.
    }
    return true;
  }

  void _alTocar(Map<String, Object?> datos) {
    final ruta = datos[claveDeRutaDelAviso];
    if (ruta is String && ruta.isNotEmpty && !_toques.isClosed) {
      _toques.add(ruta);
    }
    // `CU181EnviarCampanaPush` marca así los avisos comerciales; los de la cuenta no se miden.
    final envio = datos['envioId'];
    if (datos['tipo'] == 'campana' && envio is String && !_campanas.isClosed) {
      _campanas.add(envio);
    }
  }

  Future<void> _registrar(String token) async {
    try {
      _ultimoRegistro = await _registro
          .registrar(token: token, plataforma: plataforma)
          .timeout(plazo);
    } catch (_) {
      _ultimoRegistro = ResultadoDeRegistro.fallaTransitoria;
    }
  }
}
