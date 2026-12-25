import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'apoyo.dart';

/// CU-160 · La encuesta al cerrar, con el doble declarado de soporte (regla 65).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa()..ticket = _cerrado());

  Future<void> abrir(
    WidgetTester t, {
    Brightness brillo = Brightness.light,
    double escala = 1,
  }) async {
    tamano(t, const Size(360, 800));
    await t.pumpWidget(
      montarSoporte(
        '/soporte/tickets/$idTicket',
        api: api,
        brillo: brillo,
        escala: escala,
      ),
    );
    await t.pumpAndSettle();
  }

  Future<void> tocar(WidgetTester t, Finder f) async {
    await t.ensureVisible(f);
    await t.pumpAndSettle();
    await t.tap(f);
    await t.pumpAndSettle();
  }

  Future<void> estrellas(WidgetTester t, int n) async {
    await t.tap(find.byTooltip('$n de 5'));
    await t.pumpAndSettle();
  }

  testWidgets('correcto: estrellas y comentario se mandan y se agradece', (
    t,
  ) async {
    await abrir(t);
    await estrellas(t, 4);
    await t.enterText(find.byType(TextField), '  Rápido  ');
    await t.pumpAndSettle();
    await tocar(t, find.text(TextosDeTickets.encuestaEnviar));
    expect(api.llamadas, contains('calificar 4 Rápido'));
    expect(find.text(TextosDeTickets.encuestaGracias), findsOneWidget);
    expect(find.text(TextosDeTickets.encuestaDiste(4)), findsOneWidget);
    expect(find.text(TextosDeTickets.encuestaEnviar), findsNothing);
  });

  testWidgets('límite: sin estrellas no manda y dice qué falta; el comentario '
      'es opcional', (t) async {
    await abrir(t);
    await tocar(t, find.text(TextosDeTickets.encuestaEnviar));
    expect(find.text(TextosDeTickets.encuestaFalta), findsOneWidget);
    expect(api.llamadas.where((l) => l.startsWith('calificar')), isEmpty);
    await estrellas(t, 1);
    await tocar(t, find.text(TextosDeTickets.encuestaEnviar));
    expect(api.llamadas, contains('calificar 1 -'));
  });

  testWidgets('inválido: si falla, lo escrito sigue y el reintento sale', (
    t,
  ) async {
    api.fallas['calificar'] = sinRed;
    await abrir(t);
    await estrellas(t, 5);
    await t.enterText(find.byType(TextField), 'Muy bien');
    await t.pumpAndSettle();
    await tocar(t, find.text(TextosDeTickets.encuestaEnviar));
    expect(find.text(sinRed.mensaje), findsOneWidget);
    expect(find.text('Muy bien'), findsOneWidget);
    await tocar(t, find.text(TextosDeTickets.encuestaEnviar));
    expect(find.text(TextosDeTickets.encuestaGracias), findsOneWidget);
  });

  testWidgets('no aparece si el servidor dice que no corresponde', (t) async {
    api.ticket = ticketDePrueba(estado: EstadoDeTicket.cerrado);
    await abrir(t);
    expect(find.text(TextosDeTickets.encuesta), findsNothing);
    expect(find.text(TextosDeTickets.encuestaGracias), findsNothing);
  });

  for (final brillo in Brightness.values) {
    testWidgets('accesible · ${brillo.name}', (t) async {
      final s = t.ensureSemantics();
      await abrir(t, brillo: brillo);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      s.dispose();
    });
  }

  testWidgets('con letra al 200 % no desborda', (t) async {
    await abrir(t, escala: 2);
    expect(t.takeException(), isNull);
  });
}

Ticket _cerrado() =>
    ticketDePrueba(estado: EstadoDeTicket.cerrado, sePuedeCalificar: true);
