import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/marco_de_escaneo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// H6.S2.M10: el marco del visor de QR. La cámara real no existe en `flutter test`; el marco
/// es independiente de ella (se monta sobre un fondo cualquiera). Tres niveles.
Widget _app({
  required bool reducir,
  bool rechazado = false,
  String pista = 'Centrá el QR',
}) => MaterialApp(
  theme: temaDesde(Tokens.claro, Brightness.light),
  home: MediaQuery(
    data: MediaQueryData(disableAnimations: reducir),
    child: Scaffold(
      body: SizedBox(
        width: 300,
        height: 300,
        child: MarcoDeEscaneo(pista: pista, rechazado: rechazado),
      ),
    ),
  ),
);

void main() {
  testWidgets('correcto: al abrirse el marco se cierra animado', (t) async {
    await t.pumpWidget(_app(reducir: false));
    await t.pump();
    expect(t.hasRunningAnimations, isTrue);
    await t.pump(const Duration(seconds: 2));
    expect(t.hasRunningAnimations, isFalse, reason: 'no anima en bucle');
    expect(find.text('Centrá el QR'), findsOneWidget);
  });

  testWidgets('límite: con reducir movimiento aparece quieto de una vez', (
    t,
  ) async {
    await t.pumpWidget(_app(reducir: true));
    await t.pump();
    await t.pump(const Duration(milliseconds: 1));
    expect(t.hasRunningAnimations, isFalse);
  });

  testWidgets('inválido: lo rechazado lleva su aviso en texto, no solo color', (
    t,
  ) async {
    await t.pumpWidget(
      _app(
        reducir: false,
        rechazado: true,
        pista: 'Ese QR no es una invitación',
      ),
    );
    await t.pump(const Duration(seconds: 2));
    expect(find.text('Ese QR no es una invitación'), findsOneWidget);
    expect(t.takeException(), isNull);
  });
}
