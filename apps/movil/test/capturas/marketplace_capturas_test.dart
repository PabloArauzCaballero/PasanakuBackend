@Tags(['capturas'])
library;

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/compra_en_duda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/confirmacion_de_compra.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/localizacion.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/alianzas/foto_de_la_oferta.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../alianzas/doble_de_la_tienda.dart';
import '../comun.dart';
import '../comun_retiro.dart';
import '../conversaciones/apoyo/api_falsa.dart';
import '../conversaciones/apoyo/grabadora_falsa.dart';
import '../conversaciones/apoyo/sinteticos.dart';
import '../conversaciones/apoyo/dispositivo_falso.dart';
import 'ayudas_de_captura.dart';

/// E4 · la tienda como marketplace, en 360×800, 412×915, 768×1024 y 1280×800, claro y oscuro, dentro del
/// shell real y con las fuentes reales. Escribe a evidencia/ (gitignored): se miran, no se
/// comparan. Doble declarado de publicidad 3.0.0; datos SINTÉTICOS. Las «fotos» son los íconos
/// 3D del paquete de diseño y el mapa va sin teselas (sin red).
const _salida =
    '../../../../docs/trabajo/2026-12-25-e4-app-marketplace/evidencia/capturas';

const _tamanos = {
  'movil': Size(360, 800),
  'grande': Size(412, 915),
  'tablet': Size(768, 1024),
  'escritorio': Size(1280, 800),
};

const _fotos = [
  ('almacen', 'Café de altura en grano, bolsa de 1 kg', '85.00', 1),
  ('tecnologia', 'Auriculares inalámbricos', '320.00', 3),
  ('hogar', 'Juego de ollas de acero de 7 piezas', '1250.00', 4),
  ('mascotas', 'Alimento para perro adulto 15 kg', '289.90', 6),
  ('deportes', 'Pelota de fútbol n.º 5', '140.00', 8),
  ('moda_calzado', 'Zapatillas urbanas', '399.00', 12),
  ('ferreteria_construccion', 'Taladro percutor 650 W', '560.50', 15),
  ('belleza_cuidado', 'Crema hidratante', '64.00', 2),
];

String _foto(String icono) => '/foto/$icono';

Map<String, dynamic> _oferta(
  int i, {
  bool conZona = false,
  bool ficha = false,
}) {
  final (icono, titulo, monto, km) = _fotos[i % _fotos.length];
  return publicacion(
    i + 1,
    titulo: titulo,
    monto: monto,
    categoria: icono.toUpperCase(),
    imagenUrl: i == 1 || i == 5 ? null : _foto(icono),
    guardada: i == 1,
    cercania: conZona ? cercania(km) : null,
    fotos: ficha
        ? [_foto(icono), _foto('hogar'), _foto('restaurantes_comida')]
        : null,
  );
}

