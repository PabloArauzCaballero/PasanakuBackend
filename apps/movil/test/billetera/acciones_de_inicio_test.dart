import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/dominio/tutoriales/modelo.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_identidad_requerida.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_escanear.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_pagar_qr.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_movil/proveedores/tutoriales.dart';
import 'package:aportaya_movil/proveedores/visor_qr.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../capturas/ayudas_de_captura.dart' show cargarFuentesReales;
import '../comun.dart';
import '../comun_retiro.dart';
import '../rendimiento/red_simulada.dart' show sesionConUsuario;

/// Inicio con el enrutador REAL: Cargar, Pagar, Retirar y Transferir están siempre, y tocarlas lleva a la
/// operación o, sin identidad verificada, a la pantalla que dice qué falta.
const _usuario = '00000000-0000-4000-8000-0000000000a1';
const _acciones = ['Cargar', 'Pagar', 'Retirar', 'Transferir'];
const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';

void main() {
  // Con las fuentes reales: la de prueba es más alta y mediría otra pantalla.
  setUpAll(cargarFuentesReales);
  late void Function(String) leerQr;

  Future<GoRouter> abrir(
    WidgetTester t, {
    required bool verificada,
    Size tam = const Size(360, 740),
    void Function(DioAdapter)? extra,
  }) async {
    t.view.physicalSize = tam;
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    adaptador
      ..onGet(
        '/billetera/cuentas/propia',
        (s) => verificada
            ? s.reply(200, {
                'cuentaId': _cuenta,
                'moneda': 'BOB',
                'estado': 'ACTIVA',
              })
            : s.reply(403, {
                'codigo': 'AP-SEG-01',
                'mensaje': 'x',
                'trazaId': 't',
              }),
      )
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      )
      ..onGet('/grupos/participaciones', (s) => s.reply(200, <Object>[]))
      ..onGet(
        '/usuarios/yo/perfil',
        (s) => s.reply(200, {'estadoDeCuenta': 'INCOMPLETO_KYC'}),
      )
      ..onPost(
        '/billetera/qr/lecturas',
        (s) => s.reply(200, {
          'qrId': _cuenta,
          'clase': 'INTERNO',
          'modalidad': 'DINAMICO',
          'monto': {'monto': '45.00', 'moneda': 'BOB'},
          'destinatario': '****4321',
          'destinoDeConfirmacion': 'c6900000-0000-4000-8000-0000000000dd',
          'negocio': {'socioId': _cuenta, 'nombre': 'Pollos Doña Rosa'},
        }),
      );
    extra?.call(adaptador);
    final sesion = await sesionConUsuario(_usuario, verificada: verificada);
    final router = crearEnrutador(inicial: '/billetera/inicio', sesion: sesion);
    await t.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWithValue(sesion),
          catalogoDeTutorialesProvider.overrideWithValue(
            const <TutorialDefinicion>[],
          ),
          visorQrProvider.overrideWithValue(({
            required alLeer,
            required problema,
          }) {
            leerQr = alLeer;
            return const Text('visor');
          }),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: router,
          builder: (c, h) => MediaQuery(
            data: MediaQuery.of(c).copyWith(disableAnimations: true),
            child: h!,
          ),
        ),
      ),
    );
    await asentar(t);
    return router;
  }

  for (final tam in const [
    Size(320, 640),
    Size(360, 740),
    Size(768, 1024),
    Size(1280, 900),
  ]) {
    for (final verificada in [true, false]) {
      testWidgets(
        'a la vista en ${tam.width.toInt()} dp, identidad verificada: $verificada',
        (t) async {
          await abrir(t, verificada: verificada, tam: tam);
          for (final accion in _acciones) {
            final f = find.text(accion);
            expect(f, findsWidgets, reason: accion);
            expect(
              t.getRect(f.last).bottom,
              lessThan(tam.height),
              reason: '$accion sin desplazar',
            );
          }
          expect(t.takeException(), isNull);
        },
      );
    }
  }

  for (final (accion, para) in [
    ('Cargar', 'Para cargar saldo'),
    ('Pagar', 'Para pagar con QR'),
    ('Retirar', 'Para retirar tu saldo'),
    ('Transferir', 'Para transferir'),
  ]) {
    testWidgets(
      'sin identidad verificada, $accion dice qué falta y lleva a hacerlo',
      (t) async {
        final r = await abrir(t, verificada: false);
        await t.tap(find.text(accion));
        await asentar(t);
        expect(find.byType(PantallaIdentidadRequerida), findsOneWidget);
        expect(find.text(para), findsOneWidget);
        expect(
          find.text('Fotos de tu carnet, de los dos lados'),
          findsOneWidget,
        );
        expect(find.text('Verificar mi identidad'), findsOneWidget);
        await t.tap(find.text('Ahora no'));
        await asentar(t);
        expect(r.state.uri.path, '/billetera/inicio');
      },
    );
  }

  testWidgets('verificada: Cargar y Retirar abren su pantalla y se vuelve', (
    t,
  ) async {
    final r = await abrir(t, verificada: true);
    await t.tap(find.text('Cargar'));
    await asentar(t);
    expect(find.byType(PantallaRecargar), findsOneWidget);
    r.pop();
    await asentar(t);
    await t.tap(find.text('Retirar'));
    await asentar(t);
    expect(find.byType(PantallaRetirar), findsOneWidget);
    r.pop();
    await asentar(t);
    await t.tap(find.text('Transferir'));
    await asentar(t);
    expect(find.byType(PantallaTransferir), findsOneWidget);
    // La cuenta del saldo que está a la vista (la del ejemplo del contrato).
    expect(
      r.state.uri.queryParameters['cuenta'],
      '11111111-1111-4111-8111-111111111111',
    );
  });

  for (final ancho in [320.0, 360.0]) {
    for (final escala in [1.0, 1.3, 2.0]) {
      testWidgets(
        '${ancho.toInt()} dp, texto ${escala}x: las cuatro enteras, iguales y tocables',
        (t) async {
          t.platformDispatcher.textScaleFactorTestValue = escala;
          addTearDown(t.platformDispatcher.clearAllTestValues);
          await abrir(t, verificada: true, tam: Size(ancho, 740));
          final cajas = <Rect>[];
          for (final accion in _acciones) {
            final f = find.text(accion);
            expect(f, findsOneWidget, reason: accion);
            final parrafo = t.renderObject<RenderParagraph>(f);
            expect(parrafo.didExceedMaxLines, isFalse, reason: accion);
            // Una palabra partida al medio también es un rótulo roto.
            expect(
              parrafo.getMinIntrinsicWidth(double.infinity),
              lessThanOrEqualTo(parrafo.size.width + 0.01),
              reason: '$accion entra en un renglón',
            );
            final boton = find.ancestor(of: f, matching: find.byType(InkWell));
            cajas.add(t.getRect(boton.first));
            expect(cajas.last.height, greaterThanOrEqualTo(48));
          }
          for (final c in cajas) {
            expect(c.width, closeTo(cajas.first.width, 0.01));
          }
          expect(t.takeException(), isNull);
        },
      );
    }
  }

  testWidgets(
    'Pagar: escáner → confirmar con negocio e importe → volver deja en Inicio',
    (t) async {
      final r = await abrir(t, verificada: true, tam: const Size(412, 915));
      await t.tap(find.text('Pagar'));
      await asentar(t);
      expect(find.byType(PantallaEscanear), findsOneWidget);
      leerQr('PSNK1.${'a' * 22}.${'B' * 22}');
      await asentar(t);
      expect(find.byType(PantallaPagarQr), findsOneWidget);
      expect(find.byType(PantallaEscanear), findsNothing);
      expect(find.text('Pollos Doña Rosa'), findsOneWidget);
      expect(find.text('Pagar Bs 45,00'), findsOneWidget);
      expect(r.state.uri.toString(), '/billetera/pagar/confirmar');
      r.pop();
      await asentar(t);
      expect(r.state.uri.path, '/billetera/inicio');
      expect(t.takeException(), isNull);
    },
  );

  // Con la barra de pestañas y el botón puestos: en 360 × 740 la tecla «0» quedó una vez debajo del
  // pie y «50» se escribía «5». Los importes no admiten eso.
  for (final (nombre, ruta) in [
    ('Cargar', '/billetera/recargar'),
    ('Retirar', '/billetera/retirar'),
    ('Pagar sin importe en el QR', '/billetera/pagar/confirmar'),
    ('Transferir', '/billetera/transferir'),
  ]) {
    testWidgets(
      '360 × 740 · $nombre: todas las teclas se alcanzan sin desplazar',
      (t) async {
        final r = await abrir(
          t,
          verificada: true,
          extra: (a) {
            conRetiroDisponible(a);
            a.onPost(
              '/billetera/qr/lecturas',
              (s) => s.reply(200, {
                'qrId': _cuenta,
                'clase': 'INTERNO',
                'modalidad': 'ESTATICO',
                'destinatario': '****4321',
                'destinoDeConfirmacion': 'c6900000-0000-4000-8000-0000000000dd',
                'concepto': 'Almuerzo',
                'negocio': {'socioId': _cuenta, 'nombre': 'Pollos Doña Rosa'},
              }),
            );
          },
        );
        ProviderScope.containerOf(
          t.element(find.byType(Scaffold).first),
        ).read(qrPorPagarProvider.notifier).tomar('PSNK1.x.y');
        r.push<void>(ruta).ignore();
        await asentar(t);
        await teclearMonto(t, '1.050,00');
        expect(
          t.widget<TextField>(find.byType(TextField).first).controller!.text,
          '1050,00',
        );
      },
    );
  }
}
