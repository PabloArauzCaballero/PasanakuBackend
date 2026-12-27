import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import '../comun_retiro.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const instrumento = '22222222-2222-4222-8222-222222222222';
const ruta = '/billetera/retiros';
final _ahora = DateTime.utc(2026, 12, 9, 12);

/// Retirar a la cuenta guardada. **Nunca** se pide un identificador: en ningún estado hay otro campo
/// de texto que el del monto. Tres niveles del contrato (regla 65) contra un DOBLE declarado.
void main() {
  Future<List<Map<String, dynamic>>> montar(
    WidgetTester tester,
    Map<String, dynamic>? Function() cuentaDeCobro, {
    bool sinRed = false,
    bool gratuita = false,
    List<Map<String, dynamic>> anteriores = const [],
  }) async {
    tester.view.physicalSize = const Size(412, 1800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final cuerpos = <Map<String, dynamic>>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' && o.path == ruta) {
            final d = o.data;
            cuerpos.add(
              Map<String, dynamic>.from(
                (d is String ? jsonDecode(d) : d) as Map,
              ),
            );
          }
          h.next(o);
        },
      ),
    );
    conRetiroDisponible(
      adaptador,
      cuenta: cuentaDeCobro,
      gratuita: gratuita,
      anteriores: anteriores,
    );
    if (sinRed) {
      adaptador.onGet(
        '/cuentas-bancarias/mia',
        (s) => s.reply(503, {
          'codigo': 'AP-GW-503',
          'mensaje': 'sin servicio',
          'trazaId': 't',
        }),
      );
    }
    // dec11 lote8: el segundo factor es un desafío ligado al retiro; el código se pide después de abrirlo.
    adaptador
      ..onPost(
        '/sesiones/desafios',
        (s) => s.reply(201, {
          'desafioId': '33333333-3333-4333-8333-333333333333',
          'expiraEn': _ahora.add(const Duration(minutes: 5)).toIso8601String(),
          'tipoDeFactor': 'TOTP',
        }),
      )
      ..onPost(
        RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
        (s) => s.reply(200, {
          'evidencia': 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1In0.firma-de-prueba',
          'expiraEn': _ahora.add(const Duration(minutes: 5)).toIso8601String(),
          'jti': '44444444-4444-4444-8444-444444444444',
        }),
      )
      ..onPost(
        ruta,
        (s) => s.reply(
          201,
          ejemplo('nucleo-financiero', 'solicitarRetiro', 'ok')['cuerpo'],
        ),
      );
    await tester.pumpWidget(
      conApp(
        const PantallaRetirar(cuentaId: cuenta),
        dio: dio,
        extra: [relojDeSesionProvider.overrideWithValue(() => _ahora)],
      ),
    );
    await asentar(tester);
    return cuerpos;
  }

  Finder boton(String texto) => find.widgetWithText(FilledButton, texto);
  bool apagado(WidgetTester t, String texto) =>
      t.widget<FilledButton>(boton(texto)).onPressed == null;

  /// El monto y nada más: si aparece un segundo campo, volvió el identificador.
  void soloElMonto() => expect(find.byType(TextField), findsOneWidget);

  Future<void> escribirElCodigo(WidgetTester t) async {
    await t.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      '123456',
    );
    await asentar(t);
  }

  testWidgets(
    'correcto: a la cuenta guardada, viendo antes cuánto llega y citando esa cotización',
    (tester) async {
      final cuerpos = await montar(tester, cuentaDeCobroJson);
      expect(find.text('Banco de prueba · ••••\u00A04321'), findsOneWidget);
      expect(find.text('Cambiar'), findsOneWidget);
      soloElMonto();
      await teclearMonto(tester, '50');
      await tester.pump();
      expect(
        boton('Confirmar con tu segundo factor'),
        findsNothing,
        reason: 'no se confirma sin haber visto el costo',
      );
      await tester.tap(boton('Ver cuánto recibís'));
      await asentar(tester);
      // Al lado del botón que autoriza: cuánto llega y a qué cuenta.
      expect(
        find.text('Recibís Bs 49,00 en Banco de prueba •••• 4321'),
        findsOneWidget,
      );
      expect(find.text('Comisión'), findsOneWidget);
      await tester.tap(boton('Confirmar con tu segundo factor'));
      await asentar(tester);
      await escribirElCodigo(tester);
      expect(cuerpos, hasLength(1));
      expect(cuerpos.single['instrumentoDestinoId'], instrumento);
      expect(cuerpos.single['cotizacionId'], cotizacionDelRetiro);
      expect(cuerpos.single.containsKey('factorMfa'), isFalse);
      expect(cuerpos.single['evidenciaMfa'], isNotNull);
      // El retiro pedido se sigue acá mismo; no se da por acreditado.
      expect(find.text('Retiro solicitado'), findsOneWidget);
      expect(find.text('Retiro acreditado'), findsNothing);
    },
  );

  testWidgets('correcto: gratuito lo dice y no cita ninguna cotización', (
    tester,
  ) async {
    final cuerpos = await montar(tester, cuentaDeCobroJson, gratuita: true);
    await llegarAlCodigo(tester);
    expect(find.text('Este retiro no tiene costo.'), findsOneWidget);
    await escribirElCodigo(tester);
    expect(cuerpos.single.containsKey('cotizacionId'), isFalse);
  });

  testWidgets(
    'límite: en espera de seguridad avisa el plazo y no deja seguir',
    (tester) async {
      await montar(
        tester,
        () => cuentaDeCobroJson(
          disponibleDesde: _ahora.add(const Duration(hours: 30)),
        ),
      );
      expect(
        find.text('Tu cuenta está en espera de seguridad'),
        findsOneWidget,
      );
      expect(find.text('Disponible desde'), findsOneWidget);
      await teclearMonto(tester, '50');
      await tester.pump();
      expect(apagado(tester, 'Ver cuánto recibís'), isTrue);
    },
  );

  for (final (estado, texto) in [
    ('PENDIENTE', 'Pendiente de verificación'),
    ('EN_REVISION', 'En revisión'),
    ('RECHAZADA', 'Rechazada'),
  ]) {
    testWidgets('límite: cuenta $estado → lo dice, lleva a verla y no retira', (
      tester,
    ) async {
      await montar(tester, () => cuentaDeCobroJson(estado: estado));
      expect(find.text(texto), findsOneWidget);
      expect(find.text('Ver mi cuenta'), findsOneWidget);
      await teclearMonto(tester, '50');
      await tester.pump();
      expect(apagado(tester, 'Ver cuánto recibís'), isTrue);
      soloElMonto();
    });
  }

  testWidgets(
    'límite: sin cuenta → la registra, vuelve, y el monto sigue escrito',
    (tester) async {
      Map<String, dynamic>? guardada;
      final (:dio, :adaptador) = dioSimulado();
      tester.view.physicalSize = const Size(412, 1800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      conRetiroDisponible(adaptador, cuenta: () => guardada);
      final rutas = GoRouter(
        routes: [
          GoRoute(
            path: '/',
            builder: (_, _) => const PantallaRetirar(cuentaId: cuenta),
          ),
          GoRoute(
            path: rutaMiCuentaDeCobro,
            builder: (c, _) => Scaffold(
              body: TextButton(
                onPressed: () {
                  guardada = cuentaDeCobroJson();
                  c.pop();
                },
                child: const Text('guardar y volver'),
              ),
            ),
          ),
        ],
      );
      await tester.pumpWidget(
        conApp(
          Router.withConfig(config: rutas),
          dio: dio,
          extra: [relojDeSesionProvider.overrideWithValue(() => _ahora)],
        ),
      );
      await asentar(tester);
      await teclearMonto(tester, '50');
      await tester.pump();
      expect(find.text('Decinos adónde te mandamos la plata'), findsOneWidget);
      expect(apagado(tester, 'Ver cuánto recibís'), isTrue);
      soloElMonto();
      await tester.tap(find.text('Registrar mi cuenta'));
      await asentar(tester);
      await tester.tap(find.text('guardar y volver'));
      await asentar(tester);
      expect(find.text('Banco de prueba · ••••\u00A04321'), findsOneWidget);
      expect(find.text('50'), findsOneWidget);
      expect(apagado(tester, 'Ver cuánto recibís'), isFalse);
    },
  );

  testWidgets(
    'inválido: si no se pudo leer la cuenta lo dice y deja reintentar',
    (tester) async {
      await montar(tester, cuentaDeCobroJson, sinRed: true);
      await asentar(tester);
      expect(find.text('No pudimos leer tu cuenta'), findsOneWidget);
      expect(find.text('Reintentar'), findsOneWidget);
      soloElMonto();
    },
  );

  testWidgets('los retiros anteriores se ven con su estado', (tester) async {
    await montar(
      tester,
      cuentaDeCobroJson,
      anteriores: [
        miRetiroJson(estado: 'EN_PROCESO'),
        miRetiroJson(
          orden: '66666666-6666-4666-8666-666666666666',
          estado: 'PAGADA',
        ),
      ],
    );
    await asentar(tester);
    expect(find.text('Tus últimos retiros'), findsOneWidget);
    expect(find.text('Tu retiro está en proceso'), findsOneWidget);
    expect(find.text('Retiro acreditado'), findsOneWidget);
  });
}
