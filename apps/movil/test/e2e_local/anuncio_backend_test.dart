import 'dart:io' show Platform;

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/anuncios/dominio/anuncio.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// CU-113 · el estado y el cliente del anuncio de la app contra `publicidad` DE VERDAD, con
/// PostgreSQL y el rol `svc_publicidad`. No dibuja la tarjeta. Los datos sintéticos y los pasos
/// están en la evidencia `h4-anuncio-y-toque.txt` del trabajo 2026-12-25-e8-push-anuncios.
const _nombresDeEntorno = ['E8_BASE_URL', 'E8_ACCESO'];

void main() {
  final entorno = Platform.environment;
  final disponible = _nombresDeEntorno.every(
    (nombre) => entorno[nombre]?.isNotEmpty ?? false,
  );

  test(
    'pide el anuncio de Inicio una vez, cuenta el toque y en Grupos no hay ninguno',
    () async {
      final sesion = Sesion(AlmacenEnMemoria());
      await sesion.abrir(acceso: entorno['E8_ACCESO']!);
      final pedidos = <(String, int?)>[];
      final dio = Dio(BaseOptions(baseUrl: entorno['E8_BASE_URL']!));
      instalarInterceptores(dio, sesion);
      dio.interceptors.add(
        InterceptorsWrapper(
          onResponse: (r, h) {
            pedidos.add((r.requestOptions.path, r.statusCode));
            h.next(r);
          },
          onError: (e, h) {
            pedidos.add((e.requestOptions.path, e.response?.statusCode));
            h.next(e);
          },
        ),
      );
      addTearDown(dio.close);
      final app = ProviderContainer(
        overrides: [
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWith((ref) => sesion),
        ],
      );
      addTearDown(app.dispose);

      final inicio = anuncioProvider(LugarDeAnuncio.inicio);
      app.listen(inicio, (_, _) {});
      await app.read(inicio.notifier).pedir();
      await app.read(inicio.notifier).pedir();
      final anuncio = app.read(inicio);
      expect(anuncio, isNotNull, reason: '$pedidos');
      expect(anuncio!.datos.anunciante, 'Panaderia Sintetica');
      expect(anuncio.datos.socioId, isNotNull);
      expect(pedidos.where((p) => p.$1.endsWith('/vistas')), hasLength(1));

      await app.read(inicio.notifier).tocar();
      expect(pedidos.last.$1, contains(anuncio.datos.impresionId));
      expect(pedidos.last.$2, inInclusiveRange(200, 204));

      final grupos = anuncioProvider(LugarDeAnuncio.grupos);
      app.listen(grupos, (_, _) {});
      await app.read(grupos.notifier).pedir();
      expect(app.read(grupos), isNull);
      expect(pedidos.last.$2, 204);
    },
    skip: disponible ? false : 'requiere el backend de publicidad local',
  );
}
