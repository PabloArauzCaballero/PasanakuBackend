import 'package:aportaya_diseno/organismos/tarjeta_mi_turno_llego.dart';
import 'package:aportaya_movil/dominio/puertos/compartir.dart';
import 'package:aportaya_movil/proveedores/compartir.dart';
import 'package:aportaya_movil/proveedores/imagen_del_qr.dart';
import 'dart:typed_data';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H7.S2.M3: «Mi turno llegó» solo aparece con la entrega ya ACREDITADA y con algo que recibir
/// (regla 91.3: nada se celebra antes de estar cobrado). Datos sintéticos.
MiCobro _cobro(
  String estado, {
  String neto = '2400.00',
  DateTime? programada,
}) => MiCobro(
  grupoId: 'c6900000-0000-4000-8000-0000000000f1',
  turnoId: 'c6900000-0000-4000-8000-0000000000a1',
  turnoNumero: 3,
  entrega: MiEntrega(
    entregaId: 'c6900000-0000-4000-8000-0000000000b1',
    estado: estado,
    moneda: 'BOB',
    bruto: const Importe(monto: '2500.00', moneda: 'BOB'),
    deducciones: const [],
    totalDeducciones: const Importe(monto: '0.00', moneda: 'BOB'),
    neto: Importe(monto: neto, moneda: 'BOB'),
    fechaProgramada: programada,
  ),
);

class _Compartir implements Compartir {
  _Compartir({this.abre = true});
  final bool abre;
  String? ruta;
  String? texto;
  @override
  Future<bool> imagen({
    required String ruta,
    required String texto,
    bool porWhatsApp = true,
  }) async {
    this.ruta = ruta;
    this.texto = texto;
    return abre;
  }

  @override
  Future<bool> porWhatsApp({
    required String telefono,
    required String texto,
  }) async => true;
  @override
  Future<bool> porSms({
    required String telefono,
    required String texto,
  }) async => true;
  @override
  Future<bool> conOtraApp({required String texto}) async => true;
}

Future<void> _ver(
  WidgetTester t,
  MiCobro c, {
  Compartir? compartir,
  List<Uint8List>? guardadas,
}) async {
  t.view.physicalSize = const Size(412, 1800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    conApp(
      Scaffold(
        body: SingleChildScrollView(
          child: VistaDelCobro(
            ahora: DateTime.utc(2026, 12, 1),
            cobro: c,
            nombre: 'Pasanaku de prueba',
          ),
        ),
      ),
      dio: dioSimulado().dio,
      extra: [
        if (compartir != null) compartirProvider.overrideWithValue(compartir),
        imagenDeLaTarjetaProvider.overrideWithValue((png) async {
          guardadas?.add(png);
          return '/cache/compartir/tarjeta-del-grupo.png';
        }),
      ],
    ),
  );
  await t.pump();
}

Future<void> _abrirHoja(WidgetTester t) async {
  await t.tap(find.byKey(const ValueKey('compartir-mi-turno')));
  await t.pumpAndSettle();
}

Future<void> _confirmar(WidgetTester t, bool Function() terminado) =>
    t.runAsync(() async {
      await t.tap(find.byKey(const ValueKey('confirmar-compartir-mi-turno')));
      final limite = DateTime.now().add(const Duration(seconds: 10));
      while (!terminado() && DateTime.now().isBefore(limite)) {
        await Future<void>.delayed(const Duration(milliseconds: 20));
      }
    });

