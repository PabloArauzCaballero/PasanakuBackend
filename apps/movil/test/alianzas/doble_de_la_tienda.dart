import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/alianzas/rutas.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// DOBLE DECLARADO del contrato publicidad 1.3.0, más lo que suma 3.0.0 (E3, rama
/// `claude/e3-marketplace-servidor-20261225`: sucursales, cercanía, fotos, guardados y código de
/// entrega) (regla 65): L1 y L2 implementan el backend
/// en paralelo y TEST todavía responde 501 a lo nuevo. Estas respuestas tienen la forma exacta
/// de los esquemas de `publicidad.yaml` 1.3.0 (PaginaDeCatalogo, ListaDeCategorias,
/// PerfilPublicoDeSocio, PaginaDeMisCompras, ResenaPublica, SalidaSugerencia). Comercios,
/// productos, precios y personas son SINTÉTICOS. Nada de esto se declara verificado contra
/// TEST: eso queda para cuando L1 y L2 estén desplegados.
const socioA = 'c47a0000-0000-4000-8000-0000000000a1';
const socioB = 'c47a0000-0000-4000-8000-0000000000a2';

String idDe(int n) =>
    'c47a0000-0000-4000-8000-${n.toRadixString(16).padLeft(12, '0')}';

Map<String, dynamic> publicacion(
  int n, {
  String titulo = 'Café de altura sintético',
  String monto = '85.00',
  String socio = socioA,
  String? promedio = '4.3',
  int resenas = 12,
  String? categoria = 'ALMACEN',
  String? imagenUrl,
  List<String>? fotos,
  bool? guardada,
  Map<String, dynamic>? cercania,
}) => {
  'publicacionId': idDe(n),
  'aliado': {
    'socioId': socio,
    'nombre': socio == socioA
        ? 'Comercio sintético Uno'
        : 'Comercio sintético Dos',
    'logoUrl': null,
  },
  'titulo': titulo,
  'descripcion': 'Producto sintético de demostración.',
  'imagenUrl': imagenUrl,
  'guardada': ?guardada,
  'cercania': ?cercania,
  if (fotos != null)
    'fotos': [
      for (final f in fotos) {'url': f, 'textoAlternativo': null},
    ],
  'precio': {'monto': monto, 'moneda': 'BOB'},
  'entregaEstimadaDias': 2,
  'publicadaDesde': '2026-12-03T12:00:00Z',
  'vigenteHasta': null,
  'categoria': categoria == null
      ? null
      : {'codigo': categoria, 'nombre': 'Almacén y abarrotes'},
  'calificacion': {'promedio': promedio, 'cantidad': resenas},
};

Map<String, dynamic> pagina(
  List<Map<String, dynamic>> items, {
  String? cursor,
}) => {
  'items': items,
  'proximoFecha': null,
  'proximoId': null,
  'proximoCursor': cursor,
};

/// Las categorías de la semilla PROPUESTA (A1), en desorden a propósito: la app ordena.
Map<String, dynamic> categorias() => {
  'items': [
    {
      'codigo': 'TECNOLOGIA',
      'nombre': 'Tecnología',
      'orden': 20,
      'iconoClave': 'tecnologia',
    },
    {
      'codigo': 'ALMACEN',
      'nombre': 'Almacén y abarrotes',
      'orden': 10,
      'iconoClave': 'almacen',
    },
    {'codigo': 'HOGAR', 'nombre': 'Hogar', 'orden': 30, 'iconoClave': 'hogar'},
  ],
};

Map<String, dynamic> perfil({
  String socio = socioA,
  String? promedio = '4.0',
  int cantidad = 5,
  String? entrega = '2.5',
}) => {
  'socioId': socio,
  'nombre': 'Comercio sintético Uno',
  'logoUrl': null,
  'descripcion': 'Comercio de demostración con datos sintéticos.',
  'categoriaPrincipal': {'codigo': 'ALMACEN', 'nombre': 'Almacén y abarrotes'},
  'calificacion': {
    'promedio': promedio,
    'cantidad': cantidad,
    'distribucion': cantidad == 0
        ? {'1': 0, '2': 0, '3': 0, '4': 0, '5': 0}
        : {'1': 0, '2': 0, '3': 1, '4': 3, '5': 1},
  },
  'ventasConfirmadas': 7,
  'entregaPromedioDias': entrega,
  'publicacionesActivas': 2,
};