Dio _doble({String escena = ''}) {
  final (:dio, :adaptador) = dioSimulado();
  final procesando = escena == 'compra-PENDIENTE_RETENCION';
  final compra = miCompra(
    1,
    estado: procesando ? 'PENDIENTE_RETENCION' : 'RETENIDA',
    puedeCalificar: false,
    puedeRetirar: !procesando,
    venceEn: '2027-01-01T15:00:00Z',
    imagenUrl: _foto('almacen'),
    sucursal: sucursal(1),
    reclamo: switch (escena) {
      'reclamo' => reclamo(),
      'reclamo-revision' => reclamo(miRespuestaEn: '2026-12-03T15:00:00Z'),
      _ => null,
    },
  );
  void get(
    String ruta,
    Object cuerpo, {
    int estado = 200,
    Map<String, Object>? consulta,
  }) => adaptador.onGet(
    ruta,
    (s) => s.reply(estado, cuerpo),
    queryParameters: consulta,
  );
  get('/publicidad/categorias', {
    'items': [
      for (final (i, (codigo, nombre)) in const [
        ('almacen', 'Almacén y abarrotes'),
        ('tecnologia', 'Tecnología'),
        ('hogar', 'Hogar'),
        ('moda_calzado', 'Moda y calzado'),
        ('mascotas', 'Mascotas'),
        ('deportes', 'Deportes'),
      ].indexed)
        {
          'codigo': codigo.toUpperCase(),
          'nombre': nombre,
          'orden': i,
          'iconoClave': codigo,
        },
    ],
  });
  adaptador.onGet(
    '/publicidad/catalogo',
    (s) => switch (escena) {
      'vacio' => s.reply(200, pagina([])),
      'error' => s.reply(500, rechazo('AP-INT-01')),
      'cargando' => s.reply(200, pagina([]), delay: const Duration(minutes: 1)),
      _ => s.reply(
        200,
        pagina([
          for (var i = 0; i < 8; i++) _oferta(i, conZona: escena == 'zona'),
        ]),
      ),
    },
  );
  get('/publicidad/catalogo/${idDe(1)}', _oferta(0, ficha: true));
  get('/publicidad/socios/$socioA', perfil());
  get(
    '/publicidad/socios/$socioA/catalogo',
    pagina([for (var i = 0; i < 4; i++) _oferta(i)]),
  );
  adaptador.onGet(
    '/publicidad/socios/$socioA/sucursales',
    (s) => escena == 'sin-sucursales'
        ? s.reply(500, rechazo('AP-INT-01'))
        : s.reply(200, {
            'items': [
              sucursal(1),
              if (!escena.startsWith('compra-'))
                sucursal(2, nombre: 'Sucursal Sur', latitud: '-16.541000'),
            ],
          }),
  );
  get(
    '/billetera/cuentas/propia',
    {'cuentaId': idDe(0xc01), 'moneda': 'BOB', 'estado': 'ACTIVA'},
    consulta: {'moneda': 'BOB'},
  );
  adaptador
    ..onPost(
      '/billetera/compras/destino',
      (s) => s.reply(200, {'destinoDeConfirmacion': 'destino-sintetico'}),
      data: Matchers.any,
    )
    ..onPost(
      '/publicidad/compras',
      (s) => s.reply(201, {
        'compraId': idDe(0x901),
        'publicacionId': idDe(1),
        'estado': escena.replaceFirst('compra-', ''),
        'monto': {'monto': '85.00', 'moneda': 'BOB'},
        'venceEn': null,
      }),
      data: Matchers.any,
    );
  get('/publicidad/guardados', {
    'items': [
      for (var i = 0; i < 3; i++)
        {
          'publicacion': _oferta(i),
          'disponible': i != 2,
          'guardadoEn': '2026-12-20T12:00:00Z',
        },
    ],
  });
  get('/publicidad/compras/mias', {
    'items': [
      compra,
      miCompra(2, estado: 'PAGADA', imagenUrl: _foto('tecnologia')),
      miCompra(3, estado: 'LIBERADA', puedeCalificar: false),
    ],
    'proximoCursor': null,
  });
  adaptador.onPost(
    '/publicidad/compras/${idDe(0x901)}/codigo-de-entrega',
    (s) => s.reply(
      201,
      codigoDeEntrega(
        vence: DateTime.now().add(const Duration(minutes: 9, seconds: 41)),
      ),
    ),
    data: Matchers.any,
  );
  conSegundoFactor(adaptador);
  return dio;
}

ImageProvider _imagen(String url) => AssetImage(
  'assets/categorias/${url.split('/').last}.webp',
  package: 'aportaya_diseno',
);

