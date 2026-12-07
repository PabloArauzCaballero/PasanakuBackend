import 'dart:typed_data';

import 'package:aportaya_movil/dominio/puertos/registro_de_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/avisos_push_sin_soporte.dart';
import 'package:aportaya_movil/infraestructura/registro_de_dispositivo_notificaciones.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import 'dobles_de_avisos_push.dart';

/// `AvisosPushFirebase` contra dobles (regla 65), niveles CORRECTO y LÍMITE del
/// contrato. El nivel INVÁLIDO está en `avisos_push_firebase_fallas_test.dart`.
void main() {
  group('correcto', () {
    test('con permiso, devuelve el token y lo registra una vez', () async {
      final pasarela = PasarelaFalsa();
      final registro = RegistroFalso();
      final avisos = avisosDePrueba(pasarela, registro);

      expect(await avisos.token(), tokenSintetico);
      expect(registro.llamadas, [(tokenSintetico, 'android')]);
      expect(avisos.ultimoRegistro, ResultadoDeRegistro.registrado);
      expect(pasarela.inicializaciones, 1);
      await avisos.cerrar();
    });

    test('el toque con la app viva emite la ruta de data.ruta', () async {
      final pasarela = PasarelaFalsa();
      final avisos = avisosDePrueba(pasarela, RegistroFalso());
      final rutas = <String>[];
      final sub = avisos.toques.listen(rutas.add);
      await vaciarCola();

      pasarela.toquesVivos.add({'ruta': '/conversaciones', 'envioId': 'x'});
      await vaciarCola();

      expect(rutas, ['/conversaciones']);
      await sub.cancel();
      await avisos.cerrar();
    });

    test(
      'el aviso que abrió la app desde cerrada llega sin pedir permiso',
      () async {
        final pasarela = PasarelaFalsa(tocoParaAbrir: {'ruta': '/billetera'});
        final avisos = avisosDePrueba(pasarela, RegistroFalso());
        final rutas = <String>[];
        final sub = avisos.toques.listen(rutas.add);
        await vaciarCola();
        await vaciarCola();

        expect(rutas, ['/billetera']);
        expect(pasarela.pedidosDePermiso, 0);
        await sub.cancel();
        await avisos.cerrar();
      },
    );
  });

  group('límite', () {
    test('al rotar el token se registra el nuevo', () async {
      final pasarela = PasarelaFalsa();
      final registro = RegistroFalso();
      final avisos = avisosDePrueba(pasarela, registro);

      await avisos.token();
      pasarela.rotaciones.add(tokenSinteticoRotado);
      await vaciarCola();
      await vaciarCola();

      expect(registro.llamadas, [
        (tokenSintetico, 'android'),
        (tokenSinteticoRotado, 'android'),
      ]);
      await avisos.cerrar();
    });

    test(
      'pedir el token dos veces no duplica la escucha de rotación',
      () async {
        final pasarela = PasarelaFalsa();
        final registro = RegistroFalso();
        final avisos = avisosDePrueba(pasarela, registro);

        await avisos.token();
        await avisos.token();
        registro.llamadas.clear();
        pasarela.rotaciones.add(tokenSinteticoRotado);
        await vaciarCola();
        await vaciarCola();

        expect(registro.llamadas, [(tokenSinteticoRotado, 'android')]);
        expect(pasarela.inicializaciones, 1);
        await avisos.cerrar();
      },
    );

    test('permiso denegado: token nulo y no registra nada', () async {
      final registro = RegistroFalso();
      final avisos = avisosDePrueba(PasarelaFalsa(permiso: false), registro);

      expect(await avisos.token(), isNull);
      expect(registro.llamadas, isEmpty);
      expect(avisos.ultimoRegistro, isNull);
      await avisos.cerrar();
    });

    test(
      'sin archivo de configuración (initializeApp lanza): token nulo, toques mudo',
      () async {
        final pasarela = PasarelaFalsa(
          fallaAlInicializar: Exception(
            '[core/not-initialized] sin archivo de configuración',
          ),
        );
        final registro = RegistroFalso();
        final avisos = avisosDePrueba(pasarela, registro);
        final rutas = <String>[];
        final sub = avisos.toques.listen(rutas.add);

        expect(await avisos.token(), isNull);
        expect(pasarela.pedidosDePermiso, 0);
        expect(registro.llamadas, isEmpty);
        expect(rutas, isEmpty);
        await sub.cancel();
        await avisos.cerrar();
      },
    );

    test('FCM sin token (null o vacío): token nulo y sin registro', () async {
      for (final vacio in [null, '']) {
        final registro = RegistroFalso();
        final avisos = avisosDePrueba(
          PasarelaFalsa(tokenInicial: vacio),
          registro,
        );
        expect(await avisos.token(), isNull);
        expect(registro.llamadas, isEmpty);
        await avisos.cerrar();
      }
    });

    test(
      'con el adaptador real sobre el cliente generado: el token queda registrado en el backend',
      () async {
        final transporte = _TransporteDelAlta();
        final dio = Dio(BaseOptions(baseUrl: 'https://api.pruebas.test/api/v1'))
          ..httpClientAdapter = transporte;
        final avisos = avisosDePrueba(
          PasarelaFalsa(),
          RegistroDeDispositivoNotificaciones(() => dio),
        );
        expect(await avisos.token(), tokenSintetico);
        expect(avisos.ultimoRegistro, ResultadoDeRegistro.registrado);
        expect(transporte.pedidos, ['PUT /api/v1/notificaciones/canal-push']);
        await avisos.cerrar();
      },
    );

    test('la web espejo no tiene push: token nulo y toques mudo', () async {
      final avisos = AvisosPushSinSoporte();
      final rutas = <String>[];
      final sub = avisos.toques.listen(rutas.add);
      expect(await avisos.token(), isNull);
      await vaciarCola();
      expect(rutas, isEmpty);
      await sub.cancel();
    });
  });
}

/// DOBLE declarado del transporte HTTP (regla 65): contesta 200 al alta del canal push.
class _TransporteDelAlta implements HttpClientAdapter {
  final pedidos = <String>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    pedidos.add('${options.method} ${options.uri.path}');
    return ResponseBody.fromString(
      '{"id":"11111111-1111-4111-8111-111111111111","plataforma":"ANDROID","estado":"ACTIVO"}',
      200,
      headers: {
        Headers.contentTypeHeader: ['application/json'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}
