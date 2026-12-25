import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/fila_mi_cuenta_de_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CORR-A H2 · «Mi cuenta de cobro» en el perfil (D3: una cuenta, cambio con espera), contra
/// el DOBLE declarado del cobro (regla 65), que valida con la misma regla que el doble del
/// servidor (`VerificadorDeCuentaLocal`): termina en 0000 → rechazada; si no, verificada con
/// 24 h de espera. Datos SINTÉTICOS: ningún número ni nombre es de una persona.
final _ahora = DateTime.utc(2026, 12, 1, 15);

/// REV-A R-A-09: una cuenta EN_REVISION (rechazada y vuelta a registrar). SINTÉTICA.
class _EnRevision implements PuertoDelCobro {
  @override
  Future<CuentaDestino?> miCuenta() async => const CuentaDestino(
    cuentaId: '00000000-0000-4000-8000-0000000000c7',
    numeroEnmascarado: '****7777',
    estado: EstadoDeCuenta.enRevision,
    entidadFinanciera: 'Banco de prueba',
  );
  @override
  dynamic noSuchMethod(Invocation i) => super.noSuchMethod(i);
}

Future<CobroSimulado> _montar(
  WidgetTester tester,
  EscenarioDelCobro escenario, {
  bool pagosDePrueba = true,
}) async {
  tester.view.physicalSize = const Size(390, 1800);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final doble = CobroSimulado(escenario, ahora: _ahora);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaMiCuentaDeCobro(),
      dio: dio,
      pagosDePrueba: pagosDePrueba,
      extra: [
        puertoDelCobroProvider.overrideWithValue(doble),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    ),
  );
  await asentar(tester);
  return doble;
}

Future<void> _escribirCuenta(WidgetTester tester, String numero) async {
  final campos = find.byType(EditableText);
  await tester.enterText(campos.at(0), 'Banco de prueba');
  await tester.enterText(campos.at(1), numero);
  await tester.enterText(campos.at(2), 'Persona Sintética');
  await tester.enterText(campos.at(3), '0000000');
  await tester.ensureVisible(find.text('Guardar cuenta'));
  await tester.tap(find.text('Guardar cuenta'));
  await asentar(tester);
}

