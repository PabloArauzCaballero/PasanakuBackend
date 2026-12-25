import 'package:aportaya_diseno/atomos/heroe_de_texto.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

const _tag = 'grupo-42';

class _Origen extends StatelessWidget {
  const _Origen();

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Column(
      children: [
        const HeroeDeTexto(
          etiqueta: _tag,
          texto: 'Pasanaku de la oficina',
          estilo: TextStyle(fontSize: 16),
        ),
        TextButton(
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => const Scaffold(
                body: PantallaConCabecera(
                  titulo: 'Pasanaku de la oficina',
                  heroe: _tag,
                  cuerpo: SizedBox.expand(),
                ),
              ),
            ),
          ),
          child: const Text('abrir'),
        ),
      ],
    ),
  );
}

Widget _app({bool reducido = false}) => MaterialApp(
  theme: temaDesde(Tokens.claro, Brightness.light),
  builder: (context, child) => MediaQuery(
    data: MediaQuery.of(context).copyWith(disableAnimations: reducido),
    child: child!,
  ),
  home: const _Origen(),
);

/// H5.S2.M3: el nombre de la tarjeta del grupo viaja al título del detalle.
void main() {
  testWidgets(
    'correcto: al abrir, el nombre vuela y termina como título grande',
    (tester) async {
      await tester.pumpWidget(_app());
      await tester.tap(find.text('abrir'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      // A mitad del vuelo el texto existe una sola vez en el overlay (la ruta destino aún
      // no pintó el suyo): no hay dos nombres compitiendo.
      expect(find.text('Pasanaku de la oficina'), findsWidgets);
      await tester.pumpAndSettle();
      final texto = tester.widget<Text>(
        find.text('Pasanaku de la oficina').last,
      );
      expect(texto.style!.fontSize, Tipo.tituloPantalla.fontSize);
    },
  );

  testWidgets('límite: con reducir movimiento llega de una vez, sin errores', (
    tester,
  ) async {
    await tester.pumpWidget(_app(reducido: true));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.byType(PantallaConCabecera), findsOneWidget);
  });

  testWidgets(
    'inválido: dos héroes con la misma etiqueta en una pantalla fallan al volar',
    (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: Column(
                children: [
                  const HeroeDeTexto(
                    etiqueta: 'x',
                    texto: 'a',
                    estilo: TextStyle(),
                  ),
                  const HeroeDeTexto(
                    etiqueta: 'x',
                    texto: 'b',
                    estilo: TextStyle(),
                  ),
                  TextButton(
                    onPressed: () => Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const Scaffold(
                          body: HeroeDeTexto(
                            etiqueta: 'x',
                            texto: 'c',
                            estilo: TextStyle(),
                          ),
                        ),
                      ),
                    ),
                    child: const Text('abrir'),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text('abrir'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isA<FlutterError>());
    },
  );
}
