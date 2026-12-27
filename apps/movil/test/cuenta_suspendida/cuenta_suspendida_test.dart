import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/localizacion.dart';
import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/pantallas/cuenta_suspendida/pantalla_cuenta_suspendida.dart';
import 'package:aportaya_movil/pantallas/cuenta_suspendida/textos_de_cuenta_suspendida.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_del_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/pantalla_mis_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/pantalla_nuevo_ticket.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/pantalla_ticket.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/proveedores.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

import '../alianzas/doble_de_la_tienda.dart' show rechazo;
import '../comun.dart';
import '../widget/soporte/apoyo.dart' show ApiFalsa;
import 'doble_de_la_medida.dart';

/// Condición 70 · la cuenta suspendida. Contra el DOBLE de E17 y E1 y el enrutador real de la app.
void main() {
  Future<Sesion> montar(
    WidgetTester t,
    Dio dio, {
    String inicial = '/billetera/inicio',
    Size tamano = const Size(412, 2200),
    double letra = 1,
    List<Override> mas = const [],
  }) async {
    final sesion = await sesionLimitada();
    addTearDown(sesion.dispose);
    t.view.physicalSize = tamano;
    t.view.devicePixelRatio = 1;
    t.platformDispatcher.textScaleFactorTestValue = letra;
    addTearDown(t.view.reset);
    addTearDown(t.platformDispatcher.clearAllTestValues);
    final rutas = enrutadorDeLaApp(sesion, inicial);
    addTearDown(rutas.dispose);
    await t.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWithValue(sesion),
          relojDeSesionProvider.overrideWithValue(
            () => DateTime.utc(2026, 12, 29, 15),
          ),
          ...mas,
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          supportedLocales: idiomasDeLaApp,
          localizationsDelegates: delegadosDeIdioma,
          routerConfig: rutas,
        ),
      ),
    );
    await t.pumpAndSettle();
    return sesion;
  }

  final responder = find.byKey(const ValueKey('cuenta-responder'));
  final neutra = find.byKey(const ValueKey('cuenta-neutra'));

  testWidgets(
    'correcto: al entrar cae en la pantalla y dice el motivo permitido, hasta cuándo y qué puede hacer',
    (t) async {
      await montar(t, servidorDeLaCuenta());
      expect(find.byType(PantallaCuentaSuspendida), findsOneWidget);
      expect(
        find.text(TextosDeCuentaSuspendida.motivo('CUENTA_COMPROMETIDA')!),
        findsOneWidget,
      );
      expect(
        find.text(TextosDeCuentaSuspendida.limiteRespuesta),
        findsOneWidget,
      );
      expect(responder, findsOneWidget);
      expect(find.text('Grupo de prueba'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('cuota-$cuotaDePrueba')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('cuenta-salir')), findsOneWidget);
    },
  );

  testWidgets(
    'límite: pedir el inicio, los movimientos o retirar no llama a nada que el servidor le cierre',
    (t) async {
      const abiertas = {
        '/identidad/medidas-cuenta/mia',
        '/grupos/participaciones',
        '/aportes/participantes/$participanteDePrueba/obligaciones-abiertas',
        '/conversaciones/soporte/tickets',
      };
      for (final destino in [
        '/billetera/inicio',
        '/billetera/extracto',
        '/billetera/retirar',
      ]) {
        final pedidos = <String>{};
        final dio = servidorDeLaCuenta();
        dio.interceptors.insert(
          0,
          InterceptorsWrapper(
            onRequest: (o, h) {
              pedidos.add(o.path);
              h.next(o);
            },
          ),
        );
        await montar(t, dio, inicial: destino);
        expect(find.byType(PantallaCuentaSuspendida), findsOneWidget);
        expect(pedidos.difference(abiertas), isEmpty, reason: destino);
        await t.pumpWidget(const SizedBox());
      }
    },
  );

  testWidgets(
    'límite: sin expediente, prohibido o con una forma desconocida se ve exactamente lo mismo',
    (t) async {
      final vistas = <String>{};
      for (final respuesta in <(int, Object?)>[
        (200, {'hayMedida': false}),
        (403, rechazo('AP-SEG-01')),
        (404, rechazo('AP-VAL-05')),
        (200, {'hayMedida': true, 'causal': 'LAVADO'}),
        (200, {'hayMedida': false, 'motivo': 'LAVADO DE ACTIVOS'}),
      ]) {
        await montar(t, servidorDeLaCuenta(mia: () => respuesta));
        expect(neutra, findsOneWidget, reason: '$respuesta');
        expect(responder, findsNothing);
        vistas.add(
          t
              .widgetList<Text>(find.byType(Text))
              .map((x) => x.data ?? '')
              .join('|'),
        );
        await t.pumpWidget(const SizedBox());
      }
      expect(vistas, hasLength(1));
      expect(vistas.single.toLowerCase(), isNot(contains('lavado')));
    },
  );

  testWidgets(
    'límite: una causal que esta versión no conoce no se nombra, y se puede responder igual',
    (t) async {
      await montar(
        t,
        servidorDeLaCuenta(mia: () => (200, medida(causal: 'ORDEN_JUDICIAL'))),
      );
      expect(find.textContaining('JUDICIAL'), findsNothing);
      expect(find.textContaining('judicial'), findsNothing);
      expect(responder, findsOneWidget);
    },
  );

  testWidgets('cada estado dice qué sigue', (t) async {
    const ayer = '2026-12-28T03:59:59Z';
    const manana = '2026-12-31T03:59:59Z';
    for (final (estado, mas, texto, hayBoton) in [
      ('CAUTELAR', <String, dynamic>{}, 'Podés contarnos qué pasó', true),
      ('EN_DESCARGO', {'descargoHasta': ayer}, 'Lo estamos revisando', false),
      ('DECIDIDA', {'apelarHasta': manana}, 'Podés pedir otra revisión', true),
      ('DECIDIDA', {'apelarHasta': ayer}, 'Terminó la revisión', false),
      ('EN_APELACION', <String, dynamic>{}, 'Lo estamos revisando', false),
      ('FIRME', {'vigenteHasta': manana}, 'Terminó la revisión', false),
      ('REVOCADA', <String, dynamic>{}, 'Tu cuenta ya no está limitada', false),
      ('UNO_NUEVO', <String, dynamic>{}, 'Tu cuenta está en revisión', false),
    ]) {
      await montar(
        t,
        servidorDeLaCuenta(
          mia: () => (200, medida(estado: estado, mas: mas)),
        ),
      );
      expect(find.text(texto), findsWidgets, reason: estado);
      expect(
        responder,
        hayBoton ? findsOneWidget : findsNothing,
        reason: '$estado $mas',
      );
      await t.pumpWidget(const SizedBox());
    }
  });

  testWidgets(
    'inválido: sin conexión se puede reintentar y lo demás sigue a mano',
    (t) async {
      var caido = true;
      await montar(
        t,
        servidorDeLaCuenta(
          mia: () => caido ? (503, rechazo('AP-INT-03')) : (200, medida()),
        ),
      );
      expect(neutra, findsNothing);
      expect(find.byKey(const ValueKey('cuenta-salir')), findsOneWidget);
      caido = false;
      await t.tap(find.text('Volver a intentar').first);
      await t.pumpAndSettle();
      expect(responder, findsOneWidget);
    },
  );

  testWidgets(
    'límite: si el servidor no abre el pago lo dice sin parecer un error; sin cuotas, está al día',
    (t) async {
      await montar(t, servidorDeLaCuenta(pagar: false));
      expect(
        find.text(TextosDeCuentaSuspendida.cuotasCerradas),
        findsOneWidget,
      );
      expect(find.text('Volver a intentar'), findsNothing);
      await t.pumpWidget(const SizedBox());
      await montar(t, servidorDeLaCuenta(conCuota: false));
      expect(find.text(TextosDeCuentaSuspendida.alDia), findsOneWidget);
    },
  );

  testWidgets(
    'responder: corto no se manda; un corte conserva lo escrito y reintentar usa la misma clave',
    (t) async {
      final claves = <String?>[];
      var falla = true;
      await montar(
        t,
        servidorDeLaCuenta(
          alEscribir: (o) {
            claves.add(o.headers['Idempotency-Key'] as String?);
            return falla
                ? (503, rechazo('AP-INT-03'))
                : (200, <String, dynamic>{});
          },
        ),
      );
      await t.tap(responder);
      await t.pumpAndSettle();
      final campo = find.descendant(
        of: find.byKey(const ValueKey('caso-texto')),
        matching: find.byType(EditableText),
      );
      final enviar = find.byKey(const ValueKey('caso-enviar'));
      await t.enterText(campo, 'No fui yo');
      await t.tap(enviar);
      await t.pumpAndSettle();
      expect(claves, isEmpty);
      expect(find.text(TextosDeCuentaSuspendida.corto), findsOneWidget);

      const texto = 'Perdí el teléfono el lunes y avisé ese mismo día.';
      await t.enterText(campo, texto);
      await t.tap(enviar);
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('caso-error')), findsOneWidget);
      expect(find.text(texto), findsOneWidget);
      falla = false;
      await t.tap(enviar);
      await t.pumpAndSettle();
      expect(claves, hasLength(2));
      expect(claves.toSet(), hasLength(1));
      expect(claves.first, isNotNull);
      expect(find.byType(PantallaCuentaSuspendida), findsOneWidget);
    },
  );

  testWidgets('apelar dos veces: explica que ya estaba pedida', (t) async {
    await montar(
      t,
      servidorDeLaCuenta(
        mia: () => (
          200,
          medida(
            estado: 'DECIDIDA',
            mas: const {'apelarHasta': '2027-01-05T03:59:59Z'},
          ),
        ),
        alEscribir: (_) => (422, rechazo('AP-CU134-09')),
      ),
    );
    await t.tap(responder);
    await t.pumpAndSettle();
    await t.enterText(
      find.descendant(
        of: find.byKey(const ValueKey('caso-texto')),
        matching: find.byType(EditableText),
      ),
      'La decisión no tomó en cuenta mi denuncia.',
    );
    await t.tap(find.byKey(const ValueKey('caso-enviar')));
    await t.pumpAndSettle();
    expect(
      find.textContaining('Ya habías pedido otra revisión'),
      findsOneWidget,
    );
  });

  testWidgets(
    'límite: una cuota con el pago en proceso ofrece «Ver cómo va» y no pagar otra vez',
    (t) async {
      await montar(t, servidorDeLaCuenta(enProceso: true));
      expect(find.textContaining('está en proceso'), findsOneWidget);
      expect(find.textContaining('Pagar Bs'), findsNothing);
      await t.tap(find.text(TextosDeCuentaSuspendida.verComoVa));
      await t.pumpAndSettle();
      expect(find.byType(PantallaAportar), findsOneWidget);
      expect(find.text(TextosDelAporte.enProceso), findsOneWidget);
      expect(find.text(TextosDelAporte.verComoQuedo), findsOneWidget);
      expect(find.textContaining('Aportar Bs'), findsNothing);
    },
  );

  group('soporte', () {
    final puerta = find.byKey(const ValueKey('cuenta-soporte'));

    testWidgets('límite: cerrado o caído, ni botón ni promesa', (t) async {
      for (final respuesta in <(int, Object?)>[
        (403, rechazo('AP-SEG-02')),
        (503, rechazo('AP-INT-03')),
      ]) {
        await montar(t, servidorDeLaCuenta(soporte: () => respuesta));
        expect(puerta, findsNothing);
        expect(find.text(TextosDeCuentaSuspendida.ayudaTitulo), findsNothing);
        await t.pumpWidget(const SizedBox());
      }
    });

    testWidgets(
      'correcto: abierto, lleva a sus tickets, al formulario y al hilo donde contesta, sin foto, cierre ni reclamo',
      (t) async {
        final api = ApiFalsa();
        await montar(
          t,
          servidorDeLaCuenta(),
          mas: [
            apiDeSoporteProvider.overrideWithValue(api),
            avisosDeSoporteProvider.overrideWithValue(const Stream.empty()),
          ],
        );
        await t.tap(puerta);
        await t.pumpAndSettle();
        expect(find.byType(PantallaMisTickets), findsOneWidget);
        await t.tap(find.text(TextosDeTickets.pedirAyuda));
        await t.pumpAndSettle();
        expect(find.byType(PantallaNuevoTicket), findsOneWidget);
        expect(find.text(TextosDeTickets.fotoDespues), findsNothing);
        expect(find.text(TextosDeTickets.reclamar), findsNothing);
        Navigator.of(t.element(find.byType(PantallaNuevoTicket))).pop();
        await t.pumpAndSettle();
        await t.tap(find.text('Pagué mi aporte y no aparece'));
        await t.pumpAndSettle();
        expect(find.byType(PantallaTicket), findsOneWidget);
        expect(find.text(TextosDeTickets.cerrar), findsNothing);
        expect(find.byTooltip(TextosDeTickets.adjuntar), findsNothing);
        await t.enterText(find.byType(TextField), 'Sigo esperando');
        await t.pump();
        await t.tap(find.byTooltip(TextosDeTickets.enviar));
        await t.pumpAndSettle();
        expect(
          api.llamadas.where((l) => l.startsWith('escribir')),
          hasLength(1),
        );
      },
    );
  });

  testWidgets('en 320 px y con la letra al doble no desborda', (t) async {
    await montar(
      t,
      servidorDeLaCuenta(),
      tamano: const Size(320, 700),
      letra: 2,
    );
    expect(t.takeException(), isNull);
    expect(find.byType(PantallaCuentaSuspendida), findsOneWidget);
  });

  group('rutas', () {
    String? decidir(String destino, {bool limitada = true}) => decidirRuta(
      estado: EstadoDeSesion.activa,
      destino: Uri.parse(destino),
      limitada: limitada,
    );

    test('suspendida: lo que el servidor no abre lleva a su pantalla', () {
      for (final r in [
        '/billetera/inicio',
        '/billetera/retirar',
        '/alianzas/tienda',
        '/soporte/ayuda',
        '/notificaciones',
        '/ingreso?volver=%2Fbilletera%2Fretirar',
        '/una/ruta/nueva',
        '/soporte/ticketsotros',
        '/pasanaku/expedientesotros',
      ]) {
        expect(decidir(r), rutaDeCuentaSuspendida, reason: r);
      }
      for (final r in [
        rutaDeCuentaSuspendida,
        '$rutaDeCuentaSuspendida/x/descargo',
        '/pasanaku/expedientes',
        '/pasanaku/expedientes/x/apelacion',
        '/pasanaku/obligaciones/x/aportar',
        '/soporte/tickets',
      ]) {
        expect(decidir(r), isNull, reason: r);
      }
    });

    test('sin suspensión, esa pantalla no existe', () {
      expect(
        decidir(rutaDeCuentaSuspendida, limitada: false),
        '/billetera/inicio',
      );
      expect(decidir('/alianzas/tienda', limitada: false), isNull);
    });

    test(
      'la sesión se entera al renovar el token, en los dos sentidos',
      () async {
        final sesion = await sesionLimitada();
        addTearDown(sesion.dispose);
        var avisos = 0;
        sesion.addListener(() => avisos++);
        expect(sesion.limitada, isTrue);
        await sesion.renovar(
          acceso: tokenDePrueba(limitado: false),
          refresco: 'r',
        );
        expect(sesion.limitada, isFalse);
        await sesion.renovar(acceso: tokenDePrueba(), refresco: 'r');
        expect(sesion.limitada, isTrue);
        expect(avisos, 2);
        expect(cuentaLimitadaDelToken('ilegible'), isFalse);
        expect(cuentaLimitadaDelToken(null), isFalse);
      },
    );
  });
}