void main() {
  group('correcto', () {
    testWidgets(
      'sin cuenta: la escribe, se valida (simulado) y se ve SOLO enmascarada con su espera',
      (tester) async {
        await _montar(tester, EscenarioDelCobro.limite);
        expect(find.text('Mi cuenta de cobro'), findsWidgets);
        expect(
          find.text('Todavía no tenés una cuenta para cobrar'),
          findsOneWidget,
        );

        await _escribirCuenta(tester, '1000 0004 821');

        expect(find.text('Banco de prueba · ••••\u00A04821'), findsOneWidget);
        expect(find.textContaining('10000004821'), findsNothing);
        expect(find.textContaining('1000 0004 821'), findsNothing);
        expect(find.text('Pendiente de verificación'), findsNothing);
        expect(find.text('Espera de seguridad'), findsOneWidget);
        expect(find.text('Lista para recibir'), findsNothing);
        expect(find.text('Guardar cuenta'), findsNothing);
      },
    );

    testWidgets(
      'con cuenta verificada: enmascarada, lista y con «Cambiar de cuenta»',
      (tester) async {
        await _montar(tester, EscenarioDelCobro.correcto);
        expect(find.textContaining('••••\u00A04821'), findsOneWidget);
        expect(find.text('Lista para recibir'), findsOneWidget);
        expect(find.text('Cambiar de cuenta'), findsOneWidget);
        expect(find.text('Guardar cuenta'), findsNothing);
      },
    );
  });

  group('límite', () {
    testWidgets(
      'cambiar de cuenta: avisa la espera, se puede desistir, y la nueva espera su turno',
      (tester) async {
        await _montar(tester, EscenarioDelCobro.correcto);
        await tester.ensureVisible(find.text('Cambiar de cuenta'));
        await tester.tap(find.text('Cambiar de cuenta'));
        await asentar(tester);
        expect(find.text('Vas a cambiar tu cuenta de cobro'), findsOneWidget);
        expect(find.text('Guardar cuenta'), findsOneWidget);

        // Desistir deja la cuenta como estaba.
        await tester.ensureVisible(find.text('Seguir con mi cuenta'));
        await tester.tap(find.text('Seguir con mi cuenta'));
        await asentar(tester);
        expect(find.textContaining('••••\u00A04821'), findsOneWidget);
        expect(find.text('Lista para recibir'), findsOneWidget);

        await tester.ensureVisible(find.text('Cambiar de cuenta'));
        await tester.tap(find.text('Cambiar de cuenta'));
        await asentar(tester);
        await _escribirCuenta(tester, '2000005555');

        expect(find.text('Banco de prueba · ••••\u00A05555'), findsOneWidget);
        expect(find.textContaining('4821'), findsNothing);
        expect(find.text('Espera de seguridad'), findsOneWidget);
        expect(find.text('Lista para recibir'), findsNothing);
      },
    );

    testWidgets('una cuenta pendiente se valida con «Validar mi cuenta»', (
      tester,
    ) async {
      await _montar(tester, EscenarioDelCobro.cuentaPendiente);
      expect(find.text('Pendiente de verificación'), findsOneWidget);
      expect(find.textContaining('la validación es simulada'), findsOneWidget);
      await tester.ensureVisible(find.text('Validar mi cuenta'));
      await tester.tap(find.text('Validar mi cuenta'));
      await asentar(tester);
      expect(find.text('Pendiente de verificación'), findsNothing);
      expect(find.text('Espera de seguridad'), findsOneWidget);
    });

    testWidgets(
      'build de producción (sin PAGOS_DE_PRUEBA): queda pendiente y no hay validación simulada',
      (tester) async {
        await _montar(tester, EscenarioDelCobro.limite, pagosDePrueba: false);
        await _escribirCuenta(tester, '10000004821');
        expect(find.text('Pendiente de verificación'), findsOneWidget);
        expect(
          find.text(
            'La verifica AportaYa con tu banco; después hay una espera de seguridad.',
          ),
          findsOneWidget,
        );
        expect(find.text('Validar mi cuenta'), findsNothing);
      },
    );
  });

  testWidgets(
    'REV-A R-A-09 · en revisión: lo dice y no ofrece «Validar mi cuenta»',
    (tester) async {
      tester.view.physicalSize = const Size(390, 1800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final (:dio, adaptador: _) = dioSimulado();
      await tester.pumpWidget(
        conApp(
          const PantallaMiCuentaDeCobro(),
          dio: dio,
          extra: [
            puertoDelCobroProvider.overrideWithValue(_EnRevision()),
            relojDeSesionProvider.overrideWithValue(() => _ahora),
          ],
        ),
      );
      await asentar(tester);
      expect(find.text('En revisión'), findsOneWidget);
      expect(find.text('Validar mi cuenta'), findsNothing);
      expect(find.textContaining('••••\u00A07777'), findsOneWidget);
    },
  );

  group('inválido', () {
    testWidgets(
      'el doble rechaza la cuenta: lo dice y deja registrar otra, sin perder el aviso',
      (tester) async {
        await _montar(tester, EscenarioDelCobro.limite);
        await _escribirCuenta(tester, '1234560000');
        expect(find.text('No pudimos validar esa cuenta'), findsOneWidget);
        expect(find.text('Guardar cuenta'), findsOneWidget);
        expect(find.text('Lista para recibir'), findsNothing);
      },
    );

    testWidgets('la lectura falla: error accionable con reintento', (
      tester,
    ) async {
      await _montar(tester, EscenarioDelCobro.invalido);
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Guardar cuenta'), findsNothing);
    });
  });

  testWidgets('la fila del perfil abre «Mi cuenta de cobro»', (tester) async {
    final router = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (context, state) =>
              const Scaffold(body: FilaMiCuentaDeCobro()),
        ),
        GoRoute(
          path: rutaMiCuentaDeCobro,
          builder: (context, state) =>
              const Scaffold(body: Text('destino: mi cuenta de cobro')),
        ),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: router,
        ),
      ),
    );
    await asentar(tester);
    await tester.tap(find.bySemanticsLabel('Mi cuenta de cobro'));
    await asentar(tester);
    expect(find.text('destino: mi cuenta de cobro'), findsOneWidget);
  });
}
