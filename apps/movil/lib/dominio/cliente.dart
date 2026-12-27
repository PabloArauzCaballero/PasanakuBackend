import '../proveedores/pagos_de_prueba.dart';
import 'dart:convert';
import 'dart:math';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart' show kReleaseMode;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/errores.dart';
import '../proveedores/sesion.dart';
import 'configuracion.dart';
import 'diagnostico_api.dart';
import 'refrescador.dart';

export 'refrescador.dart';

part 'traduccion_de_errores.dart';

/// **Una sola base URL: el gateway.** El prefijo enruta al servicio; la app no
/// conoce catorce direcciones.
///
/// **Ya no hay valor por omisión** (H3.S3.M2 / H5.S3.M2): tenía
/// `http://localhost/api/v1`, y en un build de release sin
/// `--dart-define=API=...` ese valor es **el propio teléfono de quien instaló la
/// app** — el mismo hallazgo que los `gateway.ts` de backoffice y web. Ahora, sin el
/// define, `resultadoGateway.valida` es `false` y no hay URL: `main.dart` muestra la
/// pantalla de bloqueo (`pantallas/arranque/pantalla_configuracion_invalida.dart`) en
/// vez de construir `AppAportaYa`, así que `dioProvider` nunca llega a leerse
/// (Riverpod es perezoso: un provider que nadie lee, no se crea).
///
/// El simulado (Prism) sigue disponible para pruebas de contrato en debug/profile:
/// `--dart-define=API=http://localhost:4010/api/v1`. Desde el emulador de Android la
/// máquina anfitriona es `10.0.2.2`; desde un teléfono real, la IP de la red local —
/// ver `docs/entregables/defines-por-plataforma.md`.
const String _apiCruda = String.fromEnvironment('API');

/// Los hosts propios compilados (D-A6, Q-J4): infra los carga en el despliegue con
/// `--dart-define=HOSTS_PERMITIDOS=api.aportaya.bo,otro.host`. Vacío en debug: ahí
/// `validarGateway` admite loopback sin necesitar la lista.
const String _hostsPermitidosCrudo = String.fromEnvironment('HOSTS_PERMITIDOS');

final List<String> hostsPermitidosGateway = _hostsPermitidosCrudo.isEmpty
    ? const []
    : _hostsPermitidosCrudo.split(',');

/// El resultado completo de validar la configuración de arranque — `main.dart` lo lee
/// antes de decidir si construye `AppAportaYa` o la pantalla de bloqueo.
final ResultadoValidacionGateway resultadoGateway = validarGateway(
  _apiCruda.isEmpty ? null : _apiCruda,
  release: kReleaseMode,
  hostsPermitidos: hostsPermitidosGateway,
  pagosDePrueba: const bool.fromEnvironment('PAGOS_DE_PRUEBA'),
);

/// `null` cuando la configuración es inválida — nunca un valor por omisión que apunte
/// a algún host.
String? get baseDelGateway => resultadoGateway.url;

/// La única salida a la red de la app. Ningún widget crea un `Dio`.
///
/// Si `baseDelGateway` es `null` este provider no debería leerse nunca: `main.dart`
/// ya cortó antes de construir el árbol que lo necesita. Si por algún camino nuevo
/// se leyera igual, lanza en vez de crear un cliente apuntando a ningún lado —
/// fail-fast, no un cliente roto en silencio.
final dioProvider = Provider<Dio>((ref) {
  final base = baseDelGateway;
  if (base == null) {
    throw StateError(
      'dioProvider leído con configuración de gateway inválida '
      '(${resultadoGateway.motivo}). No se crea el cliente HTTP.',
    );
  }
  final dio = Dio(
    BaseOptions(
      baseUrl: base,
      connectTimeout: const Duration(seconds: 8),
      receiveTimeout: const Duration(seconds: 12),
      headers: {'Accept': 'application/json'},
    ),
  );
  instalarInterceptores(dio, ref.read(sesionProvider));
  return dio;
});

