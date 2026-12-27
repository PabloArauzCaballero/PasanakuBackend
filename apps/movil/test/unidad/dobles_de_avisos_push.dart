import 'dart:async';

import 'package:aportaya_movil/dominio/puertos/registro_de_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/avisos_push_firebase.dart';
import 'package:aportaya_movil/infraestructura/pasarela_firebase.dart';

/// DOBLES declarados de `AvisosPushFirebase` (regla 65): la pasarela de Firebase (en
/// `flutter test` no hay SDK nativo) y el registro en el backend (el endpoint de alta
/// de token todavía no existe). Nada de esto prueba la entrega real en un dispositivo.
///
/// Los tokens son sintéticos (`token-sintetico-…`), no de FCM.
const tokenSintetico = 'token-sintetico-de-prueba-1';
const tokenSinteticoRotado = 'token-sintetico-de-prueba-2';
const plazoCorto = Duration(milliseconds: 50);

/// Doble de la pasarela de Firebase.
class PasarelaFalsa implements PasarelaFirebase {
  PasarelaFalsa({
    this.fallaAlInicializar,
    this.permiso = true,
    this.tokenInicial = tokenSintetico,
    this.fallaAlPedirToken,
    this.tocoParaAbrir,
  });

  final Object? fallaAlInicializar;
  final bool permiso;
  final String? tokenInicial;
  final Object? fallaAlPedirToken;
  final Map<String, Object?>? tocoParaAbrir;

  final rotaciones = StreamController<String>.broadcast();
  final toquesVivos = StreamController<Map<String, Object?>>.broadcast();
  int inicializaciones = 0;
  int pedidosDePermiso = 0;

  @override
  Future<void> inicializar() async {
    inicializaciones++;
    final falla = fallaAlInicializar;
    if (falla != null) throw falla;
  }

  @override
  Future<bool> pedirPermiso() async {
    pedidosDePermiso++;
    return permiso;
  }

  @override
  Future<String?> token() async {
    final falla = fallaAlPedirToken;
    if (falla != null) throw falla;
    return tokenInicial;
  }

  @override
  Stream<String> get tokensNuevos => rotaciones.stream;

  @override
  Stream<Map<String, Object?>> get toquesConLaAppViva => toquesVivos.stream;

  @override
  Future<Map<String, Object?>?> toqueQueAbrioLaApp() async => tocoParaAbrir;
}

/// Una pasarela cuya inicialización no termina nunca (SDK colgado).
class PasarelaQueCuelga extends PasarelaFalsa {
  @override
  Future<void> inicializar() => Completer<void>().future;
}

/// Doble del backend: contesta lo que se le pida, lanza, o no contesta nunca.
class RegistroFalso implements RegistroDeDispositivo {
  RegistroFalso({
    this.resultado = ResultadoDeRegistro.registrado,
    this.lanza,
    this.cuelga = false,
  });

  final ResultadoDeRegistro resultado;
  final Object? lanza;
  final bool cuelga;
  final llamadas = <(String, String)>[];

  @override
  Future<ResultadoDeRegistro> registrar({
    required String token,
    required String plataforma,
  }) {
    llamadas.add((token, plataforma));
    if (cuelga) return Completer<ResultadoDeRegistro>().future;
    final error = lanza;
    if (error != null) return Future.error(error);
    return Future.value(resultado);
  }
}

AvisosPushFirebase avisosDePrueba(
  PasarelaFirebase pasarela,
  RegistroDeDispositivo registro, {
  Duration plazo = const Duration(seconds: 2),
}) => AvisosPushFirebase(
  plataforma: 'android',
  pasarela: pasarela,
  registro: registro,
  plazo: plazo,
);

Future<void> vaciarCola() => Future<void>.delayed(Duration.zero);
