import 'dart:async';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/control_de_grabacion.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/grabadora_falsa.dart';

/// Control de grabación contra el doble del micrófono, con reloj y tic manuales.
void main() {
  late GrabadoraFalsa g;
  late DateTime ahora;
  late void Function(Timer) tic;
  late List<AudioListo> alTope;

  ControlDeGrabacion control() => ControlDeGrabacion(
    g,
    alTope: alTope.add,
    reloj: () => ahora,
    tic: (_, f) {
      tic = f;
      return Timer(const Duration(days: 1), () {});
    },
  );

  setUp(() {
    g = GrabadoraFalsa();
    ahora = DateTime.utc(2026, 12, 5, 10);
    alTope = [];
  });

  group('correcto', () {
    test('grabar 42 s y terminar entrega el audio con su duración', () async {
      final c = control();
      expect(await c.empezar(), isA<Grabando>());
      ahora = ahora.add(const Duration(seconds: 42));
      final r = await c.terminar();
      expect(r, isA<AudioListo>());
      final a = (r! as AudioListo).audio;
      expect(a.duracionMs, 42000);
      expect(a.nombre, 'audio.m4a');
      expect(g.llamadas, ['permiso', 'empezar', 'detener']);
    });

    test('cancelar no entrega nada', () async {
      final c = control();
      await c.empezar();
      await c.cancelar();
      expect(c.grabando, isFalse);
      expect(g.llamadas.last, 'cancelar');
    });
  });

  group('límite', () {
    test('a los 5 minutos corta sola y entrega el audio', () async {
      final c = control();
      await c.empezar();
      ahora = ahora.add(const Duration(minutes: 4, seconds: 59));
      tic(Timer(Duration.zero, () {}));
      await pumpEventQueue();
      expect(alTope, isEmpty);
      ahora = ahora.add(const Duration(seconds: 1));
      tic(Timer(Duration.zero, () {}));
      await pumpEventQueue();
      expect(alTope.single.audio.duracionMs, 300000);
      expect(c.grabando, isFalse);
    });

    test('la duración nunca pasa el tope aunque se termine tarde', () async {
      final c = control();
      await c.empezar();
      ahora = ahora.add(const Duration(minutes: 7));
      final r = await c.terminar();
      expect((r! as AudioListo).audio.duracionMs, 300000);
    });
  });

  group('inválido', () {
    test('sin permiso → aviso y no graba', () async {
      g.permiso = PermisoDeMicrofono.denegado;
      final c = control();
      expect(await c.empezar(), isA<SinPermisoDeMicrofono>());
      expect(c.grabando, isFalse);
      expect(g.llamadas, ['permiso']);
    });

    test('grabación vacía → nada que enviar', () async {
      g.bytes = const [];
      final c = control();
      await c.empezar();
      expect(await c.terminar(), isNull);
    });

    test('terminar sin haber empezado no hace nada', () async {
      expect(await control().terminar(), isNull);
      expect(g.llamadas, isEmpty);
    });
  });
}
