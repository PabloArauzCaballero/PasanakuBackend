import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/puertos/biometria.dart';
import 'package:aportaya_movil/dominio/vigilante_de_sesion.dart';
import 'package:aportaya_movil/pantallas/identidad/capa_de_bloqueo.dart';
import 'package:aportaya_movil/proveedores/biometria.dart';
import 'package:aportaya_movil/proveedores/bloqueo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Entrar con Face ID en el iPhone y con huella en Android (2026-12-09).
void main() {
  setUp(
    () => TestWidgetsFlutterBinding.instance.handleAppLifecycleStateChanged(
      AppLifecycleState.resumed,
    ),
  );

  Future<ControlDeBloqueo> montar(
    WidgetTester tester,
    TargetPlatform plataforma,
    _BiometriaFalsa biometria,
  ) async {
    final control = ControlDeBloqueo(esWeb: false)
      ..bloquear(MotivoDeBloqueo.arranque);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          bloqueoProvider.overrideWith((_) => control),
          biometriaProvider.overrideWithValue(biometria),
        ],
        child: MaterialApp(
          theme: temaDesde(
            Tokens.claro,
            Brightness.light,
          ).copyWith(platform: plataforma),
          home: CapaDeBloqueo(
            hijo: const Scaffold(body: Text('Contenido')),
            onIngresarDeNuevo: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return control;
  }

  testWidgets('iPhone: el candado ofrece Face ID y al confirmarlo entra', (
    tester,
  ) async {
    final biometria = _BiometriaFalsa()..resultado = false;
    final control = await montar(tester, TargetPlatform.iOS, biometria);
    expect(find.text('Entrar con Face ID o código'), findsOneWidget);
    expect(find.text('Entrar con huella o PIN'), findsNothing);

    biometria.resultado = true;
    await tester.tap(find.text('Entrar con Face ID o código'));
    await tester.pumpAndSettle();
    expect(control.bloqueada, isFalse);
  });

  testWidgets('Android: el candado sigue ofreciendo huella o PIN', (
    tester,
  ) async {
    await montar(tester, TargetPlatform.android, _BiometriaFalsa());
    expect(find.text('Entrar con huella o PIN'), findsOneWidget);
    expect(find.text('Entrar con Face ID o código'), findsNothing);
  });
}

class _BiometriaFalsa implements Biometria {
  bool resultado = false;

  @override
  Future<bool> disponible() async => true;

  @override
  Future<bool> confirmar(String motivo) async => resultado;
}
