@Tags(['capturas'])
library;

import 'dart:async';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/moviles/teclado_numerico.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/dominio/operacion_en_duda.dart';
import 'package:aportaya_movil/dominio/tutoriales/modelo.dart';
import 'package:aportaya_movil/localizacion.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/proveedores/pagos_de_prueba.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_movil/proveedores/tutoriales.dart';
import 'package:aportaya_movil/proveedores/visor_qr.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import '../escritorio_comun.dart';
import '../rendimiento/red_simulada.dart';
import 'ayudas_de_captura.dart';

/// Capturas de E2 (cargar, pagar, retirar e Inicio), con el enrutador real y la app envuelta como
/// en la web: 360, 768 y 1280, claro y oscuro. NO son goldens: los PNG no se versionan, van como
/// adjunto del PR. El servidor es un DOBLE; los datos son SINTÉTICOS.
///
/// `bash scripts/test_capturas.sh --plain-name e2` las genera.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e2-app-dinero/evidencia/capturas';
const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';
const _usuario = '00000000-0000-4000-8000-0000000000a1';
const _tamanos = {
  '360': Size(360, 740),
  '768': Size(768, 1024),
  '1280': Size(1280, 900),
};

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

String _hace2Minutos() => DateTime.now()
    .subtract(const Duration(minutes: 2, seconds: 5))
    .toUtc()
    .toIso8601String();

/// Lo que cambia de un estado a otro.
class _Mundo {
  bool verificada = true;
  bool pagosDePrueba = true;
  String disponible = '350.00';
  String estadoDeCuenta = 'INCOMPLETO_KYC';
  Map<String, dynamic>? cuentaDeCobro = cuentaDeCobroJson();
  String estadoDelRetiro = 'EN_PROCESO';
  Map<String, dynamic>? negocio = {'nombre': 'Pollos Doña Rosa'};
  String? importeDelQr = '45.00';
  bool cortarElPago = false;

  /// Hace dos minutos salió un pago (o se pidió un retiro) por el mismo importe.
  bool yaSalioUnoIgual = false;
  final almacen = AlmacenEnMemoria();
  bool recargaPagada = false;
}

