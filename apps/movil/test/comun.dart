import 'dart:convert';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import 'package:aportaya_diseno/moviles/teclado_numerico.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/puertos/almacen_seguro.dart';
import 'package:aportaya_movil/dominio/puertos/haptica.dart';
import 'package:aportaya_movil/proveedores/haptica.dart';
import 'package:aportaya_movil/proveedores/pagos_de_prueba.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';

/// El título de una pantalla con `PantallaConCabecera` se dibuja dos veces (el grande
/// y la copia chica que entra al compactar), pero el lector lo anuncia una sola vez:
/// como encabezado. Esto encuentra ese único encabezado.
Finder encabezadoDePantalla(String titulo) => find.ancestor(
  of: find.text(titulo),
  matching: find.byWidgetPredicate(
    (w) => w is Semantics && (w.properties.header ?? false),
  ),
);

/// Almacén en memoria: las pruebas no tocan el Keystore.
class AlmacenEnMemoria implements AlmacenSeguro {
  final _datos = <String, String>{};
  @override
  Future<String?> leer(String clave) async => _datos[clave];
  @override
  Future<void> guardar(String clave, String valor) async =>
      _datos[clave] = valor;
  @override
  Future<void> borrar(String clave) async => _datos.remove(clave);
}

Future<Sesion> sesionActivaDePrueba() async {
  final sesion = Sesion(
    AlmacenEnMemoria(),
    () => DateTime.utc(2026, 10, 11, 12),
  );
  await sesion.abrir(acceso: 'token-sintetico', refresco: 'refresco-sintetico');
  return sesion;
}

Future<Sesion> sesionAnonimaDePrueba() async {
  final sesion = Sesion(
    AlmacenEnMemoria(),
    () => DateTime.utc(2026, 10, 11, 12),
  );
  await sesion.hidratar();
  return sesion;
}

/// La base para el Dio de pruebas — nunca `baseDelGateway`: en `flutter test` no hay
/// `--dart-define=API=...`, así que `baseDelGateway` es `null` a propósito (H3.S3.M2:
/// sin el define, no hay URL por omisión). El adaptador de acá abajo es simulado y
/// nunca hace una petición real, así que el valor exacto no importa — solo que sea
/// una URL válida para que `Dio` no se queje al construirse.
const String _baseDePrueba = 'https://pruebas.aportaya.bo/api/v1';

/// Un Dio con adaptador simulado y los MISMOS interceptores que la app real.
({Dio dio, DioAdapter adaptador}) dioSimulado() {
  final dio = Dio(
    BaseOptions(
      baseUrl: _baseDePrueba,
      headers: {'Accept': 'application/json'},
    ),
  );
  final adaptador = DioAdapter(dio: dio, matcher: const UrlRequestMatcher());
  adaptador.onGet(
    RegExp(r'/billetera/[^/]+/movimientos'),
    (s) => s.reply(200, {
      'cuentaId': '11111111-1111-4111-8111-111111111111',
      'movimientos': <Object>[],
    }),
  );
  instalarInterceptores(dio, Sesion(AlmacenEnMemoria()));
  return (dio: dio, adaptador: adaptador);
}

/// Los tres contratos vigentes que devuelve `GET /cumplimiento/contratos/vigentes`.
///
/// Toda pantalla del alta que llegue al contrato los necesita: sin ellos las tres
/// casillas no tienen ids que mandar y «Aceptar y continuar» queda apagado con razón.
List<Map<String, dynamic>> contratosVigentesDePrueba() => [
  for (final (tipo, codigo) in [
    ('BILLETERA', 'CTO-BILLETERA'),
    ('TARIFAS', 'CTO-TARIFAS'),
    ('TRATAMIENTO_DATOS', 'CTO-DATOS'),
  ])
    {
      'id':
          '00000000-0000-4000-8000-0000000000${tipo.length.toString().padLeft(2, '0')}',
      'codigo': codigo,
      'version': 1,
      'tipo': tipo,
      'urlDocumento': 'https://aportaya.bo/legal/$codigo.pdf',
      'hashDocumento': 'a' * 64,
      'vigenteDesde': '2026-01-01T00:00:00Z',
    },
];

/// Deja el adaptador listo para responder esa consulta.
void conContratosVigentes(DioAdapter adaptador) => adaptador.onGet(
  '/cumplimiento/contratos/vigentes',
  (s) => s.reply(200, contratosVigentesDePrueba()),
);

/// El ejemplo del contrato, leído del MISMO archivo que Prism sirve y que Vitest usa.
Map<String, dynamic> ejemplo(
  String servicio,
  String operacion,
  String escenario,
) {
  final archivo = File(
    '${raizDelRepositorio()}/packages/simulado/ejemplos/$servicio/$operacion.json',
  );
  final json = jsonDecode(archivo.readAsStringSync()) as Map<String, dynamic>;
  return (json['escenarios'] as Map<String, dynamic>)[escenario]
      as Map<String, dynamic>;
}

