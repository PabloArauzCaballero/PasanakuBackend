import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_movil/dominio/error_de_red.dart';
import 'package:aportaya_movil/pantallas/pasanaku/mis_reclamos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_reclamo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_del_reclamo.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'apoyo.dart';
import 'apoyo_de_reclamos.dart';

/// CU-52 contra `listarMisReclamos` del cliente generado, con los interceptores reales.
void main() {
  late ServidorDeReclamos servidor;
  setUp(() => servidor = ServidorDeReclamos());

  Future<void> abrir(
    WidgetTester t, {
    String ruta = '/pasanaku/reclamos',
    Size s = const Size(360, 3000),
    Brightness brillo = Brightness.light,
    double escala = 1,
  }) async {
    tamano(t, s);
    await t.pumpWidget(
      montarSoporte(
        ruta,
        api: ApiFalsa(),
        dio: servidor.dio(),
        brillo: brillo,
        escala: escala,
      ),
    );
    await t.pumpAndSettle();
  }

  Finder en(int n, String texto) => find.descendant(
    of: find.byType(TarjetaDeReclamo).at(n),
    matching: find.text(texto),
  );

  Finder enParte(int n, String texto) => find.descendant(
    of: find.byType(TarjetaDeReclamo).at(n),
    matching: find.textContaining(texto),
  );

  testWidgets('correcto: cada uno dice en qué está, hasta cuándo y qué se le '
      'respondió', (t) async {
    servidor.paginas.add((200, pagina(reclamosVariados())));
    await abrir(t);
    expect(find.byType(TarjetaDeReclamo), findsNWidgets(4));
    expect(en(0, 'REC-2026-000001 · Mi billetera'), findsOneWidget);
    expect(en(0, 'Recibido'), findsOneWidget);
    expect(en(0, 'Importe que reclamás: Bs 1.240,50'), findsOneWidget);
    expect(en(0, 'Lo hiciste el 21 dic 2026'), findsOneWidget);
    expect(en(0, 'Te respondemos hasta el 28 dic 2026'), findsOneWidget);
    expect(en(1, 'Lo estamos analizando'), findsOneWidget);
    expect(en(1, TextosDelReclamo.prorrogado), findsOneWidget);
    // Vencido: ya no se promete una fecha que pasó, y se dice adónde ir.
    expect(en(2, TextosDelReclamo.vencidoTitulo), findsOneWidget);
    expect(enParte(2, TextosDelReclamo.plazo), findsNothing);
    expect(en(3, 'En parte a tu favor'), findsOneWidget);
    expect(
      en(
        3,
        'Te devolvimos una de las dos comisiones. La otra corresponde a otro retiro.',
      ),
      findsOneWidget,
    );
    expect(enParte(3, TextosDelReclamo.plazo), findsNothing);
  });

  testWidgets(
    'límite: la página siguiente pide desde la última y no repite; si '
    'falla, queda lo que se veía',
    (t) async {
      const fecha = '2026-12-22T03:00:00.000Z';
      const id = '00000000-0000-4000-8000-000000000002';
      servidor.paginas.addAll([
        (
          200,
          pagina(
            [reclamoDePrueba(1), reclamoDePrueba(2)],
            fecha: fecha,
            id: id,
          ),
        ),
        (0, null),
        (200, pagina([reclamoDePrueba(2), reclamoDePrueba(3)])),
      ]);
      await abrir(t);
      await t.tap(find.text(TextosDelReclamo.verMas));
      await t.pumpAndSettle();
      expect(find.text(ErrorDeRed().mensaje), findsOneWidget);
      expect(find.byType(TarjetaDeReclamo), findsNWidgets(2));
      await t.tap(find.text(TextosDelReclamo.verMas));
      await t.pumpAndSettle();
      expect(find.byType(TarjetaDeReclamo), findsNWidgets(3));
      expect(find.text(TextosDelReclamo.verMas), findsNothing);
      final q = servidor.pedidos.last.queryParameters;
      expect(q['despuesDeId'], id);
      expect(DateTime.parse('${q['despuesDeFecha']}'), DateTime.parse(fecha));
    },
  );

  testWidgets('límite: sin reclamos, orienta y lleva a hacer uno; al volver se '
      'pide de nuevo', (t) async {
    servidor.paginas.addAll([
      (200, pagina([])),
      (200, pagina([reclamoDePrueba(1)])),
    ]);
    await abrir(t, s: const Size(360, 800));
    expect(find.text(TextosDelReclamo.sinReclamos), findsOneWidget);
    await t.tap(find.text(TextosDelReclamo.titulo));
    await t.pumpAndSettle();
    expect(find.text(TextosDelReclamo.enviar), findsOneWidget);
    Navigator.of(t.element(find.text(TextosDelReclamo.enviar))).pop();
    await t.pumpAndSettle();
    expect(find.byType(TarjetaDeReclamo), findsOneWidget);
  });

  testWidgets('inválido: un 503 no muestra lo crudo y se puede reintentar', (
    t,
  ) async {
    servidor.paginas.addAll([
      (
        503,
        {
          'codigo': 'AP-GW-503',
          'mensaje': 'crudo',
          'detalle': <String, Object?>{},
          'trazaId': 't-1',
        },
      ),
      (200, pagina([reclamoDePrueba(1)])),
    ]);
    await abrir(t, s: const Size(360, 800));
    expect(find.textContaining('no está disponible'), findsOneWidget);
    expect(find.text('crudo'), findsNothing);
    await t.tap(find.textContaining('intentar'));
    await t.pumpAndSettle();
    expect(find.byType(TarjetaDeReclamo), findsOneWidget);
  });

  testWidgets('sin señal, el título no se repite en el detalle', (t) async {
    servidor.paginas.add((0, null));
    await abrir(t, s: const Size(360, 800));
    expect(find.textContaining('Sin conexión'), findsOneWidget);
    expect(find.text(ErrorDeRed().mensaje), findsOneWidget);
  });

  testWidgets('se llega desde Escribinos, en Ayuda', (t) async {
    servidor.paginas.add((200, pagina([reclamoDePrueba(1)])));
    await abrir(t, ruta: '/soporte/ayuda', s: const Size(360, 800));
    await t.tap(find.text(TextosDeTickets.escribinos));
    await t.pumpAndSettle();
    await t.ensureVisible(find.text(TextosDeTickets.misReclamos));
    await t.tap(find.text(TextosDeTickets.misReclamos));
    await t.pumpAndSettle();
    expect(find.byType(TarjetaDeReclamo), findsOneWidget);
  });

  test('cada estado y cada resultado del contrato tiene su texto', () {
    final estados = MiReclamoEstadoEnum.values.map(
      (e) => estadoDelReclamo(e).texto,
    );
    final resultados = MiReclamoResultadoEnum.values.map(resultadoDelReclamo);
    expect({...estados, ...resultados}, hasLength(9));
  });

  for (final brillo in Brightness.values) {
    testWidgets('accesible · ${brillo.name}', (t) async {
      final s = t.ensureSemantics();
      servidor.paginas.add((200, pagina(reclamosVariados())));
      await abrir(t, brillo: brillo);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      s.dispose();
    });
  }

  testWidgets('con letra al 200 % no desborda', (t) async {
    servidor.paginas.add((
      200,
      pagina(
        reclamosVariados(),
        fecha: '2026-12-22T03:00:00Z',
        id: '00000000-0000-4000-8000-000000000004',
      ),
    ));
    await abrir(t, escala: 2, s: const Size(360, 5000));
    expect(t.takeException(), isNull);
  });
}
