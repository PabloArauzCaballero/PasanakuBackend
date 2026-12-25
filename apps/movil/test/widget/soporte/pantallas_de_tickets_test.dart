import 'dart:async';

import 'package:aportaya_movil/pantallas/soporte/tickets/avisos_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import 'apoyo.dart';

void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa());

  Future<void> abrir(
    WidgetTester t,
    String ruta, {
    Stream<Novedad>? avisos,
  }) async {
    tamano(t, const Size(360, 800));
    await t.pumpWidget(
      montarSoporte(ruta, api: api, avisos: avisos ?? const Stream.empty()),
    );
    await t.pumpAndSettle();
  }

  Future<void> tocar(WidgetTester t, Finder f) async {
    await t.ensureVisible(f);
    await t.pumpAndSettle();
    await t.tap(f);
    await t.pumpAndSettle();
  }

  testWidgets(
    'desde Ayuda se llega a pedir ayuda, a mis tickets y al reclamo formal',
    (t) async {
      for (final (texto, llega) in [
        (TextosDeTickets.pedirAyuda, TextosDeTickets.enviarTicket),
        (TextosDeTickets.misTickets, 'Pagué mi aporte y no aparece'),
        (TextosDeTickets.reclamar, 'Enviar reclamo'),
      ]) {
        await t.pumpWidget(const SizedBox());
        await abrir(t, '/soporte/ayuda');
        await tocar(t, find.text(TextosDeTickets.escribinos));
        expect(find.text(TextosDeTickets.reclamarDetalle), findsOneWidget);
        await tocar(t, find.text(texto));
        expect(find.text(llega), findsOneWidget, reason: texto);
      }
    },
  );

  testWidgets(
    'nuevo: sin completar señala cada campo; después abre el ticket enlazado',
    (t) async {
      await abrir(
        t,
        '/soporte/tickets/nuevo?referenciaTipo=MOVIMIENTO&referenciaId=$idMovimiento',
      );
      expect(find.text('Sobre un movimiento de tu billetera'), findsOneWidget);
      expect(find.textContaining(idMovimiento), findsNothing);
      expect(
        find.text('Mi billetera'),
        findsOneWidget,
        reason: 'el tema ya viene elegido',
      );
      await t.tap(find.text(TextosDeTickets.enviarTicket));
      await t.pumpAndSettle();
      expect(find.text(TextosDeTickets.faltaAsunto), findsOneWidget);
      expect(find.text(TextosDeTickets.faltaDescripcion), findsOneWidget);
      expect(api.llamadas, isNot(contains('abrir')));

      await t.enterText(find.byType(TextField).at(0), 'Mi pago');
      await t.enterText(find.byType(TextField).at(1), 'No aparece');
      api.fallas['abrir'] = sinRed;
      await t.tap(find.text(TextosDeTickets.enviarTicket));
      await t.pumpAndSettle();
      expect(find.text(sinRed.mensaje), findsOneWidget);
      expect(
        find.text('No aparece'),
        findsOneWidget,
        reason: 'lo escrito no se pierde',
      );

      await t.tap(find.text(TextosDeTickets.enviarTicket));
      await t.pumpAndSettle();
      expect(api.idsDeCliente.toSet(), hasLength(1));
      expect(api.abierto, {
        'categoria': 'BILLETERA',
        'asunto': 'Mi pago',
        'descripcion': 'No aparece',
        'referencia': idMovimiento,
      });
      expect(find.text('SOP-ABCD2345'), findsOneWidget);
      expect(find.text('Recibimos tu consulta'), findsOneWidget);
    },
  );

  testWidgets('la referencia se puede quitar', (t) async {
    await abrir(
      t,
      '/soporte/tickets/nuevo?referenciaTipo=MOVIMIENTO&referenciaId=$idMovimiento',
    );
    await tocar(t, find.text(TextosDeTickets.quitarReferencia));
    expect(find.text('Sobre un movimiento de tu billetera'), findsNothing);
  });

  testWidgets('lista: con datos, vacía que orienta, y error que se reintenta', (
    t,
  ) async {
    api.tickets = [
      ticketDePrueba(estado: EstadoDeTicket.esperandoPersona, noLeidos: 2),
    ];
    await abrir(t, '/soporte/tickets');
    expect(find.text('Esperamos tu respuesta'), findsOneWidget);
    expect(find.text('2 mensajes nuevos'), findsOneWidget);

    await t.pumpWidget(const SizedBox());
    api.tickets = [];
    await abrir(t, '/soporte/tickets');
    expect(find.text(TextosDeTickets.sinTicketsTitulo), findsOneWidget);
    expect(find.text(TextosDeTickets.pedirAyuda), findsOneWidget);

    await t.pumpWidget(const SizedBox());
    api
      ..tickets = [ticketDePrueba()]
      ..fallas['listar'] = sinRed;
    await abrir(t, '/soporte/tickets');
    expect(find.text(sinRed.mensaje), findsOneWidget);
    await tocar(t, find.textContaining('intentar'));
    expect(find.text('Pagué mi aporte y no aparece'), findsOneWidget);
  });

  testWidgets(
    'hilo: un doble toque manda uno, el fallo conserva y el aviso trae la respuesta',
    (t) async {
      final avisos = StreamController<Novedad>.broadcast();
      await abrir(t, '/soporte/tickets/$idTicket', avisos: avisos.stream);
      final caja = find.byType(TextField);
      await t.enterText(caja, 'Sigue sin aparecer');
      await t.pump();
      api.fallas['escribir'] = sinRed;
      await t.tap(find.byTooltip(TextosDeTickets.enviar));
      await t.pumpAndSettle();
      expect(find.text(sinRed.mensaje), findsOneWidget);
      expect(find.text('Sigue sin aparecer'), findsOneWidget);

      api.freno = Completer();
      await t.tap(find.byTooltip(TextosDeTickets.enviar));
      await t.pump();
      expect(
        find.byTooltip(TextosDeTickets.enviar),
        findsNothing,
        reason: 'enviando',
      );
      api.freno!.complete();
      await t.pumpAndSettle();
      expect(api.llamadas.where((l) => l == 'escribir'), hasLength(2));
      expect(t.widget<TextField>(caja).controller!.text, isEmpty);
      expect(find.text('Sigue sin aparecer'), findsOneWidget);

      api.mensajes = [
        ...api.mensajes,
        mensajeDePrueba(3, mio: false, texto: 'Ya lo acreditamos'),
      ];
      await t.enterText(caja, 'borrador');
      avisos.add((ticketId: idTicket, secuencia: 3));
      await t.pumpAndSettle();
      expect(find.text('Ya lo acreditamos'), findsOneWidget);
      expect(find.text('borrador'), findsOneWidget);
    },
  );

  testWidgets('un fallo que no vino del servidor también se dice y conserva', (
    t,
  ) async {
    await abrir(t, '/soporte/tickets/$idTicket');
    await t.enterText(find.byType(TextField), 'Sigue sin aparecer');
    await t.pump();
    api.fallas['escribir'] = const FormatException('respuesta ilegible');
    await t.tap(find.byTooltip(TextosDeTickets.enviar));
    await t.pumpAndSettle();
    expect(find.text(FalloDeSoporte.noSalio), findsOneWidget);
    expect(find.text('Sigue sin aparecer'), findsOneWidget);
    expect(find.byTooltip(TextosDeTickets.enviar), findsOneWidget);
  });

  testWidgets('sin permiso para las fotos: lo dice y se puede seguir', (
    t,
  ) async {
    tamano(t, const Size(360, 800));
    await t.pumpWidget(
      montarSoporte(
        '/soporte/tickets/$idTicket',
        api: api,
        fallaDeCamara: PlatformException(code: 'photo_access_denied'),
      ),
    );
    await t.pumpAndSettle();
    await t.tap(find.byTooltip(TextosDeTickets.adjuntar));
    await t.pumpAndSettle();
    expect(find.text(TextosDeTickets.fotosNoDisponibles), findsOneWidget);
    expect(find.byTooltip(TextosDeTickets.adjuntar), findsOneWidget);
  });

  testWidgets('foto: se elige, se puede quitar y se manda sin texto', (
    t,
  ) async {
    await abrir(t, '/soporte/tickets/$idTicket');
    await t.tap(find.byTooltip(TextosDeTickets.adjuntar));
    await t.pumpAndSettle();
    await t.tap(find.byTooltip(TextosDeTickets.quitarFoto));
    await t.pumpAndSettle();
    expect(find.text(TextosDeTickets.fotoLista), findsNothing);
    await t.tap(find.byTooltip(TextosDeTickets.adjuntar));
    await t.pumpAndSettle();
    await t.tap(find.byTooltip(TextosDeTickets.enviar));
    await t.pumpAndSettle();
    expect(api.mensajes.last.adjuntoId, 'adj-1');
    // En pruebas no hay red: la imagen cae al respaldo, que se puede reintentar.
    expect(find.text(TextosDeTickets.fotoNoCargo), findsOneWidget);
  });

  testWidgets('un aviso de seguridad trae el tema elegido; uno inventado se '
      'ignora', (t) async {
    final tema = CategoriaDeTicket.seguridad.texto;
    await abrir(t, '/soporte/tickets/nuevo?tema=SEGURIDAD');
    expect(find.text(tema), findsOneWidget);
    await t.pumpWidget(const SizedBox());
    await abrir(t, '/soporte/tickets/nuevo?tema=OTRACOSA');
    expect(find.text(TextosDeTickets.enviarTicket), findsOneWidget);
    expect(find.text(tema), findsNothing);
  });

  testWidgets(
    'cerrar pide confirmación; cerrado, no se escribe y ofrece otro',
    (t) async {
      await abrir(t, '/soporte/tickets/$idTicket');
      await tocar(t, find.text(TextosDeTickets.cerrar));
      expect(find.text(TextosDeTickets.cerrarDetalle), findsOneWidget);
      expect(api.llamadas, isNot(contains('cerrar')));
      await tocar(t, find.text(TextosDeTickets.cerrarConfirmar));
      expect(api.llamadas, contains('cerrar'));
      expect(find.byType(TextField), findsNothing);
      expect(find.text(TextosDeTickets.abrirOtro), findsOneWidget);
    },
  );

  testWidgets('un ticket ajeno: error accionable y nada para escribir', (
    t,
  ) async {
    api.fallas['ver'] = sinRed;
    await abrir(t, '/soporte/tickets/ajeno');
    expect(find.text(sinRed.mensaje), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
  });

  for (final (nombre, ruta) in [
    ('ayuda', '/soporte/ayuda'),
    ('nuevo', '/soporte/tickets/nuevo'),
    ('lista', '/soporte/tickets'),
    ('hilo', '/soporte/tickets/$idTicket'),
    ('reclamo', '/pasanaku/reclamos/nuevo'),
  ]) {
    for (final brillo in Brightness.values) {
      testWidgets('accesible: $nombre · ${brillo.name}', (t) async {
        final s = t.ensureSemantics();
        tamano(t, const Size(360, 800));
        await t.pumpWidget(montarSoporte(ruta, api: api, brillo: brillo));
        await t.pumpAndSettle();
        await expectLater(t, meetsGuideline(androidTapTargetGuideline));
        await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(t, meetsGuideline(textContrastGuideline));
        s.dispose();
      });
    }
    testWidgets('con letra al 200 % no desborda: $nombre', (t) async {
      tamano(t, const Size(360, 800));
      await t.pumpWidget(montarSoporte(ruta, api: api, escala: 2));
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
    });
  }
}
