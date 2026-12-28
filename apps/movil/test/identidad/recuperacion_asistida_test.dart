import 'dart:convert';
import 'dart:io';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/puertos/camara.dart';
import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/camara_identidad.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/recuperacion_asistida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_clave_olvidada.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_frenar_recuperacion.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_recuperacion_asistida.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CU-09 §4b en la app. El servidor y la cámara son dobles: acá se prueba qué pide la pantalla, qué
/// muestra en cada momento y que retoma el pedido al volver.
class _Servidor extends Interceptor {
  final rutas = <String>[];
  final credenciales = <Object?>[];
  final fotos = <String>{};
  String estado = 'FOTOS_PENDIENTES';
  String? desde;
  Object? proxima;
  bool segundoFreno = false;
  Object? perdioAutenticador;

  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    final accion = o.path.split('/').last;
    rutas.add(accion);
    credenciales.add(o.headers['Credencial-De-Recuperacion']);
    final fallo = proxima;
    proxima = null;
    if (fallo is String) {
      return h.reject(
        DioException(
          requestOptions: o,
          type: DioExceptionType.badResponse,
          response: Response(
            requestOptions: o,
            statusCode: 422,
            data: {
              'codigo': fallo,
              'mensaje': 'x',
              'detalle': <String, dynamic>{},
              'trazaId': 'traza-asistida',
            },
          ),
        ),
        true,
      );
    }
    if (fallo != null) {
      return h.reject(
        DioException(requestOptions: o, type: DioExceptionType.connectionError),
        true,
      );
    }
    if (o.data case final FormData f) {
      fotos.add(f.fields.firstWhere((c) => c.key == 'cara').value);
    }
    if (accion == 'recuperacion-asistida') {
      final cuerpo = o.data is String ? jsonDecode(o.data as String) : o.data;
      perdioAutenticador = (cuerpo as Map)['perdioAutenticador'];
    }
    if (accion == 'envio') estado = 'EN_REVISION';
    final cuerpo = switch (accion) {
      'recuperacion-asistida' => {
        'mensaje': 'x',
        'vigenciaSegundos': 900,
        'esperaParaReenviarSegundos': 120,
      },
      'correo' => {'credencial': 'c' * 64},
      'codigo' => {
        'pedidoId': '0b9f0c52-7d0e-4c58-9a51-3a1f4a7d9e99',
        'vigenciaSegundos': 900,
        'esperaParaReenviarSegundos': 120,
      },
      'confirmacion' => {
        'sesionesCerradas': 1,
        'retirosDesde': '2026-12-27T14:30:00Z',
      },
      'en-espera' => {'habilitadaDesde': desde},
      'freno' => {
        'frenadas': 1,
        'pasoAlEquipo': segundoFreno,
        if (segundoFreno) 'resuelvenAntesDe': '2027-01-01T14:30:00Z',
      },
      _ => {
        'estado': estado,
        'fotos': fotos.toList(),
        'habilitadaDesde': desde,
      },
    };
    h.resolve(Response(requestOptions: o, statusCode: 200, data: cuerpo), true);
  }
}

class _Camara implements Camara {
  _Camara(this.ruta);
  String? ruta;
  @override
  Future<String?> capturar({required bool esDocumento}) async => ruta;
  @override
  Future<String?> elegirDeLasFotos() async => ruta;
}