RedSimulada _red(_Mundo m) {
  final orden = recargaConQrVigente()..['acreditara'] = _bs('49.00');
  final id = orden['ordenRecargaId'];
  return RedSimulada({
    RegExp(r'^/billetera/cuentas/propia$'): (_) => m.verificada
        ? (200, {'cuentaId': _cuenta, 'moneda': 'BOB', 'estado': 'ACTIVA'})
        : (403, {'codigo': 'AP-SEG-01', 'mensaje': 'x', 'trazaId': 't'}),
    RegExp(r'/saldo$'): (_) => (
      200,
      {
        'cuentaId': _cuenta,
        'disponible': _bs(m.disponible),
        'retenido': _bs('0.00'),
        'alCorteDe': '2026-12-25T12:00:00Z',
      },
    ),
    RegExp(r'/movimientos$'): (_) => (
      200,
      {
        'cuentaId': _cuenta,
        'movimientos': [
          for (final (i, (glosa, sentido, monto)) in [
            ('Pago por QR · Pollos Doña Rosa', 'DEBITO', '45.00'),
            ('Recarga de saldo', 'CREDITO', '200.00'),
          ].indexed)
            {
              'id': '0000000$i-0000-4000-8000-000000000000',
              'saldoDisponiblePosterior': _bs('350.00'),
              'saldoRetenidoPosterior': _bs('0.00'),
              'sentido': sentido,
              'monto': _bs(monto),
              'glosa': glosa,
              'registradoEn': i == 0 && m.yaSalioUnoIgual
                  ? _hace2Minutos()
                  : '2026-12-2${4 - i}T14:05:00Z',
            },
        ],
      },
    ),
    RegExp(r'^/grupos/participaciones$'): (_) => (
      200,
      [
        {
          'participanteId': _usuario,
          'grupoId': _cuenta,
          'estado': 'ACTIVO',
          'nombreDelGrupo': 'Pasanaku del barrio',
        },
      ],
    ),
    RegExp(r'/obligaciones-abiertas$'): (_) => (
      200,
      {
        'items': [
          {
            'obligacionId': _cuenta,
            'grupoId': _cuenta,
            'periodoId': _cuenta,
            'tipo': 'APORTE_PERIODICO',
            'pendiente': _bs('250.00'),
            'estado': 'PENDIENTE',
            'vence': '2027-01-05',
          },
        ],
      },
    ),
    RegExp(r'^/usuarios/yo/perfil$'): (_) =>
        (200, {'estadoDeCuenta': m.estadoDeCuenta}),
    RegExp(r'^/usuarios/[^/]+/verificacion$'): (_) => (
      200,
      {
        'verificacionId': _cuenta,
        'usuarioId': _usuario,
        'estado': m.verificada ? 'APROBADA' : 'EN_REVISION',
        'fotos': <String>['ANVERSO', 'REVERSO', 'SELFIE'],
      },
    ),
    RegExp(r'^/billetera/cotizaciones$'): (_) =>
        (200, cotizacionDeRetiroJson()),
    RegExp(r'^/billetera/recargas$'): (_) => (201, orden),
    RegExp('^/billetera/recargas/$id\$'): (_) => (
      200,
      {...orden, 'estado': m.recargaPagada ? 'ACREDITADA' : 'PENDIENTE'},
    ),
    RegExp(r'^/recargas-de-prueba/'): (_) {
      m.recargaPagada = true;
      return (
        200,
        {
          'ordenRecargaId': id,
          'transaccionId': _cuenta,
          'saldoDespues': _bs('399.00'),
        },
      );
    },
    RegExp(r'^/billetera/qr/lecturas$'): (_) => (
      200,
      {
        'qrId': _cuenta,
        'clase': 'INTERNO',
        'modalidad': m.importeDelQr == null ? 'ESTATICO' : 'DINAMICO',
        'destinatario': '****4321',
        'destinoDeConfirmacion': _cuenta,
        'monto': ?(m.importeDelQr == null ? null : _bs(m.importeDelQr!)),
        'negocio': ?(m.negocio == null
            ? null
            : {...m.negocio!, 'socioId': _cuenta}),
        'concepto': 'Almuerzo',
        'expiraEn': ?(m.importeDelQr == null
            ? null
            : DateTime.now()
                  .add(const Duration(minutes: 9))
                  .toUtc()
                  .toIso8601String()),
      },
    ),
    RegExp(r'^/billetera/qr/pagos$'): (_) => m.cortarElPago
        ? (503, {'codigo': 'AP-GW-503', 'mensaje': 'x', 'trazaId': 't'})
        : (
            201,
            {
              'transaccionId': '9be3b38c-85f5-4020-8e16-e3ac21d903ac',
              'qrId': _cuenta,
              'monto': _bs('45.00'),
              'destinatario': '****4321',
              'negocio': {'socioId': _cuenta, 'nombre': 'Pollos Doña Rosa'},
              'concepto': 'Almuerzo',
              'saldoDespues': _bs('305.00'),
              'pagadoEn': '2026-12-25T14:05:00Z',
            },
          ),
    RegExp(r'^/cuentas-bancarias/mia$'): (_) =>
        (200, {'cuenta': m.cuentaDeCobro}),
    RegExp(r'^/billetera/[^/]+/retiros$'): (_) => (
      200,
      {
        'items': [
          {
            ...miRetiroJson(estado: 'EN_PROCESO'),
            'solicitadoEn': m.yaSalioUnoIgual
                ? _hace2Minutos()
                : '2026-12-24T14:05:00Z',
          },
        ],
      },
    ),
    RegExp(r'^/billetera/[^/]+/retiros/[^/]+$'): (_) => (
      200,
      miRetiroJson(
        estado: m.estadoDelRetiro,
        resueltoEn: m.estadoDelRetiro == 'EN_PROCESO'
            ? null
            : '2026-12-25T14:32:00Z',
      ),
    ),
    RegExp(r'^/sesiones/desafios/[^/]+/verificacion$'): (_) => (
      200,
      {
        'evidencia': evidenciaDePrueba,
        'expiraEn': '2030-01-01T00:00:00Z',
        'jti': _cuenta,
      },
    ),
    RegExp(r'^/billetera/transferencias/destino$'): (_) =>
        (200, {'destinoDeConfirmacion': _cuenta, 'destinatario': '****4321'}),
    RegExp(r'^/billetera/transferencias$'): (_) => (
      201,
      ejemplo('nucleo-financiero', 'transferirSaldo', 'ok')['cuerpo'] as Object,
    ),
    RegExp(r'^/sesiones/desafios$'): (_) => (
      201,
      {
        'desafioId': _cuenta,
        'expiraEn': DateTime.now()
            .add(const Duration(minutes: 5))
            .toUtc()
            .toIso8601String(),
        'tipoDeFactor': 'TOTP',
      },
    ),
  }, demora: const Duration(milliseconds: 20));
}