void main() {
  testWidgets(
    'correcto: entregada con neto > 0 celebra con el neto del servidor',
    (t) async {
      await _ver(t, _cobro('ENTREGADA'));
      expect(find.byType(TarjetaMiTurnoLlego), findsOneWidget);
      expect(find.text('Recibiste tu entrega'), findsOneWidget);
      expect(find.text('Pasanaku de prueba · turno 3'), findsOneWidget);
      final tarjeta = t.widget<TarjetaMiTurnoLlego>(
        find.byType(TarjetaMiTurnoLlego),
      );
      expect(tarjeta.monto, '2400.00');
    },
  );

  testWidgets('límite: autorizada (todavía no cobrada) no celebra', (t) async {
    await _ver(t, _cobro('AUTORIZADA'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });

  testWidgets('límite: en desembolso (en camino al banco) no celebra', (
    t,
  ) async {
    await _ver(t, _cobro('EN_PROCESO_DESEMBOLSO'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });

  testWidgets(
    'inválido: entregada con neto cero no celebra una plata que no llegó',
    (t) async {
      await _ver(t, _cobro('ENTREGADA', neto: '0.00'));
      expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
    },
  );

  group('un depósito que no salió en su fecha se dice, sin la causa', () {
    // La vista recibe el reloj: 30 de noviembre de 2026 en Bolivia (UTC-4). Un solo aviso para cualquier demora.
    final hoy = DateTime(2026, 11, 30);
    final ayer = DateTime(2026, 11, 29);
    final aviso = find.text('Tu turno está en proceso');
    for (final estado in ['PROGRAMADA', 'AUTORIZADA']) {
      testWidgets('correcto: $estado con la fecha pasada', (t) async {
        await _ver(t, _cobro(estado, programada: ayer));
        expect(aviso, findsOneWidget);
        // La causa no se dice: ni «revisión» ni «revisando». «Prevista» sí puede estar.
        expect(
          find.textContaining(RegExp(r'\brevis', caseSensitive: false)),
          findsNothing,
        );
      });
    }
    testWidgets('límite: el mismo día todavía no es demora', (t) async {
      await _ver(t, _cobro('PROGRAMADA', programada: hoy));
      expect(aviso, findsNothing);
    });
    testWidgets('límite: ya en camino sigue en proceso hasta acreditarse', (
      t,
    ) async {
      await _ver(t, _cobro('EN_PROCESO_DESEMBOLSO', programada: ayer));
      expect(aviso, findsOneWidget);
    });
    testWidgets('inválido: ya entregada no se dice', (t) async {
      await _ver(t, _cobro('ENTREGADA', programada: ayer));
      expect(aviso, findsNothing);
    });
  });

  testWidgets('inválido: un estado desconocido no celebra', (t) async {
    await _ver(t, _cobro('ESTADO_RARO'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });

  group('compartir la tarjeta (H7.S2.M3)', () {
    testWidgets(
      'correcto: la hoja muestra la vista previa con el importe oculto',
      (t) async {
        await _ver(t, _cobro('ENTREGADA'), compartir: _Compartir());
        await _abrirHoja(t);
        expect(find.text('Compartir tu tarjeta'), findsOneWidget);
        // La de la pantalla y la de la hoja: la de la hoja sale oculta por defecto.
        final tarjetas = t.widgetList<TarjetaMiTurnoLlego>(
          find.byType(TarjetaMiTurnoLlego),
        );
        expect(tarjetas.map((x) => x.ocultarImporte), [false, true]);
        expect(find.text('Bs ••••••'), findsOneWidget);
      },
    );

    testWidgets('correcto: mostrar el importe lo muestra en lo que se manda', (
      t,
    ) async {
      await _ver(t, _cobro('ENTREGADA'), compartir: _Compartir());
      await _abrirHoja(t);
      await t.tap(find.byKey(const ValueKey('mostrar-importe')));
      await t.pumpAndSettle();
      final tarjetas = t.widgetList<TarjetaMiTurnoLlego>(
        find.byType(TarjetaMiTurnoLlego),
      );
      expect(tarjetas.map((x) => x.ocultarImporte), [false, false]);
      expect(find.text('Bs ••••••'), findsNothing);
    });

    testWidgets(
      'correcto: compartir guarda un PNG real y lo manda sin la cifra en el texto',
      (t) async {
        final compartir = _Compartir();
        final guardadas = <Uint8List>[];
        await _ver(
          t,
          _cobro('ENTREGADA'),
          compartir: compartir,
          guardadas: guardadas,
        );
        await _abrirHoja(t);
        await _confirmar(t, () => compartir.ruta != null);
        expect(guardadas, hasLength(1));
        expect(guardadas.single.sublist(0, 4), [137, 80, 78, 71]);
        expect(compartir.ruta, '/cache/compartir/tarjeta-del-grupo.png');
        expect(compartir.texto, isNot(contains('2400')));
      },
    );

    testWidgets('inválido: si la app para compartir no abre, lo dice', (
      t,
    ) async {
      final compartir = _Compartir(abre: false);
      await _ver(t, _cobro('ENTREGADA'), compartir: compartir);
      await _abrirHoja(t);
      await _confirmar(t, () => compartir.ruta != null);
      await t.pump();
      await t.pump(const Duration(milliseconds: 300));
      expect(
        find.text('No se pudo abrir la app para compartir. Probá con otra.'),
        findsOneWidget,
      );
    });

    testWidgets('límite: sin entrega acreditada no hay botón de compartir', (
      t,
    ) async {
      await _ver(t, _cobro('AUTORIZADA'), compartir: _Compartir());
      expect(find.byKey(const ValueKey('compartir-mi-turno')), findsNothing);
    });
  });
}