/// Los mismos interceptores en la app y en las pruebas: lo que se prueba es la
/// traducción de errores y la traza reales, no un doble.
void instalarInterceptores(Dio dio, Sesion sesion) {
  // Mismo transporte (adaptador) que `dio` — así las pruebas que instalan un
  // adaptador simulado en `dio` también cubren el refresco — pero SIN sus
  // interceptores: `_TrazaYSesion` no debe reentrar sobre su propio refresco.
  // R-B-01: con los mismos plazos que `dio`; sin plazo, un refresco que se colgaba
  // al volver de segundo plano dejaba la pantalla esperando para siempre.
  final dioDeRefresco = Dio(
    BaseOptions(
      baseUrl: dio.options.baseUrl,
      connectTimeout: dio.options.connectTimeout,
      receiveTimeout: dio.options.receiveTimeout,
    ),
  )..httpClientAdapter = dio.httpClientAdapter;
  final refrescador = Refrescador(sesion, dioDeRefresco);
  dio.interceptors.add(_TrazaYSesion(sesion, dio, refrescador));
  dio.interceptors.add(_TraduccionDeErrores());
}

/// `x-request-id` en cada petición, bearer desde el almacén seguro, y **un** refresco
/// compartido (single-flight, `Refrescador`) con **un** reintento por petición. Si
/// falla, sesión cerrada, no bucle.
class _TrazaYSesion extends Interceptor {
  _TrazaYSesion(this._sesion, this._dio, this._refrescador);
  final Sesion _sesion;
  final Dio _dio;
  final Refrescador _refrescador;

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    options.headers['x-request-id'] ??= _traza();
    // H4 (CORR-B): sin sesión no se habla con el servidor como si hubiera una. Un
    // token que quedó en el almacén (llavero que no se pudo leer al arrancar, una
    // instalación anterior) hacía que las rutas públicas del alta respondieran 401
    // y el alta quedara sin salida. Con la sesión activa, o todavía sin hidratar,
    // nada cambia.
    if (_sesion.estado != EstadoDeSesion.anonima) {
      final token = await _sesion.tokenDeAcceso();
      if (token != null) options.headers['Authorization'] = 'Bearer $token';
    }
    handler.next(options);
  }

  @override
  Future<void> onError(
    DioException err,
    ErrorInterceptorHandler handler,
  ) async {
    // Cerrar sesión ya tiene un plazo total propio y nunca debe renovar el token
    // que precisamente intenta revocar.
    if (err.requestOptions.path == '/sesion') return handler.next(err);
    final yaReintentada = err.requestOptions.extra['reintentada'] == true;
    if (err.response?.statusCode != 401 || yaReintentada) {
      return handler.next(err);
    }
    // Sin sesión no hay nada que refrescar: refrescar con un token sobrante podría
    // incluso guardar credenciales nuevas sin que nadie haya ingresado.
    if (_sesion.estado == EstadoDeSesion.anonima) return handler.next(err);
    final refresco = await _refrescador.intentar();
    if (refresco == ResultadoDeRefresco.sinRespuesta) {
      // R-B-01: sin respuesta del refresco la sesión no se cierra. Era la salida
      // «Tu sesión se cerró» en medio de la verificación, con la red del celular
      // cortada: la pantalla recibe un error de red y puede reintentar.
      return handler.next(
        DioException(
          requestOptions: err.requestOptions,
          type: DioExceptionType.connectionError,
        ),
      );
    }
    if (refresco == ResultadoDeRefresco.rechazado) {
      await _sesion.cerrar(motivo: MotivoDeSalida.cerrada);
      return handler.next(err);
    }
    final opciones = err.requestOptions..extra['reintentada'] = true;
    try {
      handler.resolve(await _dio.fetch(opciones));
    } on DioException catch (e) {
      if (e.response?.statusCode == 401) {
        await _sesion.cerrar(motivo: MotivoDeSalida.cerrada);
      }
      handler.next(e);
    }
  }
}

String _traza() {
  final r = Random();
  return List.generate(
    16,
    (_) => r.nextInt(256).toRadixString(16).padLeft(2, '0'),
  ).join();
}

/// Desenvuelve el `DioException` para que la pantalla vea `ErrorDeApi` o `ErrorDeRed`.
Object errorDeDominio(Object e) =>
    e is DioException && e.error != null ? e.error! : e;