typedef _Escena = ({
  String nombre,
  String ruta,
  void Function(_Mundo) mundo,
  Future<void> Function(WidgetTester) pasos,
});

Future<void> _pagar(WidgetTester t) async {
  await _tocar(t, 'Pagar Bs 45,00');
  await escribirCodigo(t);
}

Future<void> _nada(WidgetTester t) async {}

Future<void> _tocar(WidgetTester t, String texto) async {
  final f = find.widgetWithText(FilledButton, texto);
  final destino = f.evaluate().isEmpty ? find.text(texto) : f;
  await t.ensureVisible(destino.last);
  await t.pump();
  await t.tap(destino.last);
  await asentar(t);
}

final _escenas = <_Escena>[
  (nombre: '01-inicio', ruta: '/billetera/inicio', mundo: (_) {}, pasos: _nada),
  (
    nombre: '02-inicio-sin-bandera',
    ruta: '/billetera/inicio',
    mundo: (m) => m.pagosDePrueba = false,
    pasos: _nada,
  ),
  (
    nombre: '03-inicio-sin-verificar',
    ruta: '/billetera/inicio',
    mundo: (m) => m
      ..verificada = false
      ..estadoDeCuenta = 'PENDIENTE_VERIFICACION',
    pasos: _nada,
  ),
  (
    nombre: '04-identidad-que-falta',
    ruta: '/billetera/retirar',
    mundo: (m) => m.verificada = false,
    pasos: _nada,
  ),
  (
    nombre: '05-identidad-incompleta',
    ruta: '/billetera/pagar',
    mundo: (m) => m
      ..verificada = false
      ..estadoDeCuenta = 'PENDIENTE_VERIFICACION',
    pasos: _nada,
  ),
  (
    nombre: '06-cargar',
    ruta: '/billetera/recargar',
    mundo: (_) {},
    pasos: (t) => teclearMonto(t, '50'),
  ),
  (
    nombre: '07-cargar-costo',
    ruta: '/billetera/recargar',
    mundo: (_) {},
    pasos: (t) async {
      await teclearMonto(t, '50');
      await _tocar(t, 'Simular carga');
    },
  ),
  (
    nombre: '08-carga-simulada',
    ruta: '/billetera/recargar',
    mundo: (_) {},
    pasos: (t) async {
      await teclearMonto(t, '50');
      await _tocar(t, 'Simular carga');
      await _tocar(t, 'Confirmar y simular');
      await asentar(t);
    },
  ),
  (
    nombre: '09-escanear-para-pagar',
    ruta: '/billetera/pagar',
    mundo: (_) {},
    pasos: _nada,
  ),
  (
    nombre: '10-confirmar-pago',
    ruta: '/billetera/pagar/confirmar',
    mundo: (_) {},
    pasos: _nada,
  ),
  (
    nombre: '11-confirmar-sin-saldo',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) => m.disponible = '20.00',
    pasos: _nada,
  ),
  (
    nombre: '12-confirmar-sin-importe-ni-nombre',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) => m
      ..importeDelQr = null
      ..negocio = null,
    pasos: (t) async {
      // Es el único caso que no entra entero en 360 × 740: el aviso de «sin nombre» manda.
      await t.ensureVisible(
        find.descendant(
          of: find.byType(TecladoNumerico),
          matching: find.text('0'),
        ),
      );
      await t.pump();
      await teclearMonto(t, '12,50');
    },
  ),
  (
    nombre: '13-pago-en-duda',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) => m.cortarElPago = true,
    pasos: _pagar,
  ),
  (
    nombre: '14-comprobante',
    ruta: '/billetera/pagar/confirmar',
    mundo: (_) {},
    pasos: _pagar,
  ),
  (
    nombre: '22-duda-al-volver',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) {
      m.cortarElPago = true;
      unawaited(
        m.almacen.guardar(
          'operacion_en_duda_$_usuario',
          OperacionEnDuda(
            ruta: '/billetera/qr/pagos',
            cuerpo: {'monto': _bs('45.00')},
            clave: _cuenta,
            desde: DateTime.now().subtract(const Duration(hours: 1)),
          ).texto,
        ),
      );
    },
    pasos: _nada,
  ),
  (
    nombre: '27-quedo-sin-confirmar',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) {
      unawaited(
        m.almacen.guardar(
          'operacion_en_duda_$_usuario',
          OperacionEnDuda(
            ruta: '/billetera/qr/pagos',
            cuerpo: {'cuentaOrigenId': _cuenta, 'monto': _bs('45.00')},
            clave: _cuenta,
            desde: DateTime.now().subtract(const Duration(minutes: 5)),
            mandada: false,
          ).texto,
        ),
      );
    },
    pasos: _nada,
  ),
  (
    nombre: '23-transferir-codigo',
    ruta: '/billetera/transferir',
    mundo: (_) {},
    pasos: (t) async {
      await teclearMonto(t, '25,50');
      await t.enterText(find.byType(TextField).at(1), 'maria.lopez');
      await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
      await t.pump();
      await _tocar(t, 'Transferir');
      await _tocar(t, 'Confirmar transferencia');
    },
  ),
  (
    nombre: '21-pagar-codigo',
    ruta: '/billetera/pagar/confirmar',
    mundo: (_) {},
    pasos: (t) => _tocar(t, 'Pagar Bs 45,00'),
  ),
  (
    nombre: '24-pago-igual',
    ruta: '/billetera/pagar/confirmar',
    mundo: (m) => m.yaSalioUnoIgual = true,
    pasos: (t) => _tocar(t, 'Pagar Bs 45,00'),
  ),
  (
    nombre: '25-retiro-igual',
    ruta: '/billetera/retirar',
    mundo: (m) => m.yaSalioUnoIgual = true,
    pasos: (t) async {
      await teclearMonto(t, '50');
      await _tocar(t, 'Ver cuánto recibís');
      await _tocar(t, 'Confirmar con tu segundo factor');
    },
  ),
  (
    nombre: '26-transferencia-hecha',
    ruta: '/billetera/transferir',
    mundo: (_) {},
    pasos: (t) async {
      await teclearMonto(t, '25,50');
      await t.enterText(find.byType(TextField).at(1), 'maria.lopez');
      await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
      await t.pump();
      await _tocar(t, 'Transferir');
      await _tocar(t, 'Confirmar transferencia');
      await escribirCodigo(t);
    },
  ),
  (
    nombre: '15-retirar-sin-cuenta',
    ruta: '/billetera/retirar',
    mundo: (m) => m.cuentaDeCobro = null,
    pasos: _nada,
  ),
  (
    nombre: '16-retirar-costo',
    ruta: '/billetera/retirar',
    mundo: (_) {},
    pasos: (t) async {
      await teclearMonto(t, '50');
      await t.pump();
      await _tocar(t, 'Ver cuánto recibís');
    },
  ),
  (
    nombre: '17-retirar-codigo',
    ruta: '/billetera/retirar',
    mundo: (_) {},
    pasos: (t) async {
      await llegarAlCodigo(t);
      expect(find.byType(CampoOTP), findsOneWidget);
    },
  ),
  for (final (n, estado) in [
    ('18-retiro-en-proceso', 'EN_PROCESO'),
    ('19-retiro-acreditado', 'PAGADA'),
    ('20-retiro-rechazado', 'RECHAZADA'),
  ])
    (
      nombre: n,
      ruta: '/billetera/retiros/55555555-5555-4555-8555-555555555555',
      mundo: (m) => m.estadoDelRetiro = estado,
      pasos: _nada,
    ),
];

