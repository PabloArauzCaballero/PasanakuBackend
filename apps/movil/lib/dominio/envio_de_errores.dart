import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'registro_de_errores.dart';

/// El registro de esta ejecución. Nulo en las pruebas y sin gateway: lo pone `main.dart`.
final registroDeErroresProvider = Provider<RegistroDeErrores?>((_) => null);

/// La pantalla sale de la ruta **como está declarada** (`/grupos/:id`), no de la que se abrió.
extension SeguirLaRuta on RegistroDeErrores {
  void seguir(GoRouter? Function() enrutador) =>
      pantalla = () => enrutador()?.state.fullPath ?? '/arranque';
}

/// La versión compilada, con `--dart-define=VERSION_APP=…`. Sin ella se dice que no se sabe.
const String _version = String.fromEnvironment(
  'VERSION_APP',
  defaultValue: 'sin-version',
);

/// Dónde corre la app. Nulo donde no se distribuye (las pruebas, un escritorio): ahí no se manda.
@visibleForTesting
String? superficieDe({required bool web, required TargetPlatform plataforma}) =>
    web
    ? 'APP_WEB'
    : switch (plataforma) {
        TargetPlatform.android => 'APP_ANDROID',
        TargetPlatform.iOS => 'APP_IOS',
        _ => null,
      };

/// Manda los errores a `auditoria`. Con un cliente propio y sin interceptores a propósito: no viaja
/// la sesión de la persona, y un fallo acá no dispara un refresco ni vuelve a entrar como error.
Future<void> Function(ErrorParaRegistrar) envioDeErrores({
  required String base,
  HttpClientAdapter? adaptador,
  String? superficie,
}) {
  final donde =
      superficie ??
      superficieDe(web: kIsWeb, plataforma: defaultTargetPlatform);
  final sesionId = nuevaSesionDeErrores();
  final dio = Dio(
    BaseOptions(
      baseUrl: base,
      connectTimeout: const Duration(seconds: 8),
      sendTimeout: kIsWeb ? null : const Duration(seconds: 8),
      receiveTimeout: const Duration(seconds: 8),
    ),
  );
  if (adaptador != null) dio.httpClientAdapter = adaptador;
  return (e) async {
    if (donde == null) return;
    await dio.post<void>(
      '/plataforma/errores-de-cliente',
      data: e.aJson(
        superficie: donde,
        version: _version,
        plataforma: kIsWeb ? 'Web' : defaultTargetPlatform.name,
        sesionId: sesionId,
      ),
    );
  };
}

/// Conecta los dos lugares por donde Flutter avisa un error sin atrapar: los del marco y los
/// asíncronos (https://docs.flutter.dev/testing/errors). Los dos siguen haciendo lo de siempre.
void escucharErrores(RegistroDeErrores registro) {
  final delMarco = FlutterError.onError;
  FlutterError.onError = (detalle) {
    delMarco?.call(detalle);
    // `silent` son los que el marco considera esperables, como una imagen que no cargó.
    if (!detalle.silent) registro.anotar(detalle.exception, detalle.stack);
  };
  final deLaPlataforma = PlatformDispatcher.instance.onError;
  PlatformDispatcher.instance.onError = (error, pila) {
    registro.anotar(error, pila);
    return deLaPlataforma?.call(error, pila) ?? false;
  };
}
