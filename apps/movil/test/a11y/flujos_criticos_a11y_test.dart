import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_movil/pantallas/billetera/cobro_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_bienvenida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_sesion.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:aportaya_movil/pantallas/pasanaku/seccion_del_grupo.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// H12.S1.M4 · accesibilidad WCAG 2.2 AA de los flujos críticos de la app: ingreso, alta, inicio (saldo), grupo,
/// aporte, pago con QR y retiro, en tema claro y oscuro. Cada pantalla pasa las cuatro guías de Flutter
/// (`androidTapTargetGuideline` 48 dp, `iOSTapTargetGuideline` 44 pt, `labeledTapTargetGuideline`,
/// `textContrastGuideline`) y se verifica su semántica con `bySemanticsLabel`.
///
/// El servidor es un DOBLE declarado (`http_mock_adapter`, regla 65) con datos SINTÉTICOS. Lo que NO ejercita:
/// TalkBack/VoiceOver reales en un teléfono; el árbol de semántica de Flutter es el doble del lector.
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _grupo = 'c6900000-0000-4000-8000-0000000000f2';

typedef Montar = Future<Widget> Function(DioAdapter adaptador, Dio dio);

class _Flujo {
  const _Flujo(this.nombre, this.montar, {this.etiquetas = const []});
  final String nombre;
  final Montar montar;

  /// Lo que un lector de pantalla tiene que poder anunciar en esa pantalla (nombre accesible exacto).
  final List<Pattern> etiquetas;
}

Future<void> _preparar(WidgetTester t) async {
  t.view.physicalSize = const Size(412, 2400);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
}

SalidaRecarga _orden() {
  final cuerpo = Map<String, dynamic>.from(
    ejemplo('nucleo-financiero', 'solicitarRecarga', 'qrDePrueba')['cuerpo'],
  );
  cuerpo['expiraEn'] = DateTime.now()
      .add(const Duration(minutes: 10))
      .toUtc()
      .toIso8601String();
  return SalidaRecarga.fromJson(cuerpo);
}

DetalleDelGrupo _detalle() => DetalleDelGrupo(
  grupoId: _grupo,
  nombre: 'Pasanaku del barrio',
  estado: 'ABIERTO_A_INSCRIPCION',
  montoAporte: '500.00',
  moneda: 'BOB',
  periodicidad: 'MENSUAL',
  cuposTotales: 3,
  cuposOcupados: 2,
  soyOrganizador: true,
  debeFirmar: false,
  integrantes: [
    IntegranteDelGrupo(
      numero: 1,
      cupoId: 'cupo-1',
      nombre: 'Persona 1',
      estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
      esOrganizador: true,
      soyYo: true,
    ),
    IntegranteDelGrupo(
      numero: 2,
      cupoId: 'cupo-2',
      nombre: 'Persona 2',
      estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
      esOrganizador: false,
      soyYo: false,
    ),
  ],
);

void _saldo(DioAdapter a) {
  a.onGet(
    '/billetera/cuentas/propia',
    (s) => s.reply(200, {
      'cuentaId': _cuenta,
      'moneda': 'BOB',
      'estado': 'ACTIVA',
    }),
    queryParameters: {'moneda': 'BOB'},
  );
  a.onGet(
    '/billetera/$_cuenta/saldo',
    (s) => s.reply(
      200,
      ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
    ),
  );
}

