import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/puertos/almacen_seguro.dart';
import 'package:aportaya_movil/navegacion/abrir_destino.dart';
import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/navegacion/ruta_del_aviso.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/navegacion/shell.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../goldens/cargar_fuentes_de_aplicacion.dart';
import '../notificaciones/bandeja_de_prueba.dart';

class _EnMemoria implements AlmacenSeguro {
  final _datos = <String, String>{};
  @override
  Future<String?> leer(String clave) async => _datos[clave];
  @override
  Future<void> guardar(String clave, String valor) async =>
      _datos[clave] = valor;
  @override
  Future<void> borrar(String clave) async => _datos.remove(clave);
}

Future<GoRouter> _app(WidgetTester tester, {bool verificada = false}) async {
  tester.view.physicalSize = const Size(412, 850);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  final sesion = Sesion(_EnMemoria());
  await sesion.abrir(
    acceso:
        '${parte({'alg': 'none'})}.${parte({
          'sub': 'e8400000-0000-4000-8000-000000000001',
          'permisos': [if (verificada) 'BILLETERA_VER'],
        })}.',
  );
  final enrutador = crearEnrutador(
    inicial: '/billetera/inicio',
    sesion: sesion,
  );
  addTearDown(enrutador.dispose);
  addTearDown(sesion.dispose);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        sesionProvider.overrideWithValue(sesion),
        bandejaCon(const []),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await tester.pump(const Duration(seconds: 1));
  return enrutador;
}

String _aLaVista(GoRouter r) => r.state.uri.path;

/// Encontrado el 2026-12-25 con la app contra los servicios reales: tocar cualquier aviso
/// dejaba la pantalla en blanco. Usa el árbol de rutas verdadero, sin dobles de navegación.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ruta in destinosDeAvisos) {
    testWidgets('desde la bandeja, $ruta se ve y hay un solo marco', (
      tester,
    ) async {
      final r = await _app(tester, verificada: exigeIdentidadVerificada(ruta));
      r.push('/notificaciones/bandeja');
      await tester.pump(const Duration(seconds: 1));

      abrirDestino(r, ruta);
      await tester.pump(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));

      expect(tester.takeException(), isNull);
      expect(find.byType(ShellPrincipal, skipOffstage: false), findsOneWidget);
      expect(find.byType(Scaffold), findsWidgets);
      expect(_aLaVista(r), ruta == '/pasanaku' ? '/pasanaku/mi-estado' : ruta);
      expect(r.canPop(), isTrue, reason: 'hay que poder volver');
    });
  }

  testWidgets(
    'sin identidad verificada, el aviso de la cuenta de cobro la pide',
    (tester) async {
      final r = await _app(tester);
      abrirDestino(r, '/pasanaku/mi-cuenta-de-cobro');
      await tester.pump(const Duration(seconds: 1));
      expect(_aLaVista(r), rutaDeIdentidadRequerida);
      expect(
        r.state.uri.queryParameters['volver'],
        '/pasanaku/mi-cuenta-de-cobro',
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('límite: con la app en Inicio también se apila y se vuelve', (
    tester,
  ) async {
    final r = await _app(tester);
    abrirDestino(r, '/soporte/ayuda');
    await tester.pump(const Duration(seconds: 1));
    expect(_aLaVista(r), '/soporte/ayuda');
    r.pop();
    await tester.pump(const Duration(seconds: 1));
    expect(_aLaVista(r), '/billetera/inicio');
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'inválido: dos pantallas tapando las pestañas se cierran las dos',
    (tester) async {
      final r = await _app(tester);
      r.push('/notificaciones/bandeja');
      await tester.pump(const Duration(seconds: 1));
      r.push('/conversaciones');
      await tester.pump(const Duration(seconds: 1));
      abrirDestino(r, '/billetera/extracto');
      await tester.pump(const Duration(seconds: 1));
      expect(tester.takeException(), isNull);
      expect(find.byType(ShellPrincipal, skipOffstage: false), findsOneWidget);
      expect(_aLaVista(r), '/billetera/extracto');
    },
  );
}
