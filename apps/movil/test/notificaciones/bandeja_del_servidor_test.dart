import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/lista_de_avisos.dart';
import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/textos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'bandeja_de_prueba.dart';

/// CU-184 en la app · los tres niveles del contrato, contra el doble del servidor.
void main() {
  late ServidorDeAvisos servidor;
  final hoy = DateTime.now();

  setUp(() => servidor = ServidorDeAvisos());

  Future<ProviderContainer> abrir(
    WidgetTester tester, {
    bool conSesion = true,
  }) async {
    final sesion = conSesion
        ? await sesionActivaDePrueba()
        : await sesionAnonimaDePrueba();
    final rutas = GoRouter(
      routes: [
        GoRoute(path: '/', builder: (_, _) => const PantallaDeBandeja()),
        GoRoute(
          path: '/billetera/extracto',
          builder: (_, _) => const Text('extracto'),
        ),
      ],
    );
    addTearDown(rutas.dispose);
    await tester.pumpWidget(
      conApp(
        Router.withConfig(config: rutas),
        dio: dioSimulado().dio..httpClientAdapter = servidor,
        movimientoReducido: true,
        extra: [sesionProvider.overrideWith((ref) => sesion)],
      ),
    );
    await asentar(tester);
    return ProviderScope.containerOf(
      tester.element(find.byType(PantallaDeBandeja)),
    );
  }

  testWidgets('correcto: muestra lo de la cuenta y la publicidad aparte', (
    tester,
  ) async {
    servidor
      ..llega(1, hoy, titulo: 'Se acreditó tu recarga')
      ..llega(2, hoy, titulo: 'Hay ofertas', grupo: 'PUBLICIDAD');
    final contenedor = await abrir(tester);

    expect(find.text('Se acreditó tu recarga'), findsOne);
    expect(find.text('Hay ofertas'), findsNothing);
    expect(find.text('Mi cuenta (1)'), findsOne);
    expect(
      contenedor.read(noLeidasProvider),
      1,
      reason: 'la campana no cuenta la publicidad',
    );

    await tester.tap(find.text('Publicidad (1)'));
    await asentar(tester);
    expect(find.text('Hay ofertas'), findsOne);
    expect(find.text('Se acreditó tu recarga'), findsNothing);
  });

  testWidgets('correcto: tocar un aviso lo deja leído y abre su pantalla', (
    tester,
  ) async {
    servidor.llega(1, hoy, ruta: '/billetera/extracto');
    final contenedor = await abrir(tester);
    await tester.tap(find.text('Aviso 1'));
    await asentar(tester);

    expect(find.text('extracto'), findsOne);
    expect(servidor.con('POST').single.path, '/bandeja/${idDeAviso(1)}/leido');
    expect(contenedor.read(noLeidasProvider), 0);
  });

  testWidgets('correcto: marcar todos no tapa el que llegó después', (
    tester,
  ) async {
    final reciente = hoy.subtract(const Duration(minutes: 5));
    servidor
      ..llega(1, reciente)
      ..llega(2, reciente.subtract(const Duration(minutes: 1)));
    final contenedor = await abrir(tester);
    servidor.llega(3, reciente.add(const Duration(minutes: 1)));

    await tester.tap(find.byTooltip(TextosNotificaciones.marcarTodos));
    await asentar(tester);

    expect(find.text('Aviso 3'), findsOne);
    expect(contenedor.read(noLeidasProvider), 1);
  });

  testWidgets('límite: 60 avisos llegan de a páginas, cada uno una vez', (
    tester,
  ) async {
    for (var i = 0; i < 60; i++) {
      servidor.llega(i, hoy.subtract(Duration(hours: i)));
    }
    final contenedor = await abrir(tester);
    final proveedor = bandejaProvider(GrupoDeAvisos.cuenta);
    expect(contenedor.read(proveedor).value!.avisos, hasLength(25));

    for (var i = 0; i < 12; i++) {
      await tester.drag(
        find.text(TextosNotificaciones.titulo).last,
        const Offset(0, -900),
        warnIfMissed: false,
      );
      await tester.fling(
        find.byType(ListaDeAvisos),
        const Offset(0, -2500),
        3000,
      );
      await asentar(tester);
    }
    final ids = contenedor.read(proveedor).value!.avisos.map((a) => a.id);
    expect(ids, hasLength(60));
    expect(ids.toSet(), hasLength(60));
  });

  testWidgets('límite: vacía orienta, en los dos grupos', (tester) async {
    await abrir(tester);
    expect(find.text(TextosNotificaciones.tituloVacio), findsOne);
    expect(find.byTooltip(TextosNotificaciones.marcarTodos), findsNothing);
    await tester.tap(find.text(TextosNotificaciones.publicidad));
    await asentar(tester);
    expect(find.text(TextosNotificaciones.tituloVacioPublicidad), findsOne);
  });

  testWidgets('límite: sin sesión no pide avisos', (tester) async {
    servidor.llega(1, hoy);
    await abrir(tester, conSesion: false);
    expect(servidor.pedidos, isEmpty);
  });

  testWidgets('inválido: si falla lo dice, y reintentar la trae', (
    tester,
  ) async {
    servidor
      ..llega(1, hoy)
      ..fallas['/bandeja'] = 503;
    final contenedor = await abrir(tester);
    expect(find.text('Volver a intentar'), findsOne);
    expect(contenedor.read(noLeidasProvider), 0);

    servidor.fallas.clear();
    await tester.tap(find.text('Volver a intentar'));
    await asentar(tester);
    expect(find.text('Aviso 1'), findsOne);
  });

  testWidgets('inválido: si no se pudo marcar todos, siguen sin leer', (
    tester,
  ) async {
    servidor
      ..llega(1, hoy)
      ..fallas['/leidos'] = 503;
    final contenedor = await abrir(tester);
    await tester.tap(find.byTooltip(TextosNotificaciones.marcarTodos));
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.text(TextosNotificaciones.noSePudoMarcar), findsOne);
    expect(contenedor.read(noLeidasProvider), 1);
    await tester.pumpAndSettle(const Duration(seconds: 5));
  });

  testWidgets('inválido: una ruta que no es de la app se lee, pero no abre '
      'nada', (tester) async {
    servidor.llega(1, hoy, ruta: 'https://ejemplo.invalid/robo');
    await abrir(tester);
    await tester.tap(find.text('Aviso 1'));
    await asentar(tester);
    expect(find.byType(PantallaDeBandeja), findsOne);
    expect(servidor.avisos.single['leido'], isTrue);
  });
}
