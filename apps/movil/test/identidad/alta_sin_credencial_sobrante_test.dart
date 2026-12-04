import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/puertos/almacen_seguro.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4 (CORR-B, 2026-12-04): «En el alta no deja continuar: tu sesión se cerró».
///
/// Causa (evidencia en `docs/trabajo/2026-12-04-corr-b-alta/evidencia/h4-causa.md`):
/// con la sesión **anónima** el interceptor igual leía el almacén y mandaba el token
/// que hubiera quedado ahí. Las rutas públicas del alta (código del correo,
/// borrador, contratos, `POST /usuarios`) responden **401** a un token inválido
/// aunque sean públicas (Spring Resource Server valida el bearer antes de mirar
/// `@Publico`; comprobado contra TEST con `curl`). El refresco fallaba, `cerrar()`
/// no hace nada con la sesión anónima, el token seguía ahí y cada reintento volvía
/// a dar 401: el alta quedaba sin salida.
///
/// El servidor es un doble (regla 65) en tres niveles: **correcto** (sin token, 202),
/// **límite** (token sobrante con la sesión anónima), **inválido** (sesión activa con
/// token vencido y refresco revocado: ahí sí se cierra, como siempre).
const _pedir = '/usuarios/verificaciones/correo';
const _correo = 'persona.sintetica@example.invalid';

/// Responde como TEST: 401 a cualquier bearer que no sea `vigente`, 202 sin bearer.
class _ServidorDelAlta implements HttpClientAdapter {
  final autorizaciones = <String?>[];
  var refrescos = 0;

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    if (o.path == '/sesion/refrescar') {
      refrescos++;
      return _json(401, {'codigo': 'AP-CU04-08', 'trazaId': 't-1'});
    }
    final auth = o.headers['Authorization'] as String?;
    autorizaciones.add(auth);
    if (auth != null && auth != 'Bearer vigente') {
      return _json(401, {'codigo': 'AP-AUTH-01', 'trazaId': 't-2'});
    }
    return _json(202, {
      'verificacionId': 'dddddddd-0000-4000-8000-0000000000b1',
      'destinoEnmascarado': 'pe***@example.invalid',
      'expiraEn': '2099-01-01T00:00:00Z',
    });
  }

  ResponseBody _json(int estado, Map<String, Object> cuerpo) =>
      ResponseBody.fromBytes(
        utf8.encode(jsonEncode(cuerpo)),
        estado,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
        },
      );

  @override
  void close({bool force = false}) {}
}

/// El llavero que no se pudo leer al arrancar (p. ej. iOS con el teléfono
/// bloqueado: `unlocked_this_device`) y sí después: la sesión queda anónima con
/// los tokens de antes todavía guardados.
class _AlmacenQueFallaAlArrancar implements AlmacenSeguro {
  _AlmacenQueFallaAlArrancar(Map<String, String> datos) : _datos = {...datos};
  final Map<String, String> _datos;
  var fallar = true;

  @override
  Future<String?> leer(String clave) async {
    if (fallar) throw StateError('llavero no disponible');
    return _datos[clave];
  }

  @override
  Future<void> guardar(String clave, String valor) async =>
      _datos[clave] = valor;

  @override
  Future<void> borrar(String clave) async => _datos.remove(clave);
}

final _ahora = DateTime.utc(2026, 12, 4, 12);
final _tokensViejos = {
  'sesion.acceso': 'viejo',
  'sesion.refresco': 'refresco-revocado',
  'sesion.inicio-con-credencial':
      '${_ahora.subtract(const Duration(hours: 1)).millisecondsSinceEpoch}',
};

Future<(Sesion, _AlmacenQueFallaAlArrancar)> _anonimaConSobrante() async {
  final almacen = _AlmacenQueFallaAlArrancar(_tokensViejos);
  final sesion = Sesion(almacen, () => _ahora);
  await sesion.hidratar();
  almacen.fallar = false;
  return (sesion, almacen);
}

({Dio dio, _ServidorDelAlta servidor}) _dio(Sesion sesion) {
  final dio = Dio(BaseOptions(baseUrl: 'https://pruebas.aportaya.bo/api/v1'));
  final servidor = _ServidorDelAlta();
  dio.httpClientAdapter = servidor;
  instalarInterceptores(dio, sesion);
  return (dio: dio, servidor: servidor);
}

