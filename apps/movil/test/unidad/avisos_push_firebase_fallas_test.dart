import 'package:aportaya_movil/dominio/puertos/registro_de_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/avisos_push_firebase.dart';
import 'package:flutter_test/flutter_test.dart';

import 'dobles_de_avisos_push.dart';

/// `AvisosPushFirebase` contra dobles (regla 65), nivel INVÁLIDO del contrato: lo
/// que el SDK o el backend pueden hacer mal. Ninguno puede tirar la app: todo
/// degrada a "sin push" o deja el registro como `fallaTransitoria`.
void main() {
  test(
    'un aviso sin data.ruta, o con ruta que no es texto, no emite nada',
    () async {
      final pasarela = PasarelaFalsa();
      final avisos = avisosDePrueba(pasarela, RegistroFalso());
      final rutas = <String>[];
      final sub = avisos.toques.listen(rutas.add);
      await vaciarCola();

      pasarela.toquesVivos
        ..add({})
        ..add({'ruta': 42})
        ..add({'ruta': ''})
        ..add({'otra': '/billetera'});
      await vaciarCola();

      expect(rutas, isEmpty);
      await sub.cancel();
      await avisos.cerrar();
    },
  );

  test('el SDK lanza al pedir el token: token nulo, sin crash', () async {
    final registro = RegistroFalso();
    final avisos = avisosDePrueba(
      PasarelaFalsa(fallaAlPedirToken: StateError('SERVICE_NOT_AVAILABLE')),
      registro,
    );
    expect(await avisos.token(), isNull);
    expect(registro.llamadas, isEmpty);
    await avisos.cerrar();
  });

  test('backend 4xx (rechazado): el token se devuelve igual', () async {
    final avisos = avisosDePrueba(
      PasarelaFalsa(),
      RegistroFalso(resultado: ResultadoDeRegistro.rechazado),
    );
    expect(await avisos.token(), tokenSintetico);
    expect(avisos.ultimoRegistro, ResultadoDeRegistro.rechazado);
    await avisos.cerrar();
  });

  test('backend 5xx (lanza): queda fallaTransitoria, sin crash', () async {
    final avisos = avisosDePrueba(
      PasarelaFalsa(),
      RegistroFalso(lanza: Exception('HTTP 503')),
    );
    expect(await avisos.token(), tokenSintetico);
    expect(avisos.ultimoRegistro, ResultadoDeRegistro.fallaTransitoria);
    await avisos.cerrar();
  });

  test(
    'backend que no contesta: vence el plazo y queda fallaTransitoria',
    () async {
      final avisos = avisosDePrueba(
        PasarelaFalsa(),
        RegistroFalso(cuelga: true),
        plazo: plazoCorto,
      );
      expect(await avisos.token(), tokenSintetico);
      expect(avisos.ultimoRegistro, ResultadoDeRegistro.fallaTransitoria);
      await avisos.cerrar();
    },
  );

  test('la inicialización que cuelga vence el plazo y degrada', () async {
    final avisos = AvisosPushFirebase(
      plataforma: 'ios',
      pasarela: PasarelaQueCuelga(),
      registro: RegistroFalso(),
      plazo: plazoCorto,
    );
    expect(await avisos.token(), isNull);
    await avisos.cerrar();
  });
}
