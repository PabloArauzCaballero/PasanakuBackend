import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/destinos_de_escritorio.dart';
import 'package:aportaya_movil/navegacion/escritorio/entrada_del_menu.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

/// H7 (CORR-D): el menú lateral de escritorio. Fijo (nada se pliega), cada entrada con su
/// ícono, sin «Inicio» (se vuelve con el logo), y se usa con teclado.
void main() {
  Future<List<String>> montar(WidgetTester t, String ubicacion) async {
    t.view.physicalSize = const Size(1280, 900);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final elegidas = <String>[];
    await t.pumpWidget(
      MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Scaffold(
          body: Row(
            children: [
              MenuLateral(ubicacion: ubicacion, alElegir: elegidas.add),
            ],
          ),
        ),
      ),
    );
    return elegidas;
  }

  testWidgets(
    'todas las entradas a la vista, cada una con ícono, sin «Inicio»',
    (t) async {
      await montar(t, '/billetera/inicio');
      final destinos = [for (final s in seccionesDelMenu) ...s.destinos];
      expect(find.byType(EntradaDelMenu), findsNWidgets(destinos.length));
      for (final d in destinos) {
        final entrada = find.widgetWithText(EntradaDelMenu, d.texto);
        expect(entrada, findsOneWidget, reason: d.texto);
        expect(
          find.descendant(of: entrada, matching: find.byIcon(d.icono)),
          findsOneWidget,
          reason: '${d.texto} sin ícono',
        );
      }
      for (final s in seccionesDelMenu) {
        expect(find.text(s.titulo), findsOneWidget);
      }
      expect(find.text('Inicio'), findsNothing);
      // Fijo: ningún control de plegar ni de expandir.
      expect(find.byType(ExpansionTile), findsNothing);
      expect(find.byIcon(Icons.expand_more), findsNothing);
    },
  );

  testWidgets('el logo vuelve a la billetera y una entrada navega a su ruta', (
    t,
  ) async {
    final elegidas = await montar(t, '/identidad/perfil');
    await t.tap(find.bySemanticsLabel('AportaYa, volver a la billetera'));
    await t.tap(find.text('Mis grupos'));
    expect(elegidas, ['/billetera/inicio', '/pasanaku/mi-estado']);
  });

  testWidgets('con teclado: Tab llega a la entrada y Enter la elige', (
    t,
  ) async {
    final elegidas = await montar(t, '/billetera/inicio');
    // Logo primero, después Billetera, Movimientos.
    for (var i = 0; i < 3; i++) {
      await t.sendKeyEvent(LogicalKeyboardKey.tab);
    }
    await t.pump();
    await t.sendKeyEvent(LogicalKeyboardKey.enter);
    await t.pump();
    expect(elegidas, ['/billetera/extracto']);
  });

  testWidgets('la entrada actual se anuncia seleccionada, no solo por color', (
    t,
  ) async {
    final semantica = t.ensureSemantics();
    await montar(t, '/pasanaku/grupos/abc');
    expect(
      t.getSemantics(find.widgetWithText(EntradaDelMenu, 'Mis grupos')),
      matchesSemantics(
        label: 'Mis grupos',
        isButton: true,
        isSelected: true,
        hasSelectedState: true,
        isFocusable: true,
        hasFocusAction: true,
        hasTapAction: true,
        hasEnabledState: false,
      ),
    );
    semantica.dispose();
  });

  test('destinoActivo: hojas de la billetera y dominios enteros', () {
    expect(destinoActivo('/billetera/inicio'), '/billetera/inicio');
    expect(
      destinoActivo('/billetera/extracto?cuenta=x'),
      '/billetera/extracto',
    );
    expect(destinoActivo('/billetera/transferir'), '/billetera/inicio');
    expect(destinoActivo('/pasanaku/grupos/g1/cobrar'), '/pasanaku/mi-estado');
    expect(destinoActivo('/pasanaku/escanear'), '/pasanaku/escanear');
    expect(destinoActivo('/identidad/dispositivos'), '/identidad/perfil');
    expect(destinoActivo('/soporte/ayuda'), '/soporte/ayuda');
  });
}