void main() {
  setUpAll(cargarFuentesReales);
  for (final e in _escenas) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      for (final (brillo, tema) in [
        (Brightness.light, 'claro'),
        (Brightness.dark, 'oscuro'),
      ]) {
        testWidgets('e2 ${e.nombre} · $ancho · $tema', (t) async {
          t.view.physicalSize = tam;
          t.view.devicePixelRatio = 1;
          t.platformDispatcher.accessibilityFeaturesTestValue =
              const FakeAccessibilityFeatures(disableAnimations: true);
          addTearDown(t.view.reset);
          addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
          debugDisableShadows = false;
          addTearDown(() => debugDisableShadows = true);
          final mundo = _Mundo();
          e.mundo(mundo);
          final sesion = await sesionConUsuario(
            _usuario,
            verificada: mundo.verificada,
          );
          final GoRouter enrutador = crearEnrutador(
            inicial: '/billetera/inicio',
            sesion: sesion,
          );
          await t.pumpWidget(
            ProviderScope(
              retry: (_, _) => null,
              overrides: [
                almacenSeguroProvider.overrideWithValue(mundo.almacen),
                dioProvider.overrideWithValue(_red(mundo).dio(sesion)),
                sesionProvider.overrideWithValue(sesion),
                pagosDePruebaProvider.overrideWithValue(mundo.pagosDePrueba),
                catalogoDeTutorialesProvider.overrideWithValue(
                  const <TutorialDefinicion>[],
                ),
                visorQrProvider.overrideWithValue(
                  ({required alLeer, required problema}) =>
                      const ColoredBox(color: Colors.black87),
                ),
              ],
              child: MaterialApp.router(
                debugShowCheckedModeBanner: false,
                locale: localeDeAportaYa,
                supportedLocales: idiomasDeLaApp,
                localizationsDelegates: delegadosDeIdioma,
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.dark
                    ? ThemeMode.dark
                    : ThemeMode.light,
                routerConfig: enrutador,
                builder: (_, hijo) => comoEnLaWeb(enrutador, hijo!),
              ),
            ),
          );
          await asentar(t);
          if (e.ruta != '/billetera/inicio') {
            ProviderScope.containerOf(
              t.element(find.byType(Scaffold).first),
            ).read(qrPorPagarProvider.notifier).tomar('PSNK1.x.y');
            enrutador.push<void>(e.ruta).ignore();
            await asentar(t);
          }
          await e.pasos(t);
          await asentar(t);
          final falla = t.takeException();
          await fotoSinExigir(t, '$_salida/${e.nombre}-$ancho-$tema.png');
          await t.pumpWidget(const SizedBox());
          debugDisableShadows = true;
          expect(falla, isNull, reason: 'sin desborde ni error');
        });
      }
    }
  }
}