final _flujos = <_Flujo>[
  _Flujo(
    'ingreso',
    (a, d) async => const PantallaDeSesion(),
    etiquetas: [
      'Celular',
      'Contraseña',
      'Ingresar',
      '¿Olvidaste tu contraseña?',
      'Crear mi cuenta',
    ],
  ),
  _Flujo(
    'alta · bienvenida',
    (a, d) async => const PantallaDeBienvenida(),
    etiquetas: [
      'Ver mi billetera',
      'Completar mi perfil',
      'Bienvenida, tu cuenta está lista',
    ],
  ),
  _Flujo(
    'alta · registro',
    (a, d) async => const PantallaDeRegistro(),
    etiquetas: [
      'Celular',
      'Correo electrónico',
      'Contraseña',
      'Repetí la contraseña',
      'Continuar',
    ],
  ),
  _Flujo(
    'inicio · saldo',
    (a, d) async {
      _saldo(a);
      return const PantallaDeSaldo(cuentaId: _cuenta);
    },
    etiquetas: [
      'Saldo disponible: Bs 1.240,00',
      'Cargar',
      'Pagar',
      'Retirar',
      'Transferir',
    ],
  ),
  _Flujo(
    'grupo',
    (a, d) async => Scaffold(
      body: SingleChildScrollView(child: VistaDelGrupo(detalle: _detalle())),
    ),
    etiquetas: [
      'Estado: Recibiendo integrantes',
      'Invitar a alguien a mi grupo',
      'Ver quién pidió unirse',
    ],
  ),
  _Flujo(
    'aporte',
    etiquetas: ['Te falta pagar: Bs 500,00', 'Aportar Bs 500,00'],
    (a, d) async {
      a.onGet(
        '/aportes/obligaciones/$_obligacion',
        (s) => s.reply(200, {
          'obligacionId': _obligacion,
          'grupoId': '00000000-0000-4000-8000-0000000000f1',
          'periodoId': '00000000-0000-4000-8000-0000000000e1',
          'tipo': 'APORTE_PERIODICO',
          'pendiente': {'monto': '500.00', 'moneda': 'BOB'},
          'estado': 'PENDIENTE',
          'vence': '2026-12-05',
        }),
      );
      _saldo(a);
      return const PantallaAportar(obligacionId: _obligacion);
    },
  ),
  _Flujo(
    'pago con QR',
    (a, d) async {
      _saldo(a);
      return Scaffold(
        body: CobroDeRecarga(
          orden: _orden(),
          cuentaId: _cuenta,
          generarOtro: () {},
        ),
      );
    },
    etiquetas: [
      'Código QR para pagar tu recarga',
      'Monto a acreditar: Bs 150,00',
      'Saldo actual: Bs 1.240,00',
    ],
  ),
  _Flujo(
    'retiro',
    etiquetas: [
      'Monto a retirar',
      'Cuenta de destino',
      'Ver cuánto recibís',
      'Borrar',
    ],
    (a, d) async {
      _saldo(a);
      conRetiroDisponible(a, anteriores: [miRetiroJson()]);
      return const PantallaRetirar(cuentaId: _cuenta);
    },
  ),
];

void main() {
  for (final brillo in [Brightness.light, Brightness.dark]) {
    final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
    for (final f in _flujos) {
      testWidgets(
        '${f.nombre} · tema $tema: 48 dp, 44 pt, etiquetas y contraste',
        (tester) async {
          await _preparar(tester);
          final semantica = tester.ensureSemantics();
          final (:dio, :adaptador) = dioSimulado();
          final hijo = await f.montar(adaptador, dio);
          await tester.pumpWidget(
            conApp(hijo, dio: dio, brillo: brillo, movimientoReducido: true),
          );
          await asentar(tester);
          await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
          await expectLater(tester, meetsGuideline(iOSTapTargetGuideline));
          await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
          await expectLater(tester, meetsGuideline(textContrastGuideline));
          for (final e in f.etiquetas) {
            expect(find.bySemanticsLabel(e), findsWidgets, reason: '«$e»');
          }
          semantica.dispose();
        },
      );
    }
  }

  // Inválido a propósito: sin esto, «todas verdes» podría ser un arnés que no mide nada (regla 65, nivel inválido).
  // Ojo: las guías de tamaño ignoran lo que toca el borde de la vista, por eso el control va al centro.
  testWidgets(
    'las guías SÍ fallan: un botón de 20 dp sin etiqueta y un texto casi invisible las rompen',
    (tester) async {
      final semantica = tester.ensureSemantics();
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            backgroundColor: Colors.white,
            body: Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Semantics(
                    button: true,
                    onTap: () {},
                    child: const SizedBox(width: 20, height: 20),
                  ),
                  const Text(
                    'texto casi invisible',
                    style: TextStyle(color: Color(0xFFEEEEEE), fontSize: 12),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
      final guias = {
        'androidTapTargetGuideline': androidTapTargetGuideline,
        'iOSTapTargetGuideline': iOSTapTargetGuideline,
        'labeledTapTargetGuideline': labeledTapTargetGuideline,
        'textContrastGuideline': textContrastGuideline,
      };
      for (final MapEntry(:key, :value) in guias.entries) {
        expect(
          (await value.evaluate(tester)).passed,
          isFalse,
          reason: '$key debía fallar',
        );
      }
      semantica.dispose();
    },
  );
}
