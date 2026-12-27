import 'dart:convert';

import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:go_router/go_router.dart';

import '../alianzas/doble_de_la_tienda.dart' show rechazo, responderSegun;
import '../comun.dart';

/// DOBLE declarado (regla 65) de `GET /identidad/medidas-cuenta/mia`, acordado con E17 y todavía sin
/// publicar, y de las rutas que E1 abre a una cuenta suspendida. Datos SINTÉTICOS.
const idDeLaMedida = 'e4000000-0000-4000-8000-000000000134';
const participanteDePrueba = 'e4000000-0000-4000-8000-0000000000b1';
const cuotaDePrueba = 'e4000000-0000-4000-8000-0000000000c1';

String tokenDePrueba({bool limitado = true}) {
  final carga = base64Url.encode(
    utf8.encode(
      jsonEncode({
        'sub': 'u-1',
        'permisos': ['BILLETERA_VER'],
        if (limitado) 'alcance': 'RESTRINGIDO',
      }),
    ),
  );
  return 'x.$carga.x';
}

Future<Sesion> sesionLimitada({bool limitado = true}) async {
  final sesion = Sesion(
    AlmacenEnMemoria(),
    () => DateTime.utc(2026, 10, 11, 12),
  );
  await sesion.abrir(
    acceso: tokenDePrueba(limitado: limitado),
    refresco: 'refresco-sintetico',
  );
  return sesion;
}

Map<String, dynamic> medida({
  String causal = 'CUENTA_COMPROMETIDA',
  String estado = 'EN_DESCARGO',
  Map<String, dynamic> mas = const {'descargoHasta': '2027-01-05T03:59:59Z'},
}) => {
  'hayMedida': true,
  'expedienteId': idDeLaMedida,
  'causal': causal,
  'medida': 'SUSPENSION_TEMPORAL',
  'cautelar': true,
  'estado': estado,
  ...mas,
};

/// Lo que responde el servidor. [pagar] en falso: la ruta está cerrada para esta sesión.
Dio servidorDeLaCuenta({
  (int, Object?) Function()? mia,
  bool pagar = true,
  bool conCuota = true,
  bool enProceso = false,
  (int, Object?) Function()? soporte,
  (int, Object?) Function(RequestOptions)? alEscribir,
}) {
  final dio = dioSimulado().dio;
  responderSegun(
    dio,
    '/identidad/medidas-cuenta/mia',
    (_) => mia?.call() ?? (200, medida()),
  );
  dio.interceptors.insert(
    0,
    InterceptorsWrapper(
      onRequest: (o, h) {
        if (o.path != '/grupos/participaciones' || !pagar) return h.next(o);
        h.resolve(
          Response<List<dynamic>>(
            requestOptions: o,
            statusCode: 200,
            data: [
              {
                'grupoId': 'e4000000-0000-4000-8000-0000000000a1',
                'participanteId': participanteDePrueba,
                'estado': 'ACTIVO',
                'nombreDelGrupo': 'Grupo de prueba',
              },
            ],
          ),
        );
      },
    ),
  );
  if (!pagar) {
    responderSegun(
      dio,
      '/grupos/participaciones',
      (_) => (403, rechazo('AP-SEG-02')),
    );
  }
  responderSegun(
    dio,
    '/aportes/participantes/$participanteDePrueba/obligaciones-abiertas',
    (_) => (
      200,
      {
        'items': [
          if (conCuota)
            {
              'obligacionId': cuotaDePrueba,
              'grupoId': 'e4000000-0000-4000-8000-0000000000a1',
              'periodoId': 'e4000000-0000-4000-8000-0000000000d1',
              'tipo': 'APORTE_PERIODICO',
              'pendiente': {'monto': '500.00', 'moneda': 'BOB'},
              'estado': 'PENDIENTE',
              'vence': '2026-12-30',
              'pagoEnProceso': enProceso,
            },
        ],
      },
    ),
  );
  // El interruptor del servidor nace apagado: 403 AP-SEG-02.
  responderSegun(
    dio,
    '/conversaciones/soporte/tickets',
    (_) => soporte?.call() ?? (403, rechazo('AP-SEG-02')),
  );
  responderSegun(
    dio,
    '/aportes/obligaciones/$cuotaDePrueba',
    (_) => (
      200,
      {
        'obligacionId': cuotaDePrueba,
        'grupoId': 'e4000000-0000-4000-8000-0000000000a1',
        'periodoId': 'e4000000-0000-4000-8000-0000000000d1',
        'tipo': 'APORTE_PERIODICO',
        'pendiente': {'monto': '500.00', 'moneda': 'BOB'},
        'estado': 'PENDIENTE',
        'vence': '2026-12-30',
        'pagoEnProceso': enProceso,
      },
    ),
  );
  for (final escrito in ['descargo', 'apelacion']) {
    responderSegun(
      dio,
      '/identidad/medidas-cuenta/$idDeLaMedida/$escrito',
      metodo: 'POST',
      (o) => alEscribir?.call(o) ?? (200, <String, dynamic>{}),
    );
  }
  return dio;
}

GoRouter enrutadorDeLaApp(Sesion sesion, String inicial) =>
    crearEnrutador(inicial: inicial, sesion: sesion);
