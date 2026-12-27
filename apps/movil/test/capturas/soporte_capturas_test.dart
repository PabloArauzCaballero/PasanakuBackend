@Tags(['capturas'])
library;

import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:aportaya_movil/pantallas/pasanaku/reclamo_ingresado.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cargar_fuentes_de_aplicacion.dart';
import '../widget/soporte/apoyo.dart';
import '../widget/soporte/apoyo_de_reclamos.dart';

/// Capturas de CU-160 y CU-52 con dobles declarados. No se versionan (regla 95.7): van a
/// `.playwright/movil/soporte/` con `--update-goldens`.
const _destino = '../../../../.playwright/movil/soporte/';

ApiFalsa _api() => ApiFalsa()
  ..ticket = ticketDePrueba(
    estado: EstadoDeTicket.enAtencion,
    referencia: 'MOVIMIENTO',
    ultima: 4,
  )
  ..tickets = [
    ticketDePrueba(estado: EstadoDeTicket.esperandoPersona, noLeidos: 2),
    ticketDePrueba(
      id: 'b',
      asunto: 'No me llega el código para entrar desde mi teléfono nuevo',
    ),
    ticketDePrueba(
      id: 'c',
      asunto: 'Consulta por la tienda',
      estado: EstadoDeTicket.resuelto,
    ),
    ticketDePrueba(
      id: 'd',
      asunto: 'Cambiar mi correo',
      estado: EstadoDeTicket.cerrado,
    ),
  ]
  ..mensajes = [
    mensajeDePrueba(
      1,
      texto:
          'Hice el pago por QR ayer a la tarde. El banco me lo descontó pero acá sigue pendiente.',
    ),
    mensajeDePrueba(
      2,
      mio: false,
      texto: '¡Hola! Ya lo estamos mirando. ¿Nos mandás la captura del banco?',
    ),
    mensajeDePrueba(3, texto: 'Acá va', adjunto: 'adj-1'),
    mensajeDePrueba(
      4,
      mio: false,
      texto:
          'Gracias. Encontramos tu pago: en unos minutos lo vas a ver acreditado.',
    ),
  ];

Future<Uint8List> _comprobante() async {
  final r = ui.PictureRecorder();
  Canvas(r)
    ..drawColor(const Color(0xFFE8EEF4), BlendMode.src)
    ..drawRect(
      const Rect.fromLTWH(60, 40, 200, 30),
      Paint()..color = const Color(0xFF6B7C8F),
    )
    ..drawRect(
      const Rect.fromLTWH(60, 90, 280, 16),
      Paint()..color = const Color(0xFFB4C0CC),
    );
  final png = await (await r.endRecording().toImage(
    400,
    300,
  )).toByteData(format: ui.ImageByteFormat.png);
  return Uint8List.view(png!.buffer);
}

