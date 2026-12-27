import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/reproduccion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/infraestructura/reproductor_just_audio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:just_audio/just_audio.dart';

/// DOBLE de `AudioPlayer`: lo mínimo que usa el reproductor. No suena nada.
class _Jugador implements AudioPlayer {
  final fases = StreamController<PlayerState>.broadcast();
  final posiciones = StreamController<Duration>.broadcast();
  String? archivo;
  @override
  bool playing = false;
  @override
  ProcessingState processingState = ProcessingState.ready;
  @override
  Duration position = Duration.zero;

  @override
  Stream<PlayerState> get playerStateStream => fases.stream;
  @override
  Stream<Duration> createPositionStream({
    int steps = 800,
    Duration minPeriod = const Duration(milliseconds: 200),
    Duration maxPeriod = const Duration(milliseconds: 200),
  }) => posiciones.stream;
  @override
  Future<Duration?> setFilePath(
    String filePath, {
    Duration? initialPosition,
    bool preload = true,
    dynamic tag,
  }) async {
    archivo = filePath;
    return null;
  }

  @override
  Future<void> play() async => playing = true;
  @override
  Future<void> dispose() async {}
  @override
  dynamic noSuchMethod(Invocation i) => super.noSuchMethod(i);
}

void main() {
  late Directory temporales;
  final audio = Uint8List.fromList([1, 2, 3]);

  setUp(
    () async => temporales = await Directory.systemTemp.createTemp('prueba'),
  );
  tearDown(() => temporales.delete(recursive: true));

  List<File> archivos() =>
      temporales.listSync(recursive: true).whereType<File>().toList();

  test(
    'correcto: la posición avanza mientras suena, sin cambiar de fase',
    () async {
      final jugador = _Jugador()..playing = true;
      final r = ReproductorJustAudio(jugador: jugador);
      final vistos = <EstadoDeReproduccion>[];
      final escucha = r.estados.listen(vistos.add);
      for (final s in [1, 2]) {
        jugador.position = Duration(seconds: s);
        jugador.posiciones.add(jugador.position);
        await pumpEventQueue();
      }
      expect([for (final v in vistos) v.posicion.inSeconds], [1, 2]);
      expect(vistos.every((v) => v.reproduciendo), isTrue);
      await escucha.cancel();
      expect(jugador.posiciones.hasListener, isFalse);
    },
  );

  test(
    'correcto: el archivo existe mientras se usa y se borra al cerrar',
    () async {
      final jugador = _Jugador();
      final r = ReproductorJustAudio(
        jugador: jugador,
        temporales: () async => temporales,
      );
      await r.cargar(audio, tipo: 'audio/mp4');
      expect(archivos().single.path, jugador.archivo);
      await r.cerrar();
      expect(archivos(), isEmpty);
    },
  );

  test('límite: si se va mientras se guarda, no queda ni suena', () async {
    final jugador = _Jugador();
    final carpeta = Completer<Directory>();
    final r = ReproductorJustAudio(
      jugador: jugador,
      temporales: () => carpeta.future,
    );
    final cargando = r.cargar(audio, tipo: 'audio/mp4');
    await r.cerrar();
    carpeta.complete(temporales);
    await cargando;
    expect(archivos(), isEmpty);
    expect(jugador.playing, isFalse);
  });

  test(
    'límite: lo que dejó una app cerrada de golpe se borra al usarla',
    () async {
      final viejo = File(
        '${temporales.path}/audios-del-chat/audioviejo/audio.m4a',
      );
      await viejo.create(recursive: true);
      final r = ReproductorJustAudio(
        jugador: _Jugador(),
        temporales: () async => temporales,
      );
      await r.cargar(audio, tipo: 'audio/mp4');
      expect(viejo.existsSync(), isFalse);
      expect(archivos(), hasLength(1), reason: 'el nuevo sigue');
      await r.cerrar();
    },
  );
}
