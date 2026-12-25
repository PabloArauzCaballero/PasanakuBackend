import 'dart:async';

import 'package:aportaya_movil/dominio/puertos/camara_en_vivo.dart';
import 'package:aportaya_movil/pantallas/identidad/controlador_prueba_de_vida.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/ciclo_de_pose.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/juez_de_pose.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

/// Pedido de Pablo (2026-12-03): «se buguea y no te deja continuar […] al salir de
/// la app». El plugin de cámara no suelta ni reabre el sensor solo: la prueba de
/// vida lo hace al irse y al volver. Cámara falsa (doble declarado).
class _CamaraContada implements CamaraEnVivo {
  var iniciadas = 0, liberadas = 0, escuchas = 0;
  Completer<String>? fotoPendiente;

  @override
  Future<EstadoDePermiso> pedirPermiso() async => EstadoDePermiso.concedido;
  @override
  Future<void> iniciar({
    required bool frontal,
    bool conDeteccion = false,
  }) async => iniciadas++;
  @override
  Widget vista() => const SizedBox.expand();
  @override
  Future<bool> escucharRostros(void Function(LecturaDeRostro?) alLeer) async {
    escuchas++;
    return false; // sin detector: la pose se toma con «Tomar foto ahora»
  }

  @override
  Future<void> dejarDeEscuchar() async {}
  @override
  Future<String> tomarFoto() => (fotoPendiente = Completer<String>()).future;
  @override
  Future<void> liberar() async => liberadas++;
}

void main() {
  late _CamaraContada camara;
  late ControladorPruebaDeVida prueba;
  var instante = DateTime.utc(2026, 12, 3, 12);

  Future<void> pasar(WidgetTester tester, List<AppLifecycleState> s) async {
    for (final estado in s) {
      tester.binding.handleAppLifecycleStateChanged(estado);
    }
    await tester.pump();
  }

  Future<void> irse(WidgetTester tester) => pasar(tester, const [
    AppLifecycleState.inactive,
    AppLifecycleState.hidden,
    AppLifecycleState.paused,
  ]);

  Future<void> volver(WidgetTester tester) => pasar(tester, const [
    AppLifecycleState.hidden,
    AppLifecycleState.inactive,
    AppLifecycleState.resumed,
  ]);

  Future<void> abrir(WidgetTester tester) async {
    camara = _CamaraContada();
    prueba = ControladorPruebaDeVida(
      poses: PoseDeVida.values,
      crearCamara: () => camara,
      alDisparar: () {},
      ahora: () => instante,
      validarFoto: (ruta) async => 'foto inválida (doble)',
    );
    await prueba.inicializar();
    await tester.pump();
  }

  testWidgets(
    'al irse suelta la cámara y al volver la reabre y repite la pose',
    (tester) async {
      await abrir(tester);
      expect(
        (camara.iniciadas, camara.escuchas, prueba.camaraLista),
        (1, 1, true),
      );

      await irse(tester);
      expect(camara.liberadas, 1);
      expect(prueba.camaraLista, isFalse);

      await volver(tester);
      expect(
        (camara.iniciadas, camara.escuchas, prueba.camaraLista),
        (2, 2, true),
      );
      expect(prueba.estado.fase, FaseDePose.respiro);
      expect(prueba.indice, 0);
      prueba.dispose();
    },
  );

  testWidgets('inactive solo (diálogo del sistema) no suelta la cámara', (
    tester,
  ) async {
    await abrir(tester);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    await tester.pump();
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pump();

    expect(
      (camara.liberadas, camara.iniciadas, prueba.camaraLista),
      (0, 1, true),
    );
    prueba.dispose();
  });

  testWidgets('una foto cortada por salir de la app no cuenta como rechazo', (
    tester,
  ) async {
    await abrir(tester);
    prueba.tomarAhora();
    await tester.pump();
    expect(prueba.tomando, isTrue);

    await irse(tester);
    camara.fotoPendiente!.completeError(StateError('cámara liberada'));
    await tester.pump();
    expect(prueba.rechazadas, isEmpty);
    expect(prueba.rechazo, isNull);
    expect(prueba.tomando, isFalse);

    await volver(tester);
    expect(prueba.camaraLista, isTrue);
    expect(prueba.estado.fase, FaseDePose.respiro);
    prueba.dispose();
  });

  testWidgets('cerrada la pantalla, volver no reabre la cámara', (
    tester,
  ) async {
    await abrir(tester);
    await irse(tester);
    prueba.dispose();
    await volver(tester);
    expect(camara.iniciadas, 1);
  });
}
