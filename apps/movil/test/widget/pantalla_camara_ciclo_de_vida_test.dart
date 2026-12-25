import 'dart:async';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/puertos/camara_en_vivo.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_camara.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_captura.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Pedido de Pablo (2026-12-03): «se buguea […] al salir de la app». La cámara del
/// carnet suelta el sensor al irse y lo reabre al volver; una foto que falla deja
/// volver a intentar. Cámara falsa (doble declarado).
class _CamaraContada implements CamaraEnVivo {
  var iniciadas = 0, liberadas = 0;
  Completer<String>? foto;

  @override
  Future<EstadoDePermiso> pedirPermiso() async => EstadoDePermiso.concedido;
  @override
  Future<void> iniciar({
    required bool frontal,
    bool conDeteccion = false,
  }) async => iniciadas++;
  @override
  Widget vista() => const SizedBox.expand(key: Key('visor'));
  @override
  Future<bool> escucharRostros(void Function(LecturaDeRostro?) alLeer) async =>
      false;
  @override
  Future<void> dejarDeEscuchar() async {}
  @override
  Future<String> tomarFoto() => (foto = Completer<String>()).future;
  @override
  Future<void> liberar() async => liberadas++;
}

void main() {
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

  Future<_CamaraContada> abrir(WidgetTester tester) async {
    final camara = _CamaraContada();
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: PantallaDeCamara(cara: CaraDelCarril.anverso, camara: camara),
        ),
      ),
    );
    await tester.pump();
    return camara;
  }

  Finder botonTomar() => find.text(TextosDeCaptura.tomarFoto);

  testWidgets('al irse suelta la cámara y al volver la reabre con el visor', (
    tester,
  ) async {
    final camara = await abrir(tester);
    expect(find.byKey(const Key('visor')), findsOneWidget);

    await irse(tester);
    expect(camara.liberadas, 1);
    expect(find.byKey(const Key('visor')), findsNothing);

    await volver(tester);
    expect(camara.iniciadas, 2);
    expect(find.byKey(const Key('visor')), findsOneWidget);
  });

  testWidgets('una foto que falla no deja el botón cargando para siempre', (
    tester,
  ) async {
    final camara = await abrir(tester);
    await tester.tap(botonTomar());
    await tester.pump();
    camara.foto!.completeError(StateError('sensor liberado'));
    await tester.pump();

    expect(find.text(TextosDeCaptura.fotoFallida), findsOneWidget);
    // Se puede volver a intentar: el botón está habilitado.
    await tester.tap(botonTomar());
    await tester.pump();
    expect(camara.foto!.isCompleted, isFalse);
  });

  testWidgets(
    'la foto cortada por salir de la app no muestra error y al volver '
    'se puede sacar de nuevo',
    (tester) async {
      final camara = await abrir(tester);
      await tester.tap(botonTomar());
      await tester.pump();
      await irse(tester);
      camara.foto!.completeError(StateError('sensor liberado'));
      await tester.pump();
      expect(find.text(TextosDeCaptura.fotoFallida), findsNothing);

      await volver(tester);
      await tester.tap(botonTomar());
      await tester.pump();
      expect(camara.foto!.isCompleted, isFalse);
    },
  );
}