/// La orden de recarga con QR del contrato, pero que vence DENTRO de [minutos]: la fecha fija
/// del ejemplo ya pasó y la cuenta regresiva la mostraría vencida.
Map<String, dynamic> recargaConQrVigente({int minutos = 10}) => {
  ...Map<String, dynamic>.from(
    ejemplo('nucleo-financiero', 'solicitarRecarga', 'qrDePrueba')['cuerpo']
        as Map,
  ),
  'expiraEn': DateTime.now()
      .add(Duration(minutes: minutos))
      .toUtc()
      .toIso8601String(),
};

String raizDelRepositorio() {
  var dir = Directory.current;
  while (!File('${dir.path}/settings.gradle.kts').existsSync()) {
    final padre = dir.parent;
    if (padre.path == dir.path) {
      throw StateError('no encuentro la raíz del repositorio');
    }
    dir = padre;
  }
  return dir.path;
}

/// Monta un widget con el tema real y los proveedores sobreescritos.
Widget conApp(
  Widget hijo, {
  required Dio dio,
  Brightness brillo = Brightness.light,
  bool movimientoReducido = false,
  Haptica? haptica,
  // Las pruebas representan la build de TEST, que enciende PAGOS_DE_PRUEBA.
  bool pagosDePrueba = true,
  // Los goldens de evidencia no llevan la cinta roja «DEBUG» de la esquina.
  bool sinCintaDeDepuracion = false,
  // Para probar qué sobrevive a cerrar la app: el mismo almacén en dos montajes.
  AlmacenEnMemoria? almacen,
  List<Override> extra = const [],
}) => ProviderScope(
  // Igual que en main.dart: sin reintentos automáticos.
  retry: (retryCount, error) => null,
  overrides: [
    almacenSeguroProvider.overrideWithValue(almacen ?? AlmacenEnMemoria()),
    dioProvider.overrideWithValue(dio),
    if (haptica != null) hapticaProvider.overrideWithValue(haptica),
    pagosDePruebaProvider.overrideWithValue(pagosDePrueba),
    ...extra,
  ],
  child: MaterialApp(
    debugShowCheckedModeBanner: !sinCintaDeDepuracion,
    theme: temaDesde(Tokens.claro, Brightness.light),
    darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
    themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
    home: hijo,
    builder: (context, child) => MediaQuery(
      data: MediaQuery.of(
        context,
      ).copyWith(disableAnimations: movimientoReducido),
      child: child!,
    ),
  ),
);

/// Deja que el adaptador simulado responda (usa temporizadores) y que Riverpod entregue
/// el estado: un `pumpAndSettle` solo avanza el reloj mientras haya cuadros programados,
/// y una respuesta de error llega por un temporizador sin cuadro.
Future<void> asentar(WidgetTester tester) async {
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 250));
  await tester.pumpAndSettle();
  await precargarImagenesDeMarca(tester);
}

/// El logo y el isotipo de Aporteo son imágenes del paquete de diseño: leer el recurso
/// es E/S real, que el reloj falso del test no avanza. Sin precargarlas, el golden las
/// muestra o no según si otro test del mismo archivo ya las había dejado en la caché.
Future<void> precargarImagenesDeMarca(WidgetTester tester) async {
  final contexto = tester.binding.rootElement;
  if (contexto == null) return;
  await tester.runAsync(() async {
    for (final ruta in const [
      'assets/marca/logo_aporteo.png',
      'assets/marca/isotipo_aporteo.png',
    ]) {
      await precacheImage(
        AssetImage(ruta, package: 'aportaya_diseno'),
        contexto,
      );
    }
  });
  await tester.pump();
}

/// H6.S1: los importes se escriben con el teclado propio (`TecladoNumerico`), no con
/// `enterText`. Toca una tecla por carácter; el punto de miles se ignora.
Future<void> teclearMonto(WidgetTester t, String texto) async {
  for (final c in texto.split('').where((c) => c != '.')) {
    await t.tap(
      find.descendant(of: find.byType(TecladoNumerico), matching: find.text(c)),
    );
    await t.pump();
  }
}

/// Escribe con el teclado abierto en un teléfono angosto, lo cierra y termina: así queda bajada la
/// pantalla en el uso real.
Future<void> conTeclado(
  WidgetTester t,
  Future<void> Function() escribir,
) async {
  t.view.physicalSize = const Size(360, 640);
  t.view.viewInsets = const FakeViewPadding(bottom: 300);
  addTearDown(t.view.resetViewInsets);
  await asentar(t);
  await escribir();
  t.view.resetViewInsets();
  await asentar(t);
}