Map<String, dynamic> miCompra(
  int n, {
  String estado = 'PAGADA',
  bool puedeCalificar = true,
  String? resenaId,
  String socio = socioA,
  String? imagenUrl,
  bool? puedeRetirar,
  String? venceEn,
  String? entregadaEn,
  Map<String, dynamic>? sucursal,
  Map<String, dynamic>? reclamo,
}) => {
  'compraId': idDe(0x900 + n),
  'publicacionId': idDe(n),
  'socio': {
    'socioId': socio,
    'nombre': 'Comercio sintético Uno',
    'logoUrl': null,
  },
  'titulo': 'Compra sintética $n',
  'imagenUrl': imagenUrl,
  'puedeRetirar': ?puedeRetirar,
  'venceEn': ?venceEn,
  'entregadaEn': ?entregadaEn,
  'sucursal': ?sucursal,
  'reclamo': ?reclamo,
  'monto': {'monto': '120.50', 'moneda': 'BOB'},
  'estado': estado,
  'creadaEn': '2026-12-01T15:00:00Z',
  'puedeCalificar': puedeCalificar,
  'resenaId': resenaId,
};

/// `reclamo` de `MiCompra`: la forma acordada con E3 el 2026-12-25, todavía SIN contrato publicado.
Map<String, dynamic> reclamo({
  String estado = 'ABIERTO',
  String? resultado,
  String? miRespuestaEn,
}) => {
  'reclamoId': idDe(0xe01),
  'abiertoEn': '2026-12-02T15:00:00Z',
  'venceEn': '2026-12-07T15:00:00Z',
  'estado': estado,
  'resultado': resultado,
  'miRespuestaEn': miRespuestaEn,
};

/// `Sucursal` de publicidad 3.0.0 (E3). Direcciones y puntos SINTÉTICOS: ningún negocio está ahí.
Map<String, dynamic> sucursal(
  int n, {
  String nombre = 'Sucursal Centro',
  String latitud = '-16.495510',
  String longitud = '-68.133620',
  List<Map<String, dynamic>>? horario,
}) => {
  'sucursalId': idDe(0xa00 + n),
  'nombre': nombre,
  'direccion': 'Calle Sintética $n',
  'ciudad': 'La Paz',
  'referencia': 'Frente a la plaza de ejemplo',
  'latitud': latitud,
  'longitud': longitud,
  'horario':
      horario ??
      [
        for (var dia = 1; dia <= 5; dia++)
          {'dia': dia, 'abre': '09:00', 'cierra': '18:30'},
        {'dia': 6, 'abre': '09:00', 'cierra': '13:00'},
      ],
  'estado': 'ACTIVA',
};

/// `CercaniaDeLaOferta` de publicidad 3.0.0.
Map<String, dynamic> cercania(int km, {int sucursalN = 1}) => {
  'sucursalId': idDe(0xa00 + sucursalN),
  'nombre': 'Sucursal Centro',
  'ciudad': 'La Paz',
  'distanciaKm': km,
};

/// `CodigoDeEntrega` de publicidad 3.0.0: ocho dígitos inventados.
Map<String, dynamic> codigoDeEntrega({
  required DateTime vence,
  String codigo = '48201937',
}) => {
  'compraId': idDe(0x901),
  'codigo': codigo,
  'contenidoQr': 'APORTAYA:ENTREGA:1:${idDe(0x901)}:$codigo',
  'venceEn': vence.toUtc().toIso8601String(),
  'intentos': 5,
};

Map<String, dynamic> resenaPublica({bool filtrado = false}) => {
  'resenaId': idDe(0x700),
  'publicacionId': idDe(1),
  'socioId': socioA,
  'autor': 'Persona S.',
  'estrellasProducto': 4,
  'estrellasSocio': 5,
  'texto': filtrado ? 'Llegó bien, llamen al ***' : 'Llegó bien',
  'textoFiltrado': filtrado,
  'estado': 'PUBLICADA',
  'respuestaSocio': null,
  'respondidaEn': null,
  'creadaEn': '2026-12-05T12:00:00Z',
};

Map<String, dynamic> rechazo(String codigo) => {
  'codigo': codigo,
  'mensaje': 'texto crudo del backend que la app no muestra',
  'trazaId': 'traza-sintetica',
};

