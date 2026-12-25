import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show SalidaRetiro, SalidaRetiroPosicionEnum;
import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu65_solicitar_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/previa_de_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu73_verificar_transparencia.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_transparencia.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

/// H6.S2.M6 y H6.S2.M8 (rediseño bancario): el sello de la cadena como héroe y el retiro con
/// hoja de confirmación. Datos SINTÉTICOS. Tres niveles: correcto, límite, inválido.
class _Retiro extends SolicitarRetiro {
  _Retiro({this.salida});
  final SalidaRetiro? salida;
  final enviados = <String>[];
  @override
  Future<SalidaRetiro?> build() async => null;
  @override
  Future<void> enviar({
    required String grupoId,
    required String participanteId,
    required String motivo,
    bool aceptaPlanDePago = false,
  }) async {
    enviados.add(motivo);
    state = AsyncData(salida);
  }
}

Widget _app(List<Override> o, Widget home) => ProviderScope(
  overrides: o,
  child: MaterialApp(
    theme: temaDesde(Tokens.claro, Brightness.light),
    home: home,
  ),
);

SalidaVerificacionCadena _cadena({
  bool integra = true,
  int bloques = 12,
  int? falla,
}) => SalidaVerificacionCadena(
  integra: integra,
  bloquesVerificados: bloques,
  primerBloqueFallido: falla,
  componenteFallido: falla == null
      ? null
      : SalidaVerificacionCadenaComponenteFallidoEnum.HASH_ANTERIOR,
);

void main() {
  void celular(WidgetTester t) {
    t.view.physicalSize = const Size(412, 915);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
  }

  Future<void> abrir(WidgetTester t, SalidaVerificacionCadena v) async {
    celular(t);
    await t.pumpWidget(
      _app([
        verificarCadenaProvider.overrideWith((ref, id) async => v),
      ], const PantallaTransparencia(grupoId: 'g1')),
    );
    await t.pump(const Duration(seconds: 1));
  }

  testWidgets('transparencia · correcto: cadena íntegra con su conteo', (
    t,
  ) async {
    await abrir(t, _cadena());
    expect(find.text('El registro está íntegro'), findsOneWidget);
    expect(find.text('12'), findsOneWidget);
    expect(find.text('Dónde falla'), findsNothing);
  });

  testWidgets('transparencia · límite: un solo bloque sigue siendo íntegra', (
    t,
  ) async {
    await abrir(t, _cadena(bloques: 1));
    expect(find.text('1'), findsOneWidget);
  });

  testWidgets('transparencia · inválido: cadena rota dice dónde falla', (
    t,
  ) async {
    await abrir(t, _cadena(integra: false, bloques: 7, falla: 5));
    expect(find.text('El registro está íntegro'), findsNothing);
    expect(find.text('El registro no verifica'), findsOneWidget);
    expect(find.text('Dónde falla'), findsOneWidget);
    expect(find.textContaining('Desde el bloque 5'), findsOneWidget);
  });

  testWidgets('transparencia · sin bloques no es cadena rota', (t) async {
    await abrir(t, _cadena(bloques: 0));
    expect(find.textContaining('Todavía no hay registros'), findsOneWidget);
    expect(find.text('Dónde falla'), findsNothing);
  });

  Future<_Retiro> abrirRetiro(WidgetTester t, SalidaRetiro? salida) async {
    celular(t);
    final r = _Retiro(salida: salida);
    await t.pumpWidget(
      _app([
        solicitarRetiroProvider.overrideWith(() => r),
        previaDeRetiroProvider.overrideWith(
          (ref, id) async => PreviaDeRetiro(
            posicion: PreviaDeRetiroPosicionEnum.NEUTRA,
            momento: PreviaDeRetiroMomentoEnum.AL_INSTANTE,
          ),
        ),
      ], const PantallaRetiro(grupoId: 'g1', participanteId: 'p1')),
    );
    await t.pump(const Duration(seconds: 1));
    return r;
  }

  testWidgets('retiro · inválido: motivo corto no abre la hoja', (t) async {
    final r = await abrirRetiro(t, null);
    await t.enterText(find.byType(TextField).first, 'corto');
    await t.pump();
    await t.tap(find.text('Solicitar el retiro'), warnIfMissed: false);
    await t.pump(const Duration(milliseconds: 400));
    expect(find.text('¿Pedir tu retiro?'), findsNothing);
    expect(r.enviados, isEmpty);
  });

  testWidgets('retiro · correcto: la hoja confirma y recién ahí envía', (
    t,
  ) async {
    final r = await abrirRetiro(
      t,
      SalidaRetiro(
        solicitudId: 's1',
        posicion: SalidaRetiroPosicionEnum.DEUDORA,
      ),
    );
    await t.enterText(find.byType(TextField).first, 'Me mudo de ciudad');
    await t.pump();
    await t.tap(find.text('Solicitar el retiro'));
    await t.pump();
    await t.pump(const Duration(seconds: 1));
    expect(find.text('¿Pedir tu retiro?'), findsOneWidget);
    expect(r.enviados, isEmpty, reason: 'la hoja todavía no envió nada');
    await t.tap(find.text('Sí, pedir el retiro'));
    await t.pump(const Duration(milliseconds: 600));
    expect(r.enviados, ['Me mudo de ciudad']);
    expect(find.text('Con deuda'), findsOneWidget);
  });

  testWidgets('retiro · límite: posición neutra se muestra «En cero»', (
    t,
  ) async {
    await abrirRetiro(
      t,
      SalidaRetiro(
        solicitudId: 's2',
        posicion: SalidaRetiroPosicionEnum.NEUTRA,
      ),
    );
    await t.enterText(find.byType(TextField).first, 'Motivo de diez letras');
    await t.pump();
    await t.tap(find.text('Solicitar el retiro'));
    await t.pump();
    await t.pump(const Duration(seconds: 1));
    await t.tap(find.text('Sí, pedir el retiro'));
    await t.pump(const Duration(milliseconds: 600));
    expect(find.text('En cero'), findsOneWidget);
  });
}
