import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/acciones_de_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// UX-M-12: con tope 0 la app decía «Ya organizás 0 grupos, el máximo». Ahora dice que
/// la cuenta todavía no puede y ofrece revisar la verificación, sin inventar la causa.
/// Y el contador sale de la lista que se ve, no de `mis-limites`. Datos sintéticos.
MisLimites _limites(int org, int? topeOrg, int par, int topePar) => MisLimites(
  organizados: org,
  limiteDeOrganizar: topeOrg,
  participaciones: par,
  limiteDeParticipar: topePar,
);

void main() {
  Future<List<String>> montar(WidgetTester tester, MisLimites limites) async {
    final visitadas = <String>[];
    final enrutador = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (c, s) => Scaffold(body: AccionesDeGrupo(limites: limites)),
        ),
        GoRoute(
          path: '/identidad/verificar',
          builder: (c, s) {
            visitadas.add(s.uri.path);
            return const Scaffold(body: Text('destino-verificar'));
          },
        ),
      ],
    );
    await tester.pumpWidget(
      MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    );
    await tester.pumpAndSettle();
    return visitadas;
  }

  testWidgets('correcto: con tope 2 se sigue diciendo cuántos y el máximo', (
    tester,
  ) async {
    await montar(tester, _limites(2, 2, 0, 4));
    expect(
      find.textContaining('Ya organizás 2 grupos, el máximo'),
      findsOneWidget,
    );
    expect(find.text('Revisar mi verificación'), findsNothing);
  });

  testWidgets('límite: con tope 1 dice «1 grupo», en singular', (tester) async {
    await montar(tester, _limites(1, 1, 1, 1));
    expect(
      find.textContaining('Ya organizás 1 grupo, el máximo'),
      findsOneWidget,
    );
    expect(
      find.textContaining('Ya participás en 1 grupo, el máximo'),
      findsOneWidget,
    );
  });

  testWidgets(
    'límite: con los dos topes en 0 dice que la cuenta todavía no puede '
    'y ofrece revisar la verificación una sola vez',
    (tester) async {
      final visitadas = await montar(tester, _limites(0, 0, 0, 0));
      expect(find.textContaining('0 grupos'), findsNothing);
      expect(
        find.textContaining('Todavía no podés organizar grupos con tu cuenta'),
        findsOneWidget,
      );
      expect(
        find.textContaining('Todavía no podés unirte a grupos con tu cuenta'),
        findsOneWidget,
      );
      expect(find.text('Revisar mi verificación'), findsOneWidget);
      await tester.tap(find.text('Revisar mi verificación'));
      await tester.pumpAndSettle();
      expect(visitadas, ['/identidad/verificar']);
    },
  );

  testWidgets(
    'inválido: si `mis-limites` contradice la lista, cuenta la lista; '
    'y con tope 0 no hay «de 0»',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador
        ..onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            {
              'grupoId': 'c6900000-0000-4000-8000-000000000001',
              'participanteId': 'c6900000-0000-4000-8000-000000000101',
              'estado': 'ACTIVO',
              'nombreDelGrupo': 'Ahorro familiar',
              'montoAporte': '500.00',
              'moneda': 'BOB',
              'esOrganizador': false,
            },
          ]),
        )
        ..onGet(
          '/grupos/mis-limites',
          (s) => s.reply(200, {
            'organizados': 2,
            'limiteDeOrganizar': 0,
            'participaciones': 3,
            'limiteDeParticipar': 4,
          }),
        );
      await tester.pumpWidget(conApp(const PantallaMisGrupos(), dio: dio));
      await asentar(tester);
      expect(find.text('Participás · 1 de 4'), findsOneWidget);
      expect(find.text('Organizás · 0'), findsOneWidget);
      expect(find.textContaining('de 0'), findsNothing);
    },
  );
}