void main() {
  late _Servidor servidor;
  late AlmacenEnMemoria almacen;
  late _Camara camara;
  late Directory carpeta;

  setUp(() {
    servidor = _Servidor();
    almacen = AlmacenEnMemoria();
    carpeta = Directory.systemTemp.createTempSync('asistida');
    final foto = File('${carpeta.path}/f.jpg')..writeAsBytesSync([1, 2, 3]);
    camara = _Camara(foto.path);
  });
  tearDown(() => carpeta.deleteSync(recursive: true));

  Future<void> montar(
    WidgetTester tester, {
    String inicial = rutaDeRecuperarConAyuda,
  }) async {
    final (:dio, adaptador: _) = dioSimulado();
    dio.interceptors.insert(0, servidor);
    tester.view.physicalSize = const Size(360, 740);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final rutas = GoRouter(
      initialLocation: inicial,
      routes: [
        GoRoute(
          path: '/ingreso',
          builder: (_, _) => const Scaffold(body: Text('ingreso')),
        ),
        GoRoute(
          path: '/identidad/contrasena',
          builder: (_, _) => const Scaffold(body: Text('contrasena')),
        ),
        GoRoute(
          path: rutaDeRecuperarConAyuda,
          builder: (_, _) => const PantallaDeRecuperacionAsistida(),
        ),
        GoRoute(
          path: rutaDeFrenarRecuperacion,
          builder: (_, _) => const PantallaDeFrenarRecuperacion(),
        ),
        GoRoute(
          path: rutaDeClaveOlvidada,
          builder: (_, s) =>
              PantallaDeClaveOlvidada(codigo: s.extra as CodigoDeAsistida?),
        ),
      ],
    );
    await tester.pumpWidget(
      ProviderScope(
        key: UniqueKey(),
        retry: (r, e) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(almacen),
          camaraProvider.overrideWithValue(camara),
          dioProvider.overrideWithValue(dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: rutas,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tocar(WidgetTester tester, Finder f) async {
    await tester.ensureVisible(f);
    // La foto se lee de disco de verdad: fuera del reloj simulado.
    await tester.runAsync(() async {
      await tester.tap(f);
      await Future<void>.delayed(const Duration(milliseconds: 60));
    });
    await tester.pumpAndSettle();
  }

  Boton boton(WidgetTester tester, String texto) =>
      tester.widget<Boton>(find.widgetWithText(Boton, texto));

  Future<void> guardar() => almacen.guardar(
    'recuperacion-asistida',
    jsonEncode({'id': 'pedido-1', 'credencial': 'c' * 64}),
  );

  testWidgets('feliz: datos, código del correo, tres fotos y a revisión', (
    tester,
  ) async {
    await montar(tester);
    expect(boton(tester, 'Mandarme el código').onPressed, isNull);
    await tester.enterText(find.byType(TextField).at(0), '60000001');
    await tester.enterText(find.byType(TextField).at(1), 'ana@ejemplo.test');
    await tester.pump();
    await tocar(tester, find.text('También perdí mi aplicación de códigos'));
    await tocar(tester, find.text('Mandarme el código'));
    expect(servidor.perdioAutenticador, isTrue);
    expect(find.textContaining('ana@ejemplo.test'), findsOneWidget);

    await tester.enterText(find.byType(TextField), '01234567');
    await tester.pump();
    await tocar(tester, find.text('Confirmar mi correo'));
    expect(boton(tester, 'Mandar a revisión').onPressed, isNull);
    for (final f in FotoDeRecuperacion.values) {
      await tocar(tester, find.byKey(Key('tomar-${f.name}')));
    }
    expect(servidor.fotos, {'ANVERSO', 'REVERSO', 'SELFIE'});
    expect(find.text('Recibida'), findsNWidgets(3));
    await tocar(tester, find.text('Mandar a revisión'));
    expect(find.text('Estamos revisando tu pedido'), findsOneWidget);
    expect(servidor.credenciales.last, 'c' * 64);
  });

  testWidgets('feliz: aprobado y con la espera cumplida, elige la clave', (
    tester,
  ) async {
    await guardar();
    servidor.estado = 'LISTA';
    await montar(tester);
    expect(find.text('Ya podés volver a tu cuenta'), findsOneWidget);
    await tocar(tester, find.text('Elegir mi contraseña nueva'));
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(0), '01234567');
    await tester.enterText(campos.at(1), 'Turno4821Meta');
    await tester.enterText(campos.at(2), 'Turno4821Meta');
    await tester.pump();
    await tocar(tester, find.text('Cambiar mi contraseña'));
    expect(find.text('Tu contraseña cambió'), findsOneWidget);
  });

  testWidgets('límite: al volver retoma el pedido y dice desde cuándo', (
    tester,
  ) async {
    await guardar();
    servidor
      ..estado = 'EN_ESPERA'
      ..desde = '2026-12-26T14:30:00Z';
    await montar(tester);
    expect(find.text('Tu pedido está aprobado'), findsOneWidget);
    expect(find.textContaining('26 dic 2026, 10:30'), findsOneWidget);
    expect(servidor.rutas, ['pedido-1']);
  });

  testWidgets('peor caso: una foto no sube; las otras quedan y se reintenta', (
    tester,
  ) async {
    await guardar();
    await montar(tester);
    await tocar(tester, find.byKey(const Key('tomar-anverso')));
    servidor.proxima = Object();
    await tocar(tester, find.byKey(const Key('tomar-reverso')));
    expect(find.text('Recibida'), findsOneWidget);
    expect(boton(tester, 'Mandar a revisión').onPressed, isNull);
    await tocar(tester, find.byKey(const Key('tomar-reverso')));
    expect(find.text('Recibida'), findsNWidgets(2));
  });

  testWidgets('peor caso: el pedido ya no sirve; se dice y se empieza otro', (
    tester,
  ) async {
    await guardar();
    servidor.proxima = 'AP-CU09-15';
    await montar(tester);
    expect(find.textContaining('Ese pedido ya no sirve'), findsOneWidget);
    expect(await almacen.leer('recuperacion-asistida'), isNull);
    await tocar(tester, find.text('Ver si hay novedades'));
    expect(find.text('Te ayudamos a volver'), findsOneWidget);
  });

  testWidgets('cancelar la cámara no manda nada', (tester) async {
    await guardar();
    camara.ruta = null;
    await montar(tester);
    await tocar(tester, find.byKey(const Key('tomar-selfie')));
    expect(servidor.rutas, ['pedido-1']);
  });

  testWidgets('la dueña frena una recuperación que no pidió', (tester) async {
    servidor.desde = '2026-12-26T14:30:00Z';
    await montar(tester, inicial: rutaDeFrenarRecuperacion);
    expect(find.text('¿Fuiste vos?'), findsOneWidget);
    expect(find.textContaining('26 dic 2026, 10:30'), findsOneWidget);
    servidor.proxima = Object();
    await tocar(tester, find.text('No fui yo: frenarla'));
    expect(find.text('Listo, la frenamos'), findsNothing);
    await tocar(tester, find.text('No fui yo: frenarla'));
    expect(find.text('Listo, la frenamos'), findsOneWidget);
    await tocar(tester, find.text('Cambiar mi contraseña'));
    expect(find.text('contrasena'), findsOneWidget);
  });

  testWidgets(
    'límite: el segundo freno no dice que la canceló, dice quién lo resuelve',
    (tester) async {
      servidor
        ..desde = '2026-12-26T14:30:00Z'
        ..segundoFreno = true;
      await montar(tester, inicial: rutaDeFrenarRecuperacion);
      await tocar(tester, find.text('No fui yo: frenarla'));
      expect(find.text('Lo va a resolver el equipo'), findsOneWidget);
      expect(find.textContaining('hasta el'), findsOneWidget);
      expect(find.textContaining('pagar tu cuota'), findsOneWidget);
      expect(find.text('Listo, la frenamos'), findsNothing);
    },
  );

  testWidgets('límite: a quien pidió le dice que lo van a ver en vivo', (
    tester,
  ) async {
    await guardar();
    servidor.estado = 'EN_VIVO';
    await montar(tester);
    expect(find.text('Tenemos que verte'), findsOneWidget);
    expect(
      find.textContaining('Falta que te vean dos personas'),
      findsOneWidget,
    );
    expect(find.text('Ver si hay novedades'), findsOneWidget);
  });

  testWidgets('sin nada en espera lo dice; si falla, se puede reintentar', (
    tester,
  ) async {
    servidor.proxima = Object();
    await montar(tester, inicial: rutaDeFrenarRecuperacion);
    await tocar(tester, find.text('Probar de nuevo'));
    expect(find.text('Tu cuenta está tranquila'), findsOneWidget);
  });
}