void main() {
  late Uint8List imagen;
  setUpAll(() async {
    await cargarFuentesDeAplicacion();
    imagen = await _comprobante();
  });

  final vistas =
      <
        String,
        (String, ApiFalsa Function(), Future<void> Function(WidgetTester)?)
      >{
        '1-ayuda': ('/soporte/ayuda', _api, null),
        '14-ayuda-opciones': (
          '/soporte/ayuda',
          _api,
          (t) => t.tap(find.text(TextosDeTickets.escribinos)),
        ),
        '2-nuevo': (
          '/soporte/tickets/nuevo?referenciaTipo=MOVIMIENTO&referenciaId=$idMovimiento',
          _api,
          null,
        ),
        '3-nuevo-errores': (
          '/soporte/tickets/nuevo',
          _api,
          (t) => t.tap(find.text(TextosDeTickets.enviarTicket)),
        ),
        '4-lista': ('/soporte/tickets', _api, null),
        '5-lista-vacia': ('/soporte/tickets', () => _api()..tickets = [], null),
        '6-lista-error': (
          '/soporte/tickets',
          () => _api()..fallas['listar'] = sinRed,
          null,
        ),
        '7-hilo': ('/soporte/tickets/$idTicket', _api, null),
        '8-hilo-abierto': (
          '/soporte/tickets/$idTicket',
          () => ApiFalsa()..mensajes = _api().mensajes.take(1).toList(),
          null,
        ),
        '9-hilo-fallo': (
          '/soporte/tickets/$idTicket',
          () => _api()..fallas['escribir'] = sinRed,
          (t) async {
            await t.tap(find.byTooltip(TextosDeTickets.adjuntar));
            await t.pumpAndSettle();
            await t.enterText(find.byType(TextField), 'Sigue sin aparecer');
            await t.pump();
            await t.tap(find.byTooltip(TextosDeTickets.enviar));
          },
        ),
        '10-hilo-cerrado': (
          '/soporte/tickets/$idTicket',
          () => _api()..ticket = ticketDePrueba(estado: EstadoDeTicket.cerrado),
          null,
        ),
        '11-cerrar': (
          '/soporte/tickets/$idTicket',
          _api,
          (t) => t.tap(find.text(TextosDeTickets.cerrar)),
        ),
        '20-encuesta': (
          '/soporte/tickets/$idTicket',
          () => _api()
            ..ticket = ticketDePrueba(
              estado: EstadoDeTicket.cerrado,
              sePuedeCalificar: true,
            ),
          (t) => t.tap(find.text(TextosDeTickets.encuestaEnviar)),
        ),
        '21-encuesta-hecha': (
          '/soporte/tickets/$idTicket',
          () => _api()
            ..ticket = ticketDePrueba(
              estado: EstadoDeTicket.cerrado,
              puntaje: 4,
            ),
          null,
        ),
        '18-entrega-contestar': (
          '/soporte/tickets/$idTicket',
          () => ApiFalsa()
            ..ticket = ticketDePrueba(
              asunto: 'Un negocio dice que ya te entregó tu compra',
              ultima: 0,
              referencia: 'COMPRA',
              reclamo: reclamoDeEntrega(),
            )
            ..mensajes = [],
          null,
        ),
        '19-entrega-resuelta': (
          '/soporte/tickets/$idTicket',
          () => ApiFalsa()
            ..ticket = ticketDePrueba(
              asunto: 'Un negocio dice que ya te entregó tu compra',
              estado: EstadoDeTicket.resuelto,
              referencia: 'COMPRA',
              reclamo: reclamoDeEntrega(
                estado: 'RESUELTO',
                resolucion: 'CLIENTE',
              ),
            )
            ..mensajes = [
              mensajeDePrueba(
                1,
                texto: 'Nunca vino. Lo esperé todo el martes.',
              ),
              mensajeDePrueba(
                2,
                mio: false,
                texto: 'El negocio no mandó ninguna prueba de la entrega.',
              ),
            ],
          null,
        ),
        '12-reclamo': ('/pasanaku/reclamos/nuevo', _api, null),
      };

  for (final (nombre, s) in [
    ('360x800', const Size(360, 800)),
    ('768x1024', const Size(768, 1024)),
    ('1280x800', const Size(1280, 800)),
  ]) {
    for (final brillo in Brightness.values) {
      Future<void> foto(WidgetTester t, String vista) async {
        await t.runAsync(() async {
          for (final e in find.byType(Image).evaluate()) {
            await precacheImage((e.widget as Image).image, e);
          }
        });
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('$_destino${vista}_${nombre}_${brillo.name}.png'),
        );
      }

      vistas.forEach((vista, v) {
        testWidgets('$vista · $nombre · ${brillo.name}', (t) async {
          tamano(t, s);
          await t.pumpWidget(
            montarSoporte(v.$1, api: v.$2()..foto = imagen, brillo: brillo),
          );
          await t.pumpAndSettle();
          await v.$3?.call(t);
          await t.pumpAndSettle();
          await foto(t, vista);
        });
      });

      for (final (vista, items, estado) in [
        ('15-mis-reclamos', reclamosVariados(), 200),
        ('16-mis-reclamos-vacia', <Map<String, Object?>>[], 200),
        ('17-mis-reclamos-error', <Map<String, Object?>>[], 0),
      ]) {
        testWidgets('$vista · $nombre · ${brillo.name}', (t) async {
          tamano(t, vista.startsWith('15') ? Size(s.width, 1500) : s);
          final servidor = ServidorDeReclamos()
            ..paginas.add((estado, pagina(items)));
          await t.pumpWidget(
            montarSoporte(
              '/pasanaku/reclamos',
              api: _api(),
              dio: servidor.dio(),
              brillo: brillo,
            ),
          );
          await t.pumpAndSettle();
          await foto(t, vista);
        });
      }

      testWidgets('13-reclamo-hecho · $nombre · ${brillo.name}', (t) async {
        tamano(t, s);
        final oscuro = brillo == Brightness.dark;
        await t.pumpWidget(
          MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: temaDesde(oscuro ? Tokens.oscuro : Tokens.claro, brillo),
            home: ReclamoIngresado(
              reclamo: SalidaReclamoPropio(
                reclamoId: 'r',
                codigo: 'REC-2026-000123',
                estado: SalidaReclamoPropioEstadoEnum.INGRESADO,
                plazoRespuesta: DateTime.utc(2026, 12, 29, 14),
                diasHabilesPlazo: 5,
              ),
            ),
          ),
        );
        await foto(t, '13-reclamo-hecho');
      });
    }
  }
}
