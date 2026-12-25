import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_cesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// H6.S2.M8 · la comparación del traspaso: lado a lado cuando hay ancho, apilada en teléfono
/// angosto. Datos SINTÉTICOS.
IntegranteDelGrupo _i(int n, {required bool yo, int? turno}) =>
    IntegranteDelGrupo(
      numero: n,
      cupoId: yo ? 'c' : null,
      usuarioId: 'u$n',
      nombre: yo ? 'Yo' : 'Ana Prueba',
      estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
      esOrganizador: false,
      soyYo: yo,
      turno: turno,
    );

void main() {
  Future<void> montar(
    WidgetTester t,
    double ancho, {
    IntegranteDelGrupo? entrante,
    String? rechazo,
    int? turno = 3,
  }) async {
    t.view.physicalSize = Size(ancho, 900);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(
      MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Scaffold(
          body: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: TarjetaDeCesion(
              mio: _i(1, yo: true, turno: turno),
              nombreDelGrupo: 'Vecinos del barrio',
              entrante: entrante,
              rechazo: rechazo,
            ),
          ),
        ),
      ),
    );
    await t.pumpAndSettle();
  }

  testWidgets(
    'correcto: con ancho, quien entrega y quien recibe van lado a lado',
    (t) async {
      await montar(t, 900, entrante: _i(2, yo: false));
      final entrega = t.getTopLeft(find.text('ENTREGÁS'));
      final recibe = t.getTopLeft(find.text('RECIBE'));
      expect(recibe.dy, entrega.dy, reason: 'misma altura: lado a lado');
      expect(recibe.dx, greaterThan(entrega.dx + 200));
      expect(find.text('Ana Prueba'), findsOneWidget);
    },
  );

  testWidgets('límite: en teléfono angosto se apilan, sin desborde', (t) async {
    await montar(t, 360, entrante: _i(2, yo: false));
    final entrega = t.getTopLeft(find.text('ENTREGÁS'));
    final recibe = t.getTopLeft(find.text('RECIBE'));
    expect(recibe.dy, greaterThan(entrega.dy));
    expect(t.takeException(), isNull);
  });

  testWidgets(
    'límite: justo en el corte (ancho de tarjeta 520) pasa a dos columnas',
    (t) async {
      await montar(
        t,
        520 + 2 * Espacio.s4 + 2 * Espacio.s4,
        entrante: _i(2, yo: false),
      );
      expect(t.takeException(), isNull);
    },
  );

  testWidgets(
    'inválido: sin entrante elegido ni turno no rompe y el rechazo se ve',
    (t) async {
      await montar(
        t,
        900,
        turno: null,
        rechazo: 'Ese cupo no se puede traspasar',
      );
      expect(find.text('Sin turno todavía'), findsOneWidget);
      expect(find.text('Ese cupo no se puede traspasar'), findsOneWidget);
      expect(find.text('Ana Prueba'), findsNothing);
    },
  );
}
