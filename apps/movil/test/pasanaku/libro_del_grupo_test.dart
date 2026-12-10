import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu73_verificar_transparencia.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/libro_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_transparencia.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Doble del contrato `PuertoLibroDelGrupo` (regla 65): ningún servicio publica todavía la
/// lectura del mayor por grupo. Verificado contra el doble, no contra el mayor real.
class _Doble implements PuertoLibroDelGrupo {
  _Doble(this.r);
  final Future<LibroDelGrupo?> Function() r;
  @override
  Future<LibroDelGrupo?> leer(String grupoId) => r();
}

LibroDelGrupo _libro(List<LineaDelLibro> l, {String pozo = '1250.50'}) =>
    LibroDelGrupo(pozo: pozo, moneda: 'BOB', lineas: l);

LineaDelLibro _l(String id, String monto) => LineaDelLibro(
  id: id,
  concepto: 'Aporte $id',
  monto: monto,
  moneda: 'BOB',
  fecha: DateTime.utc(2026, 12, 9),
);

/// H6.S2.M6 · pozo y libro del grupo, en los tres niveles del contrato.
void main() {
  Future<void> montar(
    WidgetTester tester,
    Future<LibroDelGrupo?> Function() r,
  ) async {
    tester.view.physicalSize = const Size(412, 2200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        // Igual que en main.dart: sin reintentos automáticos.
        retry: (retryCount, error) => null,
        overrides: [
          puertoLibroDelGrupoProvider.overrideWithValue(_Doble(r)),
          verificarCadenaProvider.overrideWith(
            (ref, id) async =>
                SalidaVerificacionCadena(integra: true, bloquesVerificados: 12),
          ),
        ],
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const PantallaTransparencia(grupoId: 'g'),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets(
    'correcto: el pozo es el héroe y cada línea del libro se lista con su signo',
    (tester) async {
      await montar(
        tester,
        () async => _libro([_l('1', '250.00'), _l('2', '-100.00')]),
      );
      expect(find.text('Pozo del grupo'), findsOneWidget);
      expect(find.textContaining('1.250'), findsWidgets);
      expect(find.text('Aporte 1'), findsOneWidget);
      expect(find.text('Aporte 2'), findsOneWidget);
      expect(find.text('El registro está íntegro'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: sin movimientos el vacío orienta y no se inventa un pozo',
    (tester) async {
      await montar(tester, () async => _libro(const [], pozo: '0.00'));
      expect(find.textContaining('Todavía no hay movimientos'), findsOneWidget);
      expect(find.text('Pozo del grupo'), findsNothing);
    },
  );

  testWidgets('límite: 300 líneas no rompen la pantalla', (tester) async {
    await montar(
      tester,
      () async => _libro([for (var i = 0; i < 300; i++) _l('$i', '1.00')]),
    );
    expect(tester.takeException(), isNull);
    expect(find.text('Pozo del grupo'), findsOneWidget);
  });

  testWidgets(
    'inválido: el mayor cae → error accionable, el sello sigue visible',
    (tester) async {
      await montar(tester, () async => throw Exception('mayor caído'));
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Pozo del grupo'), findsNothing);
      expect(find.text('El registro está íntegro'), findsOneWidget);
    },
  );

  testWidgets('inválido: sin contrato (null) no dibuja pozo ni libro', (
    tester,
  ) async {
    await montar(tester, () async => null);
    expect(find.text('Pozo del grupo'), findsNothing);
    expect(find.text('Movimientos del grupo'), findsNothing);
    expect(find.text('El registro está íntegro'), findsOneWidget);
  });
}
