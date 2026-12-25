import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    as aportes;
import 'package:aportaya_cliente_garantia/aportaya_cliente_garantia.dart'
    as garantia;
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/estado_de_mora.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/dominio/mis_expedientes.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mi_estado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cuotas_de_golden.dart';

/// H8.S2.M3 · hallazgo de la revisión final: con el servicio caído, «mi estado» pintaba el
/// panel «No pudimos cargarlo» dos veces (estado y restricción), con dos «Volver a intentar»
/// idénticos. Queda uno, y reintenta las dos lecturas.
///
/// DOBLE declarado: los proveedores se sobreescriben con datos SINTÉTICOS; no hay `aportes`
/// ni `garantia` reales.
const _p = 'pppppppp-0000-4000-8000-000000000001';
const _u = 'uuuuuuuu-0000-4000-8000-000000000001';

class _Lecturas {
  int estado = 0;
  int restriccion = 0;
}

Future<_Lecturas> _montar(
  WidgetTester t, {
  required bool estadoCae,
  required bool restriccionCae,
}) async {
  final l = _Lecturas();
  await t.pumpWidget(
    ProviderScope(
      retry: (retryCount, error) => null,
      overrides: [
        misExpedientesProvider.overrideWith((ref) => const []),
        estadoDelParticipanteProvider(_p).overrideWith((ref) {
          l.estado++;
          return l.estado == 1 && estadoCae
              ? Future.error(StateError('caída sintética'))
              : Future.value(
                  aportes.EstadoDelParticipante(
                    alDia: true,
                    totalAportado: '0.00',
                    deudaVigente: '0.00',
                    porAportar: '0.00',
                    obligacionesAbiertas: 0,
                    moneda: aportes.EstadoDelParticipanteMonedaEnum.BOB,
                  ),
                );
        }),
        obligacionesAbiertasProvider(
          _p,
        ).overrideWith((ref) => cuotasDeGolden(CuotasDeGolden.ninguna)),
        restriccionVigenteProvider(_u).overrideWith((ref) {
          l.restriccion++;
          return l.restriccion == 1 && restriccionCae
              ? Future.error(StateError('caída sintética'))
              : Future.value(
                  garantia.RestriccionVigente(
                    vigente: false,
                    montoQueLaLevanta: '0.00',
                    moneda: null,
                    porMoneda: const [],
                  ),
                );
        }),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaMiEstado(
          participanteId: _p,
          usuarioId: _u,
          grupoId: 'g',
        ),
      ),
    ),
  );
  await t.pumpAndSettle();
  return l;
}

final _aviso = find.text('No pudimos cargarlo');
final _reintentar = find.text('Volver a intentar');

void main() {
  testWidgets(
    'correcto: con los dos caídos hay un solo aviso y un solo reintento',
    (t) async {
      await _montar(t, estadoCae: true, restriccionCae: true);
      expect(_aviso, findsOneWidget);
      expect(_reintentar, findsOneWidget);
    },
  );

  testWidgets('correcto: ese único reintento vuelve a pedir las dos lecturas', (
    t,
  ) async {
    final l = await _montar(t, estadoCae: true, restriccionCae: true);
    await t.tap(_reintentar);
    await t.pumpAndSettle();
    expect(l.estado, 2);
    expect(l.restriccion, 2);
    expect(_aviso, findsNothing);
  });

  testWidgets('límite: solo cae la restricción: conserva su aviso propio', (
    t,
  ) async {
    final l = await _montar(t, estadoCae: false, restriccionCae: true);
    expect(_aviso, findsOneWidget);
    await t.tap(_reintentar);
    await t.pumpAndSettle();
    expect(l.restriccion, 2);
    expect(l.estado, 1, reason: 'reintentar la restricción no pide el estado');
    expect(_aviso, findsNothing);
  });

  testWidgets(
    'límite: solo cae el estado: la restricción se lee y se muestra',
    (t) async {
      final l = await _montar(t, estadoCae: true, restriccionCae: false);
      expect(_aviso, findsOneWidget);
      expect(l.restriccion, 1);
    },
  );

  testWidgets('inválido: sin ninguna caída no hay avisos de error', (t) async {
    await _montar(t, estadoCae: false, restriccionCae: false);
    expect(_aviso, findsNothing);
    expect(_reintentar, findsNothing);
  });
}
