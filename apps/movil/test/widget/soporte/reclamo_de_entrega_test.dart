import 'package:aportaya_movil/pantallas/soporte/tickets/reclamo_de_entrega.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'apoyo.dart';

/// CU-162 en el hilo del cliente, con el doble declarado de soporte (regla 65).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa()..mensajes = []);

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

  testWidgets('correcto: dice qué reclaman, cuánto, hasta cuándo, y se puede '
      'contestar pero no cerrar', (t) async {
    api.ticket = ticketDePrueba(ultima: 0, reclamo: reclamoDeEntrega());
    await abrir(t);
    expect(find.text(reclamoDeEntrega().motivo), findsOneWidget);
    expect(find.text('Bs 150,00'), findsOneWidget);
    expect(find.text(TextosDeTickets.reclamoContesta), findsOneWidget);
    expect(find.textContaining('28 dic 2026'), findsOneWidget);
    expect(find.textContaining('no podés cancelar la compra'), findsOneWidget);
    expect(find.text(TextosDeTickets.cerrar), findsNothing);
    expect(find.byType(TextField), findsOneWidget);
  });

  testWidgets('límite: ya resuelto, dice a favor de quién y vuelve a ofrecer '
      'cerrar', (t) async {
    api
      ..ticket = ticketDePrueba(
        estado: EstadoDeTicket.resuelto,
        reclamo: reclamoDeEntrega(estado: 'RESUELTO', resolucion: 'CLIENTE'),
      )
      ..mensajes = [mensajeDePrueba(1, mio: false, texto: 'Revisamos todo')];
    await abrir(t);
    expect(find.text(TextosDeTickets.reclamoCliente), findsOneWidget);
    expect(find.text('Revisamos todo'), findsOneWidget);
    expect(find.text(TextosDeTickets.cerrar), findsOneWidget);
  });

  test('cada estado tiene su aviso, y ninguno promete lo que no pasó', () {
    String titulo(String e, [String? r]) =>
        reclamoDeEntrega(estado: e, resolucion: r).aviso.titulo;
    expect({
      titulo('ESPERANDO_CLIENTE'),
      titulo('EN_REVISION'),
      titulo('RESUELTO', 'NEGOCIO'),
      titulo('RESUELTO', 'CLIENTE'),
      titulo('CERRADO'),
    }, hasLength(5));
  });

  test('inválido: un reclamo ilegible no impide leer el ticket', () {
    expect(ReclamoDeEntrega.desde(null), isNull);
    expect(ReclamoDeEntrega.desde({'motivo': 'x', 'monto': 150}), isNull);
  });

  for (final brillo in Brightness.values) {
    testWidgets('accesible · ${brillo.name}', (t) async {
      final s = t.ensureSemantics();
      api.ticket = ticketDePrueba(ultima: 0, reclamo: reclamoDeEntrega());
      await abrir(t, brillo: brillo);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      s.dispose();
    });
  }

  testWidgets('con letra al 200 % no desborda', (t) async {
    api.ticket = ticketDePrueba(ultima: 0, reclamo: reclamoDeEntrega());
    await abrir(t, escala: 2);
    expect(t.takeException(), isNull);
  });
}
