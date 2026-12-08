import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _destinos = [
  (
    texto: 'Inicio',
    icono: Icons.home_outlined,
    iconoActivo: Icons.home,
    novedades: 0,
  ),
  (
    texto: 'Grupos',
    icono: Icons.group_outlined,
    iconoActivo: Icons.group,
    novedades: 0,
  ),
  (
    texto: 'Perfil',
    icono: Icons.person_outline,
    iconoActivo: Icons.person,
    novedades: 0,
  ),
];

/// Cuántas capas propias (`RepaintBoundary`) tiene el árbol de [tipo], sin contar las de
/// la app que lo rodea (Scaffold, rutas).
int _capasDe(WidgetTester t, Type tipo) => find
    .descendant(of: find.byType(tipo), matching: find.byType(RepaintBoundary))
    .evaluate()
    .length;

/// ¿La capa es el ancestro más cercano del que se busca?
bool _enSuCapa(WidgetTester t, Type tipo, Finder dentro) => find
    .ancestor(of: dentro, matching: find.byType(RepaintBoundary))
    .evaluate()
    .any(
      (capa) => find
          .descendant(
            of: find.byType(tipo),
            matching: find.byWidget(capa.widget),
          )
          .evaluate()
          .isNotEmpty,
    );

void main() {
  group('Capas propias en héroe y barra (H5.S3.M1)', () {
    testWidgets('correcto: la tarjeta héroe se pinta en su propia capa', (
      t,
    ) async {
      await t.pumpWidget(
        conTema(
          const EncabezadoDeSaldo(
            etiqueta: 'Disponible',
            etiquetaHablada: 'Saldo disponible',
            monto: '1240.00',
            moneda: 'BOB',
          ),
        ),
      );
      await t.pumpAndSettle();
      expect(
        _enSuCapa(t, EncabezadoDeSaldo, find.byType(DecoratedBox).first),
        isTrue,
      );
    });

    testWidgets('correcto: la barra de pestañas se pinta en su propia capa', (
      t,
    ) async {
      await t.pumpWidget(
        conTema(
          Scaffold(
            bottomNavigationBar: BarraPestanas(
              destinos: _destinos,
              actual: 0,
              onChanged: (_) {},
            ),
          ),
          pantallaEntera: true,
        ),
      );
      await t.pumpAndSettle();
      expect(
        _enSuCapa(t, BarraPestanas, find.byType(DecoratedBox).first),
        isTrue,
      );
    });

    testWidgets('límite: cambiar de pestaña no agrega ni quita capas', (
      t,
    ) async {
      var actual = 0;
      Widget barra() => conTema(
        Scaffold(
          bottomNavigationBar: BarraPestanas(
            destinos: _destinos,
            actual: actual,
            onChanged: (_) {},
          ),
        ),
        pantallaEntera: true,
      );
      await t.pumpWidget(barra());
      final antes = _capasDe(t, BarraPestanas);
      actual = 2;
      await t.pumpWidget(barra());
      await t.pumpAndSettle();
      expect(_capasDe(t, BarraPestanas), antes);
      expect(antes, greaterThanOrEqualTo(1));
    });

    testWidgets(
      'inválido: el héroe sin cifras ni acciones sigue teniendo capa',
      (t) async {
        await t.pumpWidget(
          conTema(
            const EncabezadoDeSaldo(
              etiqueta: 'Disponible',
              etiquetaHablada: 'Saldo disponible',
              monto: '0.00',
              moneda: 'BOB',
            ),
          ),
        );
        expect(_capasDe(t, EncabezadoDeSaldo), greaterThanOrEqualTo(1));
      },
    );
  });
}
