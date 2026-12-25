import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/moleculas/checklist_de_activacion.dart';
import 'package:aportaya_movil/pantallas/billetera/activacion_de_inicio.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/kyc_del_titular.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _verificacion = '22222222-2222-4222-8222-222222222222';

EstadoDeVerificacion _kyc(EstadoDeVerificacionEstadoEnum e) =>
    EstadoDeVerificacion(
      verificacionId: _verificacion,
      estado: e,
      fotos: const [],
    );

const _grupo = GrupoMio(
  grupoId: 'c6900000-0000-4000-8000-000000000001',
  participanteId: 'c6900000-0000-4000-8000-000000000101',
  estado: 'ACTIVO',
  nombre: 'Pasanaku de prueba',
);

void main() {
  group('pasosDeActivacion (lógica pura)', () {
    List<PasoDeActivacion>? pasos({bool? id, bool? g, bool? m}) =>
        pasosDeActivacion(
          identidadAprobada: id,
          tieneGrupo: g,
          tuvoMovimientos: m,
          alIdentidad: () {},
          alGrupo: () {},
          alRecargar: () {},
        );

    test('correcto: tres pasos en orden, con su avance', () {
      final p = pasos(id: true, g: false, m: false)!;
      expect(p.map((x) => x.completo), [true, false, false]);
      expect(p, hasLength(3));
    });
    test('límite: lo hecho no se toca y lo pendiente sí', () {
      final p = pasos(id: true, g: false, m: true)!;
      expect(p[0].alTocar, isNull);
      expect(p[1].alTocar, isNotNull);
      expect(p[2].alTocar, isNull);
    });
    test(
      'límite: todo hecho devuelve los tres completos (la molécula se oculta)',
      () {
        expect(
          pasos(id: true, g: true, m: true)!.every((x) => x.completo),
          isTrue,
        );
      },
    );
    test('inválido: si algo no se sabe, no hay lista (nada que afirmar)', () {
      expect(pasos(id: null, g: true, m: true), isNull);
      expect(pasos(id: true, g: null, m: true), isNull);
      expect(pasos(id: true, g: true, m: null), isNull);
    });
  });

  group('Inicio (datos simulados, ver evidencia)', () {
    Future<void> abrir(
      WidgetTester t, {
      required EstadoDeVerificacionEstadoEnum kyc,
      required List<GrupoMio> grupos,
      required List<Map<String, Object?>> movimientos,
      Brightness brillo = Brightness.light,
    }) async {
      t.view.physicalSize = const Size(412, 1400);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      adaptador
        ..onGet(
          '/billetera/$_cuenta/saldo',
          (s) => s.reply(
            200,
            ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
          ),
        )
        ..onGet(
          '/billetera/$_cuenta/movimientos',
          (s) =>
              s.reply(200, {'cuentaId': _cuenta, 'movimientos': movimientos}),
        );
      await t.pumpWidget(
        conApp(
          const PantallaDeSaldo(cuentaId: _cuenta),
          dio: dio,
          brillo: brillo,
          extra: [
            kycDeLaSesionProvider.overrideWith((ref) async => _kyc(kyc)),
            misGruposProvider.overrideWith((ref) async => grupos),
          ],
        ),
      );
      await asentar(t);
    }

    final unMovimiento = <Map<String, Object?>>[
      {
        'id': '33333333-3333-4333-8333-333333333333',
        'sentido': 'CREDITO',
        'monto': {'monto': '100.00', 'moneda': 'BOB'},
        'saldoDisponiblePosterior': {'monto': '100.00', 'moneda': 'BOB'},
        'saldoRetenidoPosterior': {'monto': '0.00', 'moneda': 'BOB'},
        'glosa': 'Recarga',
        'registradoEn': '2026-12-01T12:00:00Z',
      },
    ];

    testWidgets('correcto: persona nueva ve 0 de 3 y los tres pasos', (
      t,
    ) async {
      await abrir(
        t,
        kyc: EstadoDeVerificacionEstadoEnum.PENDIENTE,
        grupos: const [],
        movimientos: const [],
      );
      expect(find.byType(ChecklistDeActivacion), findsOneWidget);
      expect(find.text('0 de 3 listos'), findsOneWidget);
      expect(find.text('Verificá tu identidad'), findsOneWidget);
      expect(find.text('Entrá a tu primer grupo'), findsOneWidget);
      expect(find.text('Recargá tu billetera'), findsOneWidget);
    });

    testWidgets('correcto: con identidad aprobada y un grupo queda 2 de 3', (
      t,
    ) async {
      await abrir(
        t,
        kyc: EstadoDeVerificacionEstadoEnum.APROBADA,
        grupos: const [_grupo],
        movimientos: const [],
      );
      expect(find.text('2 de 3 listos'), findsOneWidget);
    });

    testWidgets('límite: con los tres pasos hechos la lista no aparece', (
      t,
    ) async {
      await abrir(
        t,
        kyc: EstadoDeVerificacionEstadoEnum.APROBADA,
        grupos: const [_grupo],
        movimientos: unMovimiento,
      );
      // La molécula existe pero se oculta sola: ni título ni conteo.
      expect(find.byType(ChecklistDeActivacion), findsOneWidget);
      expect(find.text('Empezá en tres pasos'), findsNothing);
      expect(find.textContaining('listos'), findsNothing);
    });

    testWidgets(
      'límite: una verificación en revisión todavía cuenta como pendiente',
      (t) async {
        await abrir(
          t,
          kyc: EstadoDeVerificacionEstadoEnum.EN_REVISION,
          grupos: const [_grupo],
          movimientos: unMovimiento,
        );
        expect(find.text('2 de 3 listos'), findsOneWidget);
      },
    );

    testWidgets('inválido: si la verificación no carga, no se afirma nada', (
      t,
    ) async {
      t.view.physicalSize = const Size(412, 1400);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      adaptador
        ..onGet(
          '/billetera/$_cuenta/saldo',
          (s) => s.reply(
            200,
            ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
          ),
        )
        ..onGet(
          '/billetera/$_cuenta/movimientos',
          (s) => s.reply(200, {'cuentaId': _cuenta, 'movimientos': <Object>[]}),
        );
      await t.pumpWidget(
        conApp(
          const PantallaDeSaldo(cuentaId: _cuenta),
          dio: dio,
          extra: [
            kycDeLaSesionProvider.overrideWith(
              (ref) async => throw StateError('sin red'),
            ),
            misGruposProvider.overrideWith((ref) async => const []),
          ],
        ),
      );
      await asentar(t);
      expect(find.text('Empezá en tres pasos'), findsNothing);
    });
  });
}
