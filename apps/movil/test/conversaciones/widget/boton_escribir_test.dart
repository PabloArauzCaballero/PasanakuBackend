import 'dart:async';

import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/conversaciones/boton_escribir_al_socio.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';

/// «Escribir al socio» contra el doble del REST (regla 65).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa());

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        const Scaffold(
          body: Center(child: BotonEscribirAlSocio(socioId: 'socio-1')),
        ),
        api: api,
      ),
    );
  }

  testWidgets('toca → iniciarConversacion → navega al hilo', (t) async {
    await montar(t);
    await t.tap(find.text(TextosDelChat.escribirAlSocio));
    await t.pumpAndSettle();
    expect(api.llamadas, ['iniciarConversacion']);
    expect(find.textContaining('destino:/conversaciones/'), findsOneWidget);
  });

  testWidgets('dos toques mientras espera hacen un solo pedido', (t) async {
    final espera = Completer<void>();
    api.antesDeResponder = espera.future;
    await montar(t);
    await t.tap(find.text(TextosDelChat.escribirAlSocio));
    await t.pump();
    await t.tap(find.byType(BotonEscribirAlSocio), warnIfMissed: false);
    await t.pump();
    expect(api.llamadas, ['iniciarConversacion']);
    espera.complete();
    await t.pumpAndSettle();
  });

  testWidgets('error → mensaje accionable y se queda donde estaba', (t) async {
    api.falloGeneral = FalloDelChat.desde(estado: 503, codigo: 'AP-CU151-03');
    await montar(t);
    await t.tap(find.text(TextosDelChat.escribirAlSocio));
    await t.pumpAndSettle();
    expect(
      find.text(mensajeDelFallo(MotivoDelFallo.socioNoVerificable)),
      findsOneWidget,
    );
    expect(find.textContaining('destino:'), findsNothing);
    expect(find.text(TextosDelChat.escribirAlSocio), findsOneWidget);
  });

  test(
    'el enrutador de la app conoce /conversaciones y /conversaciones/:id',
    () async {
      final r = crearEnrutador(sesion: await sesionActivaDePrueba());
      addTearDown(r.dispose);
      for (final ruta in ['/conversaciones', '/conversaciones/c-1']) {
        final m = r.configuration.findMatch(Uri.parse(ruta));
        expect(m.isNotEmpty, isTrue, reason: ruta);
        expect(m.fullPath, startsWith('/conversaciones'));
      }
    },
  );
}
