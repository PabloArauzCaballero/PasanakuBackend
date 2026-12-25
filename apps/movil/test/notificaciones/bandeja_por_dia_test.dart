import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

Notificacion aviso(String id, DateTime cuando, {bool leida = false}) =>
    Notificacion(
      id: id,
      titulo: 'Aviso $id',
      detalle: 'Detalle $id',
      cuando: cuando,
      tono: 'info',
      leida: leida,
    );

class _BandejaDePrueba extends BandejaNotificaciones {
  _BandejaDePrueba(this.inicial);
  final List<Notificacion> inicial;
  @override
  List<Notificacion> build() => inicial;
}

/// H6.S4.M4: la bandeja agrupada por día, con las no leídas dichas en palabras.
void main() {
  final ahora = DateTime(2026, 12, 8, 10);

  group('etiquetaDeDia', () {
    test('correcto: hoy y ayer', () {
      expect(etiquetaDeDia(DateTime(2026, 12, 8), ahora), 'Hoy');
      expect(etiquetaDeDia(DateTime(2026, 12, 7), ahora), 'Ayer');
    });
    test('límite: un minuto después de medianoche sigue siendo hoy', () {
      expect(
        etiquetaDeDia(
          DateTime(2026, 12, 8, 0, 1),
          DateTime(2026, 12, 8, 23, 59),
        ),
        'Hoy',
      );
    });
    test('límite: ayer cruzando mes y año', () {
      expect(
        etiquetaDeDia(DateTime(2025, 12, 31), DateTime(2026, 1, 1, 8)),
        'Ayer',
      );
    });
    test('antes de ayer: dd/mm/aaaa con ceros', () {
      expect(etiquetaDeDia(DateTime(2026, 11, 3), ahora), '03/11/2026');
    });
  });

  group('agruparPorDia', () {
    test('correcto: del día más nuevo al más viejo', () {
      final g = agruparPorDia([
        aviso('a', DateTime(2026, 12, 6, 9)),
        aviso('b', DateTime(2026, 12, 8, 9)),
        aviso('c', DateTime(2026, 12, 8, 7)),
      ]);
      expect(g.map((x) => x.dia.day), [8, 6]);
      expect(g.first.avisos.map((a) => a.id), ['b', 'c']);
    });
    test('límite: lista vacía y un solo aviso', () {
      expect(agruparPorDia(const []), isEmpty);
      expect(agruparPorDia([aviso('a', ahora)]), hasLength(1));
    });
  });

  Widget pantalla(List<Notificacion> avisos) => ProviderScope(
    overrides: [bandejaProvider.overrideWith(() => _BandejaDePrueba(avisos))],
    child: MaterialApp(
      theme: temaDesde(Tokens.claro, Brightness.light),
      home: const PantallaDeBandeja(),
    ),
  );

  testWidgets('muestra un encabezado por día con las no leídas en palabras', (
    tester,
  ) async {
    final hoy = DateTime.now();
    await tester.pumpWidget(
      pantalla([
        aviso('a', hoy),
        aviso('b', hoy, leida: true),
        aviso('c', hoy.subtract(const Duration(days: 5))),
      ]),
    );
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Hoy · 1 sin leer'), findsOneWidget);
    expect(find.textContaining('· 1 sin leer'), findsNWidgets(2));
    expect(find.text('Aviso a'), findsOneWidget);
  });

  testWidgets('inválido/vacío: orienta en vez de dejar la pantalla en blanco', (
    tester,
  ) async {
    await tester.pumpWidget(pantalla(const []));
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Todavía no tenés avisos'), findsOneWidget);
    expect(
      find.text('Esta lista junta los avisos sobre tu cuenta.'),
      findsOneWidget,
    );
  });
}
