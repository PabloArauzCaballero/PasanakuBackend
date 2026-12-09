import 'package:fake_async/fake_async.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart';

import '../comun.dart';

const orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';
final _ahora = DateTime.utc(2026, 12, 9, 12, 0, 0);

Map<String, dynamic> _cuerpo(
  String estado, {
  Duration vence = const Duration(minutes: 5),
}) => {
  ...Map<String, dynamic>.from(
    ejemplo('nucleo-financiero', 'verRecarga', 'ok')['cuerpo'] as Map,
  ),
  'estado': estado,
  'expiraEn': _ahora.add(vence).toIso8601String(),
};

/// H5.S1.M4 · el seguimiento pregunta con espera creciente (2, 5, 10 s), se corta al llegar a
/// un estado final, al vencer o al salir, y se reanuda al volver. Tiempo simulado con `fakeAsync`.
void main() {
  late List<DateTime> consultas;
  late DateTime reloj;

  ProviderContainer montar(
    DioAdapter adaptador,
    Dio dio,
    List<Map<String, dynamic>> respuestas,
  ) {
    consultas = [];
    reloj = _ahora;
    var i = 0;
    // El doble responde desde una cola (el adaptador de http_mock_adapter fija UNA respuesta por
    // ruta al registrarla): cada consulta saca la siguiente y repite la última.
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path != '/billetera/recargas/$orden') return h.next(o);
          consultas.add(reloj);
          final r =
              respuestas[i < respuestas.length ? i : respuestas.length - 1];
          i++;
          final falla = r.containsKey('codigo');
          h.resolve(
            Response<Map<String, dynamic>>(
              requestOptions: o,
              statusCode: falla ? 500 : 200,
              data: r,
            ),
          );
        },
      ),
    );
    return ProviderContainer(
      overrides: [
        dioProvider.overrideWithValue(dio),
        ahoraProvider.overrideWithValue(() => reloj),
      ],
    );
  }

  void avanzar(FakeAsync a, Duration d) {
    // El ms de más deja que la respuesta del doble (un temporizador de 0) llegue.
    reloj = reloj.add(d + const Duration(milliseconds: 20));
    a.elapse(d + const Duration(milliseconds: 20));
  }

  test('correcto: 2, 5 y 10 s entre consultas, y se corta al acreditarse', () {
    fakeAsync((a) {
      final (:dio, :adaptador) = dioSimulado();
      final c = montar(adaptador, dio, [
        _cuerpo('PENDIENTE'),
        _cuerpo('PENDIENTE'),
        _cuerpo('PENDIENTE'),
        _cuerpo('ACREDITADA'),
      ]);
      final sub = c.listen(seguimientoDeRecargaProvider(orden), (_, _) {});
      avanzar(a, const Duration(milliseconds: 1));
      avanzar(a, const Duration(seconds: 2));
      avanzar(a, const Duration(seconds: 5));
      avanzar(a, const Duration(seconds: 10));
      expect(
        c.read(seguimientoDeRecargaProvider(orden)).value?.estado,
        'ACREDITADA',
      );
      final n = consultas.length;
      expect(n, 4);
      avanzar(a, const Duration(minutes: 2));
      expect(consultas.length, n, reason: 'estado final: no se pregunta más');
      sub.close();
      c.dispose();
    });
  });

  test(
    'límite: sigue en 10 s indefinidamente mientras esté pendiente y no venza',
    () {
      fakeAsync((a) {
        final (:dio, :adaptador) = dioSimulado();
        final c = montar(adaptador, dio, [_cuerpo('PENDIENTE')]);
        final sub = c.listen(seguimientoDeRecargaProvider(orden), (_, _) {});
        avanzar(a, const Duration(milliseconds: 1));
        avanzar(a, const Duration(seconds: 2 + 5 + 10 + 10 + 10));
        expect(consultas.length, 6);
        sub.close();
        c.dispose();
      });
    },
  );

  test('límite: pasado el vencimiento más la gracia deja de preguntar', () {
    fakeAsync((a) {
      final (:dio, :adaptador) = dioSimulado();
      final c = montar(adaptador, dio, [
        _cuerpo('PENDIENTE', vence: const Duration(seconds: 20)),
      ]);
      final sub = c.listen(seguimientoDeRecargaProvider(orden), (_, _) {});
      avanzar(a, const Duration(milliseconds: 1));
      avanzar(a, const Duration(minutes: 3));
      final n = consultas.length;
      avanzar(a, const Duration(minutes: 3));
      expect(consultas.length, n);
      expect(n, lessThan(8));
      sub.close();
      c.dispose();
    });
  });

  test(
    'salir de la pantalla corta las consultas (sin consultas después del dispose)',
    () {
      fakeAsync((a) {
        final (:dio, :adaptador) = dioSimulado();
        final c = montar(adaptador, dio, [_cuerpo('PENDIENTE')]);
        final sub = c.listen(seguimientoDeRecargaProvider(orden), (_, _) {});
        avanzar(a, const Duration(seconds: 3));
        sub.close();
        avanzar(a, const Duration(milliseconds: 1));
        final n = consultas.length;
        avanzar(a, const Duration(minutes: 1));
        expect(consultas.length, n);
        c.dispose();
      });
    },
  );

  test(
    'inválido: un fallo de red conserva la orden y reintenta; reanudar pregunta ya',
    () {
      fakeAsync((a) {
        final (:dio, :adaptador) = dioSimulado();
        final c = montar(adaptador, dio, [
          _cuerpo('PENDIENTE'),
          {'codigo': 'AP-X', 'mensaje': 'caído'},
          _cuerpo('RECHAZADA'),
        ]);
        final sub = c.listen(seguimientoDeRecargaProvider(orden), (_, _) {});
        avanzar(a, const Duration(milliseconds: 1));
        avanzar(a, const Duration(seconds: 2));
        expect(
          c.read(seguimientoDeRecargaProvider(orden)).value?.estado,
          'PENDIENTE',
          reason: 'el fallo no borra lo que ya se sabía',
        );
        c.read(seguimientoDeRecargaProvider(orden).notifier).reanudar();
        avanzar(a, const Duration(milliseconds: 1));
        expect(
          c.read(seguimientoDeRecargaProvider(orden)).value?.estado,
          'RECHAZADA',
        );
        sub.close();
        c.dispose();
      });
    },
  );
}