Future<void> _montar(
  WidgetTester t,
  String ruta,
  Size tamano,
  Brightness brillo, {
  String escena = '',
  double letra = 1,
}) async {
  t.view.physicalSize = tamano;
  t.view.devicePixelRatio = 1;
  t.platformDispatcher.textScaleFactorTestValue = letra;
  addTearDown(t.view.reset);
  addTearDown(t.platformDispatcher.clearAllTestValues);
  final sesion = await sesionActivaDePrueba();
  final enDuda = ComprasEnDuda(
    AlmacenEnMemoria(),
    () async => 'persona-sintetica',
    DateTime.now,
  );
  if (escena == 'compra-EN_DUDA') {
    await enDuda.guardar(idDe(1), (clave: idDe(0xf01), contenido: 'otro|'));
  }
  final api = ApiFalsa()
    ..conversacion = conversacionCon(nombre: 'Comercio sintético Uno');
  final enrutador = crearEnrutador(inicial: ruta, sesion: sesion);
  addTearDown(enrutador.dispose);
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(_doble(escena: escena)),
        comprasEnDudaProvider.overrideWithValue(enDuda),
        if (escena != 'confirmar')
          confirmacionDeCompraProvider.overrideWithValue(
            (_, _, _) async => 'evidencia-sintetica',
          ),
        sesionProvider.overrideWithValue(sesion),
        apiDeConversacionesProvider.overrideWithValue(api),
        grabadoraDeAudioProvider.overrideWithValue(GrabadoraFalsa()),
        marcosEnVivoProvider.overrideWithValue(const Stream.empty()),
        imagenDeLaTiendaProvider.overrideWithValue(_imagen),
        teselasDelMapaProvider.overrideWithValue(false),
        ubicacionDelDispositivoProvider.overrideWithValue(UbicacionFalsa()),
      ],
      child: MaterialApp.router(
        debugShowCheckedModeBanner: false,
        theme: temaDesde(Tokens.claro, Brightness.light),
        darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
        themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
        supportedLocales: idiomasDeLaApp,
        localizationsDelegates: delegadosDeIdioma,
        routerConfig: enrutador,
      ),
    ),
  );
  await _asentar(t);
}

/// Deja llegar los datos y las imágenes de los assets (que se decodifican fuera del reloj falso).
Future<void> _asentar(WidgetTester t) async {
  for (var i = 0; i < 4; i++) {
    await t.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 60)),
    );
    await t.pump(const Duration(milliseconds: 400));
  }
}

typedef _Paso = Future<void> Function(WidgetTester t);

Future<void> _bajar(WidgetTester t, double cuanto) async {
  await t.drag(find.byType(Scrollable).last, Offset(0, -cuanto));
  await _asentar(t);
}

