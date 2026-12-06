import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_preferencias.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// Preferencias contra el doble del REST (regla 65).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa()..conversacion = conversacionCon());

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        const PantallaDePreferencias(conversacionId: conversacionSintetica),
        api: api,
      ),
    );
    await t.pumpAndSettle();
  }

  bool valorDe(WidgetTester t, String etiqueta) => t
      .widget<Interruptor>(
        find.ancestor(
          of: find.text(etiqueta),
          matching: find.byType(Interruptor),
        ),
      )
      .valor;

  testWidgets('bloquear: llama al servidor y muestra lo que devolvió', (
    t,
  ) async {
    await montar(t);
    expect(valorDe(t, TextosDelChat.bloquear), isFalse);
    await t.tap(find.text(TextosDelChat.bloquear));
    await t.pumpAndSettle();
    expect(api.llamadas, contains('bloquear'));
    // El ejemplo del contrato para bloquearConversacion trae bloqueadaPorMi=true.
    expect(valorDe(t, TextosDelChat.bloquear), isTrue);
  });

  testWidgets('silenciar 8 horas y apagar el visto', (t) async {
    await montar(t);
    await t.tap(find.text('8 horas'));
    await t.pumpAndSettle();
    expect(api.llamadas.where((l) => l == 'cambiarPreferencias'), hasLength(1));
    final antes = valorDe(t, TextosDelChat.mostrarVisto);
    await t.tap(find.text(TextosDelChat.mostrarVisto));
    await t.pumpAndSettle();
    expect(valorDe(t, TextosDelChat.mostrarVisto), !antes);
  });

  testWidgets('si el servidor falla, vuelve al valor anterior y lo dice', (
    t,
  ) async {
    await montar(t);
    final antes = valorDe(t, TextosDelChat.mostrarVisto);
    api.falloGeneral = FalloDelChat.desde();
    await t.tap(find.text(TextosDelChat.mostrarVisto));
    await t.pumpAndSettle();
    expect(valorDe(t, TextosDelChat.mostrarVisto), antes);
    expect(find.text(mensajeDelFallo(MotivoDelFallo.sinRed)), findsOneWidget);
  });

  testWidgets('bloqueo del otro lado: lo explica', (t) async {
    api.conversacion = conversacionCon(bloqueadaPorElSocio: true);
    await montar(t);
    expect(find.text(TextosDelChat.bloqueadaPorElSocio), findsOneWidget);
  });
}