void main() {
  group('correcto', () {
    test(
      'sin nada guardado, el pedido del código sale sin credencial',
      () async {
        final sesion = Sesion(AlmacenEnMemoria(), () => _ahora);
        await sesion.hidratar();
        final (:dio, :servidor) = _dio(sesion);

        final r = await dio.post<Map<String, dynamic>>(_pedir, data: {});

        expect(r.statusCode, 202);
        expect(servidor.autorizaciones, [null]);
      },
    );
  });

  group('límite', () {
    test('sesión anónima con un token sobrante: sale sin credencial y el '
        'servidor la acepta', () async {
      final (sesion, _) = await _anonimaConSobrante();
      expect(sesion.estado, EstadoDeSesion.anonima);
      final (:dio, :servidor) = _dio(sesion);

      final r = await dio.post<Map<String, dynamic>>(_pedir, data: {});

      expect(r.statusCode, 202);
      expect(servidor.autorizaciones, [null]);
      expect(servidor.refrescos, 0);
    });

    testWidgets('en la pantalla: con un token sobrante, «Enviarme el código» '
        'avanza y no aparece ningún aviso de sesión', (tester) async {
      tester.view.physicalSize = const Size(1170, 2532);
      tester.view.devicePixelRatio = 3;
      addTearDown(tester.view.reset);
      final almacen = _AlmacenQueFallaAlArrancar(_tokensViejos);
      final sesion = Sesion(almacen, () => _ahora);
      addTearDown(sesion.dispose);
      final (:dio, :servidor) = _dio(sesion);
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sesionProvider.overrideWithValue(sesion),
            relojDeSesionProvider.overrideWithValue(() => _ahora),
            almacenSeguroProvider.overrideWithValue(almacen),
            dioProvider.overrideWithValue(dio),
            capacidadesProvider.overrideWithValue(
              capacidadesDeLaPlataforma(forzarIOSParaPruebas: true),
            ),
            verificacionContratoProvider.overrideWith(
              (_) async => EstadoContrato.compatible,
            ),
          ],
          child: const AppAportaYa(inicial: rutaContinuarAlta),
        ),
      );
      await tester.pump();
      await tester.pumpAndSettle();
      // El llavero vuelve a responder después del arranque.
      almacen.fallar = false;
      expect(sesion.estado, EstadoDeSesion.anonima);

      await tester.enterText(
        find.descendant(
          of: find.bySemanticsLabel(RegExp('^${TextosIdentidad.correo}')),
          matching: find.byType(TextField),
        ),
        _correo,
      );
      await tester.pump(const Duration(seconds: 4));
      final boton = find.text(TextosContinuarAlta.enviarCodigo);
      await tester.ensureVisible(boton);
      await tester.tap(boton);
      await tester.pumpAndSettle();

      final alta = ProviderScope.containerOf(
        tester.element(find.byType(AppAportaYa)),
      ).read(altaProvider);
      expect(servidor.autorizaciones, isNotEmpty);
      expect(servidor.autorizaciones, everyElement(isNull));
      expect(alta.paso, PasoAlta.correo);
      expect(alta.errorCodigo, isNull);
      expect(find.textContaining('Tu sesión'), findsNothing);
    });
  });

  group('inválido', () {
    test('con sesión activa el token se sigue mandando; si vence y el refresco '
        'está revocado, la sesión se cierra como siempre', () async {
      final sesion = Sesion(AlmacenEnMemoria(), () => _ahora);
      await sesion.abrir(acceso: 'viejo', refresco: 'refresco-revocado');
      final (:dio, :servidor) = _dio(sesion);

      await expectLater(
        dio.get<Map<String, dynamic>>('/billetera/saldo'),
        throwsA(isA<DioException>()),
      );

      expect(servidor.autorizaciones.first, 'Bearer viejo');
      expect(servidor.refrescos, 1);
      expect(sesion.estado, EstadoDeSesion.anonima);
      expect(sesion.tomarMotivoDeSalida(), MotivoDeSalida.cerrada);
    });
  });
}
