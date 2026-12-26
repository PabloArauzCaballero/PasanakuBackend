import 'dart:io' show Platform;

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// CU-184 · el estado y el cliente de la bandeja de la app contra `notificaciones` DE VERDAD, con
/// PostgreSQL y el rol `svc_notificaciones`. No dibuja la pantalla. Los datos sintéticos y los
/// pasos para levantarlo están en la evidencia `h4-bandeja.txt` del trabajo
/// 2026-12-25-e8-push-anuncios.
const _nombresDeEntorno = ['E8_BASE_URL', 'E8_ACCESO', 'E8_ACCESO_DE_OTRA'];

void main() {
  final entorno = Platform.environment;
  final disponible = _nombresDeEntorno.every(
    (nombre) => entorno[nombre]?.isNotEmpty ?? false,
  );

  Future<ProviderContainer> entrar(String acceso) async {
    final sesion = Sesion(AlmacenEnMemoria());
    await sesion.abrir(acceso: acceso);
    final dio = Dio(BaseOptions(baseUrl: entorno['E8_BASE_URL']!));
    instalarInterceptores(dio, sesion);
    final contenedor = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWith((ref) => sesion),
      ],
    );
    addTearDown(contenedor.dispose);
    addTearDown(dio.close);
    return contenedor;
  }

  final cuenta = bandejaProvider(GrupoDeAvisos.cuenta);
  final publicidad = bandejaProvider(GrupoDeAvisos.publicidad);

  test(
    'la persona ve lo suyo, pagina, marca y no puede tocar lo ajeno',
    () async {
      final una = await entrar(entorno['E8_ACCESO']!);
      // 31 de la cuenta y 1 de publicidad; el código de un solo uso no se cuenta ni se ve.
      final primera = await una.read(cuenta.future);
      expect(primera.sinLeerDeCuenta, 31);
      expect(primera.sinLeerDePublicidad, 1);
      expect(primera.avisos, hasLength(25));
      expect(primera.avisos.first.titulo, 'Aviso 1');

      expect(await una.read(cuenta.notifier).cargarMas(), isTrue);
      final todas = una.read(cuenta).value!;
      final ids = todas.avisos.map((a) => a.id).toList();
      expect(ids.toSet(), hasLength(31));
      expect(todas.siguiente, isNull);
      expect(
        todas.avisos.map((a) => a.titulo),
        isNot(contains('Aviso 3')),
        reason: 'es el código de un solo uso',
      );

      await una.read(cuenta.notifier).marcarLeida(ids.first);
      expect((await una.refresh(cuenta.future)).sinLeerDeCuenta, 30);

      expect(await una.read(cuenta.notifier).marcarTodas(), isTrue);
      final despues = await una.refresh(cuenta.future);
      expect(despues.sinLeerDeCuenta, 0);
      expect(despues.sinLeerDePublicidad, 1, reason: 'marcó solo su grupo');

      final comerciales = await una.read(publicidad.future);
      expect(comerciales.avisos.single.titulo, 'Aviso 2');

      final otra = await entrar(entorno['E8_ACCESO_DE_OTRA']!);
      final suyas = await otra.read(cuenta.future);
      expect(suyas.avisos.single.titulo, 'Aviso 4');
      await expectLater(
        otra
            .read(dioProvider)
            .post<void>('/bandeja/${comerciales.avisos.single.id}/leido'),
        throwsA(
          isA<DioException>().having(
            (e) => e.response?.statusCode,
            'estado',
            404,
          ),
        ),
      );
      expect(
        (await una.refresh(cuenta.future)).sinLeerDePublicidad,
        1,
        reason: 'lo ajeno no se tocó',
      );
    },
    skip: disponible ? false : 'requiere el backend de notificaciones local',
  );
}