/// Un Dio simulado que además anota cada pedido (para mirar la consulta enviada).
({Dio dio, DioAdapter adaptador, List<RequestOptions> pedidos})
dobleDeLaTienda() {
  final (:dio, :adaptador) = dioSimulado();
  final pedidos = <RequestOptions>[];
  dio.interceptors.insert(
    0,
    InterceptorsWrapper(
      onRequest: (o, h) {
        pedidos.add(o);
        h.next(o);
      },
    ),
  );
  return (dio: dio, adaptador: adaptador, pedidos: pedidos);
}

/// Responde [ruta] según el pedido (el cursor, el cuerpo, cuántas veces va). La lista pide la
/// página siguiente sola, así que la respuesta depende de qué se pidió y no de cuándo. Los
/// estados ≥ 400 pasan por los traductores de errores reales de la app.
void responderSegun(
  Dio dio,
  String ruta,
  (int estado, Object? cuerpo) Function(RequestOptions o) responder, {
  String metodo = 'GET',
}) => dio.interceptors.insert(
  0,
  InterceptorsWrapper(
    onRequest: (o, h) {
      if (o.path != ruta || o.method != metodo) return h.next(o);
      final (estado, cuerpo) = responder(o);
      final r = Response<Object?>(
        requestOptions: o,
        statusCode: estado,
        data: cuerpo,
      );
      if (estado < 400) {
        return h.resolve(
          Response<Map<String, dynamic>>(
            requestOptions: o,
            statusCode: estado,
            data: cuerpo as Map<String, dynamic>?,
          ),
          true,
        );
      }
      h.reject(
        DioException.badResponse(
          statusCode: estado,
          requestOptions: o,
          response: r,
        ),
        true,
      );
    },
  ),
);

/// Los pedidos al catálogo general, en orden.
List<Map<String, dynamic>> consultasDelCatalogo(List<RequestOptions> pedidos) =>
    [
      for (final p in pedidos)
        if (p.path == '/publicidad/catalogo') p.queryParameters,
    ];

DioException caidaDeRed() => DioException(
  requestOptions: RequestOptions(),
  type: DioExceptionType.connectionError,
);

/// Un `AssetBundle` sin los íconos 3D de las categorías (los agrega el lote L4): las pruebas y
/// los goldens fijan el RESPALDO y no cambian el día que lleguen los íconos.
class SinIconosDeCategoria extends CachingAssetBundle {
  @override
  Future<ByteData> load(String key) {
    if (key.contains('assets/categorias/')) {
      throw FlutterError('Ícono 3D ausente a propósito: $key');
    }
    return rootBundle.load(key);
  }
}

/// Monta las rutas reales de la tienda en un teléfono (412 de ancho, alto de sobra).
Future<GoRouter> montarTienda(
  WidgetTester t,
  Dio dio, {
  String inicial = rutaDeLaTienda,
  Size tamano = const Size(412, 2400),
  Brightness brillo = Brightness.light,
  double letra = 1,
  List<Override> extra = const [],
  AlmacenEnMemoria? almacen,
  Sesion? sesionAbierta,
}) async {
  final sesion = sesionAbierta ?? await sesionActivaDePrueba();
  if (sesionAbierta == null) addTearDown(sesion.dispose);
  t.view.physicalSize = tamano;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  t.platformDispatcher.textScaleFactorTestValue = letra;
  addTearDown(t.platformDispatcher.clearTextScaleFactorTestValue);
  final enrutador = GoRouter(
    initialLocation: inicial,
    routes: [
      ...rutasAlianzas,
      GoRoute(
        path: '/pasanaku/mi-estado',
        builder: (c, s) => const Scaffold(body: Text('mis grupos')),
      ),
      GoRoute(
        path: '/conversaciones',
        builder: (c, s) => const Scaffold(body: Text('destino:bandeja')),
      ),
      GoRoute(
        path: '/conversaciones/:id',
        builder: (c, s) =>
            Scaffold(body: Text('destino:hilo ${s.pathParameters['id']}')),
      ),
    ],
  );
  await t.pumpWidget(
    DefaultAssetBundle(
      bundle: SinIconosDeCategoria(),
      child: ProviderScope(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(
            almacen ?? AlmacenEnMemoria(),
          ),
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWithValue(sesion),
          teselasDelMapaProvider.overrideWithValue(false),
          ...extra,
        ],
        child: MaterialApp.router(
          debugShowCheckedModeBanner: false,
          theme: temaDesde(Tokens.claro, Brightness.light),
          darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
          themeMode: brillo == Brightness.dark
              ? ThemeMode.dark
              : ThemeMode.light,
          routerConfig: enrutador,
        ),
      ),
    ),
  );
  return enrutador;
}
