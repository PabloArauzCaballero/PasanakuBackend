import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// «Cobrar mi turno» contra el DOBLE declarado (regla 65), que responde con la forma REAL de
/// `GET /entregas/mi-cobro` (entregas.yaml 2.4.0) y la pasa por el mismo mapeo que el
/// adaptador. El adaptador contra Dio simulado está en `cobro_adaptador_test.dart`.
/// Datos sintéticos: ningún número ni nombre es de una persona.
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
final _ahora = DateTime.utc(2026, 12, 1, 15);

// CORR-A H2: estas pruebas describen la build de PRODUCCIÓN (sin `PAGOS_DE_PRUEBA`): la
// cuenta la verifica AportaYa y no hay validación simulada. La build de TEST, con la
// validación simulada, se prueba en `mi_cuenta_de_cobro_test.dart`.
Future<void> _montar(
  WidgetTester tester,
  PuertoDelCobro puerto, {
  Size tamano = const Size(390, 1600),
  bool pagosDePrueba = false,
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaCobrarMiTurno(
        grupoId: _grupo,
        nombre: 'Pasanaku del barrio',
      ),
      dio: dio,
      pagosDePrueba: pagosDePrueba,
      extra: [
        puertoDelCobroProvider.overrideWithValue(puerto),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    ),
  );
  await asentar(tester);
}

Future<void> _escenario(WidgetTester t, EscenarioDelCobro e) =>
    _montar(t, CobroSimulado(e, ahora: _ahora));

