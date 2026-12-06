import 'package:aportaya_movil/dominio/puertos/registro_de_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/avisos_push_sin_soporte.dart';
import 'package:aportaya_movil/infraestructura/registro_de_dispositivo_sin_endpoint.dart';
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
      'el endpoint de alta no existe: el token se obtiene y queda sinEndpoint',
      () async {
        final avisos = avisosDePrueba(
          PasarelaFalsa(),
          const RegistroDeDispositivoSinEndpoint(),
        );
        expect(await avisos.token(), tokenSintetico);
        expect(avisos.ultimoRegistro, ResultadoDeRegistro.sinEndpoint);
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