void main() {
  setUpAll(cargarFuentesReales);

  Future<void> tocar(WidgetTester t, String llave) async {
    // Al medio: arriba quedaría debajo de la cabecera fija.
    await Scrollable.ensureVisible(
      t.element(find.byKey(ValueKey(llave))),
      alignment: 0.5,
    );
    await _asentar(t);
    await t.tap(find.byKey(ValueKey(llave)));
    await _asentar(t);
  }

  final escenas = <(String, String, String, _Paso?)>[
    ('tienda', '/alianzas/tienda', '', null),
    ('tienda-vacia', '/alianzas/tienda', 'vacio', null),
    ('tienda-error', '/alianzas/tienda', 'error', null),
    ('tienda-cargando', '/alianzas/tienda', 'cargando', null),
    (
      'tienda-zona',
      '/alianzas/tienda',
      'zona',
      (t) async {
        await tocar(t, 'tienda-ubicacion');
        await tocar(t, 'ubicacion-gps');
        await t.ensureVisible(find.text('Ver resultados'));
        await _asentar(t);
        await t.tap(find.text('Ver resultados'));
        await _asentar(t);
      },
    ),
    (
      'ubicacion',
      '/alianzas/tienda',
      '',
      (t) async {
        await tocar(t, 'tienda-ubicacion');
        await tocar(t, 'ubicacion-gps');
      },
    ),
    ('ficha', '/alianzas/tienda/${idDe(1)}', '', null),
    ('ficha-abajo', '/alianzas/tienda/${idDe(1)}', '', (t) => _bajar(t, 1400)),
    ('ficha-medio', '/alianzas/tienda/${idDe(1)}', '', (t) => _bajar(t, 420)),
    (
      'compra',
      '/alianzas/tienda/${idDe(1)}',
      '',
      (t) => tocar(t, 'tienda-comprar'),
    ),
    (
      'compra-confirmar',
      '/alianzas/tienda/${idDe(1)}',
      'confirmar',
      (t) async {
        await tocar(t, 'tienda-comprar');
        await t.ensureVisible(find.text('Sucursal Sur').last);
        await _asentar(t);
        await t.tap(find.text('Sucursal Sur').last);
        await _asentar(t);
        await t.ensureVisible(find.textContaining('Comprar por'));
        await _asentar(t);
        await t.tap(find.textContaining('Comprar por'));
        await _asentar(t);
      },
    ),
    for (final (nombre, escena) in [
      ('compra-procesando', 'compra-PENDIENTE_RETENCION'),
      ('compra-en-duda', 'compra-EN_DUDA'),
      ('compra-rechazada', 'compra-RECHAZADA'),
      ('compra-ya-cerrada', 'compra-LIBERADA'),
      ('compra-sin-sucursales', 'sin-sucursales'),
    ])
      (
        nombre,
        '/alianzas/tienda/${idDe(1)}',
        escena,
        (t) async {
          await tocar(t, 'tienda-comprar');
          await t.ensureVisible(find.textContaining('Comprar por'));
          await _asentar(t);
          await t.tap(find.textContaining('Comprar por'));
          await _asentar(t);
        },
      ),
    (
      'chat',
      '/alianzas/tienda/${idDe(1)}',
      '',
      (t) => tocar(t, 'ficha-mensaje'),
    ),
    ('socio', '/alianzas/tienda/socios/$socioA', '', null),
    (
      'socio-retiro',
      '/alianzas/tienda/socios/$socioA',
      '',
      (t) async {
        await _bajar(t, 500);
        await _asentar(t);
        await t.tap(find.text('Retiro'));
        await _asentar(t);
        await _bajar(t, 200);
      },
    ),
    ('guardados', '/alianzas/tienda/guardados', '', null),
    ('mis-compras', '/alianzas/tienda/mis-compras', '', null),
    ('mi-compra', '/alianzas/tienda/mis-compras/${idDe(0x901)}', '', null),
    ('reclamo', '/alianzas/tienda/mis-compras/${idDe(0x901)}', 'reclamo', null),
    (
      'reclamo-revision',
      '/alianzas/tienda/mis-compras/${idDe(0x901)}',
      'reclamo-revision',
      null,
    ),
    (
      'reclamo-hoja',
      '/alianzas/tienda/mis-compras/${idDe(0x901)}',
      'reclamo',
      (t) => tocar(t, 'reclamo-responder'),
    ),
    (
      'codigo',
      '/alianzas/tienda/mis-compras/${idDe(0x901)}',
      '',
      (t) => tocar(t, 'compra-codigo'),
    ),
    (
      'cancelar',
      '/alianzas/tienda/mis-compras/${idDe(0x901)}',
      '',
      (t) => tocar(t, 'compra-cancelar'),
    ),
  ];

  for (final (nombre, ruta, escena, paso) in escenas) {
    for (final MapEntry(key: equipo, value: tamano) in _tamanos.entries) {
      for (final (tema, brillo) in [
        ('claro', Brightness.light),
        ('oscuro', Brightness.dark),
      ]) {
        final archivo = '${nombre}__${equipo}__$tema';
        testWidgets(archivo, (t) async {
          await _montar(t, ruta, tamano, brillo, escena: escena);
          await paso?.call(t);
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
          await t.pumpWidget(const SizedBox());
          await t.pump(const Duration(minutes: 1));
        });
      }
    }
    // Reflujo (WCAG 1.4.10): 320 px con la letra al doble.
    testWidgets('${nombre}__320x2', (t) async {
      await _montar(
        t,
        ruta,
        const Size(320, 800),
        Brightness.light,
        escena: escena,
        letra: 2,
      );
      await paso?.call(t);
      await fotoDeCaptura(t, '$_salida/${nombre}__320x2.png', nombre);
      await t.pumpWidget(const SizedBox());
      await t.pump(const Duration(minutes: 1));
    });
  }
}