void main() {
  group('correcto', () {
    testWidgets('turno sin número, pozo, cada descuento y el neto', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.correcto);
      // 2.4.0 manda turnoId sin turnoNumero: no se inventa el número.
      expect(find.text('Tenés turno asignado'), findsOneWidget);
      expect(find.textContaining('Tu turno es'), findsNothing);
      expect(find.text('Lista para recibir'), findsOneWidget);
      expect(find.text('Pozo de tu turno'), findsOneWidget);
      expect(find.text('Tu aporte de este periodo'), findsOneWidget);
      expect(find.text('Costo de la transferencia a tu banco'), findsOneWidget);
      expect(find.textContaining('5.495,00'), findsOneWidget);
      expect(find.textContaining('-Bs'), findsNWidgets(2));
      expect(find.text('Autorizada'), findsWidgets);
      expect(find.text('Programada para el 5 dic 2026'), findsOneWidget);
    });

    // CORR-A H2.S2.M4: con la cuenta ya registrada (la del perfil), el cobro la muestra
    // enmascarada y NO vuelve a pedirla.
    testWidgets(
      'con cuenta registrada no vuelve a pedirla: solo la enmascarada',
      (tester) async {
        await _montar(
          tester,
          CobroSimulado(EscenarioDelCobro.correcto, ahora: _ahora),
          pagosDePrueba: true,
        );
        expect(find.text('Guardar cuenta'), findsNothing);
        expect(find.text('Número de cuenta'), findsNothing);
        expect(find.textContaining('••••\u00A0'), findsOneWidget);
        expect(find.text('Cambiar de cuenta'), findsNothing);
      },
    );
  });

  group('límite', () {
    testWidgets('la lectura dice «sin cuenta»: recién ahí el formulario', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.limite);
      expect(find.text('Tu turno es el 1'), findsOneWidget);
      expect(
        find.text('Todavía no tenés una cuenta para cobrar'),
        findsOneWidget,
      );
      expect(find.text('Guardar cuenta'), findsOneWidget);
      expect(
        find.text('Sin descuentos: te llega el pozo entero.'),
        findsOneWidget,
      );
      expect(find.textContaining('0,10'), findsWidgets);
    });

    testWidgets('neto cero explica por qué y la cuenta sigue en espera', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.netoCero);
      expect(find.textContaining('no te llega dinero'), findsOneWidget);
      expect(find.text('Falta completar el pozo'), findsWidgets);
      expect(find.text('Espera de seguridad'), findsOneWidget);
      expect(find.text('Lista para recibir'), findsNothing);
    });

    testWidgets('vacío: sin turno orienta y deja registrar la cuenta', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.sinTurno);
      expect(find.text('Todavía no hay turnos'), findsOneWidget);
      expect(
        find.textContaining('cuando el grupo tenga su orden de cobro'),
        findsWidgets,
      );
      expect(find.text('Guardar cuenta'), findsOneWidget);
    });

    testWidgets(
      'cuenta pendiente: la verifica AportaYa, sin botón de auto-verificación',
      (tester) async {
        await _escenario(tester, EscenarioDelCobro.cuentaPendiente);
        expect(find.text('Pendiente de verificación'), findsOneWidget);
        expect(
          find.text(
            'La verifica AportaYa con tu banco; después hay una espera de seguridad.',
          ),
          findsOneWidget,
        );
        expect(find.textContaining('Confirmar que la cuenta'), findsNothing);
        expect(find.text('Guardar cuenta'), findsNothing);
        expect(find.text('Lista para recibir'), findsNothing);
      },
    );

    testWidgets('registrar: valida campos, guarda y queda pendiente', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.sinTurno);
      await tester.ensureVisible(find.text('Guardar cuenta'));
      await tester.tap(find.text('Guardar cuenta'));
      await tester.pump();
      expect(find.text('Completá este dato.'), findsWidgets);

      final campos = find.byType(EditableText);
      await tester.enterText(campos.at(0), 'Banco de prueba');
      await tester.enterText(campos.at(1), '1234');
      await tester.enterText(campos.at(2), 'Persona Sintética');
      await tester.enterText(campos.at(3), '0000000');
      await tester.ensureVisible(find.text('Guardar cuenta'));
      await tester.tap(find.text('Guardar cuenta'));
      await tester.pump();
      expect(
        find.text('El número tiene que tener al menos 6 dígitos.'),
        findsOneWidget,
      );

      await tester.enterText(campos.at(1), '10000004821');
      await tester.ensureVisible(find.text('Guardar cuenta'));
      await tester.tap(find.text('Guardar cuenta'));
      await asentar(tester);
      expect(find.text('Pendiente de verificación'), findsOneWidget);
      expect(find.textContaining('4821'), findsWidgets);
      expect(find.textContaining('Confirmar que la cuenta'), findsNothing);
      expect(find.text('Lista para recibir'), findsNothing);
    });
  });

  group('inválido', () {
    for (final e in [
      EscenarioDelCobro.sinNeto,
      EscenarioDelCobro.monedaMezclada,
    ]) {
      testWidgets('${e.name}: error de contrato con reintento, sin importes', (
        tester,
      ) async {
        await _escenario(tester, e);
        expect(find.textContaining('No pudimos leer tu cobro'), findsOneWidget);
        expect(find.text('Volver a intentar'), findsOneWidget);
        expect(find.text('Pozo de tu turno'), findsNothing);
        expect(find.textContaining('0,00'), findsNothing);
        expect(find.textContaining('Bs'), findsNothing);
      });
    }

    testWidgets(
      'sin la lectura (AP-VAL-05): ni «no tenés cuenta» ni formulario, con reintento',
      (tester) async {
        await _escenario(tester, EscenarioDelCobro.sinLectura);
        expect(
          find.textContaining('Todavía no podemos mostrarte el detalle'),
          findsOneWidget,
        );
        expect(find.textContaining('reinicia la espera'), findsOneWidget);
        expect(find.text('Volver a intentar'), findsOneWidget);
        expect(
          find.textContaining('Todavía no tenés una cuenta'),
          findsNothing,
        );
        expect(find.text('Guardar cuenta'), findsNothing);
        expect(find.textContaining('Tu turno es'), findsNothing);
        expect(find.text('Pozo de tu turno'), findsNothing);
        await tester.tap(find.text('Volver a intentar'));
        await asentar(tester);
        expect(find.text('Guardar cuenta'), findsNothing);
      },
    );

    testWidgets('403 AP-CU22-19: solo integrantes, sin reintento', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.noIntegrante);
      expect(
        find.text('Solo los integrantes del grupo ven su cobro.'),
        findsOneWidget,
      );
      expect(find.text('Volver a intentar'), findsNothing);
      expect(find.text('Guardar cuenta'), findsNothing);
    });

    testWidgets('503 AP-CU22-18: pertenencia sin confirmar, con reintento', (
      tester,
    ) async {
      await _escenario(tester, EscenarioDelCobro.pertenenciaNoConfirmada);
      expect(
        find.textContaining('No pudimos confirmar que sos parte'),
        findsOneWidget,
      );
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Guardar cuenta'), findsNothing);
    });

    testWidgets('el servicio no responde: reintento', (tester) async {
      await _escenario(tester, EscenarioDelCobro.invalido);
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Pozo de tu turno'), findsNothing);
      expect(find.text('Guardar cuenta'), findsNothing);
    });
  });
}
