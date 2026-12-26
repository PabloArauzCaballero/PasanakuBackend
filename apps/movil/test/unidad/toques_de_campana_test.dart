import 'dart:async';

import 'package:aportaya_movil/dominio/toques_de_campana.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'dobles_de_avisos_push.dart';

const _envio = '7c13bd75-79f6-4b5f-85e5-d62af60a28d4';
const _otro = '3ac75360-31c0-43be-8b07-10de6c87971e';

class _Gateway implements HttpClientAdapter {
  int estado = 204;
  final pedidos = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(RequestOptions o, _, _) async {
    pedidos.add(o);
    return ResponseBody.fromString('', estado);
  }

  @override
  void close({bool force = false}) {}
}

/// CU-182 · contar el toque de un aviso comercial. El gateway y Firebase son dobles.
void main() {
  late _Gateway gateway;
  late StreamController<String> toques;
  late ToquesDeCampana cuenta;

  setUp(() {
    gateway = _Gateway();
    toques = StreamController<String>.broadcast();
    final dio = dioSimulado().dio..httpClientAdapter = gateway;
    cuenta = ToquesDeCampana(toques: toques.stream, dio: () => dio)..iniciar();
    addTearDown(() async {
      await cuenta.detener();
      await toques.close();
    });
  });

  Future<void> asentarRed() =>
      Future<void>.delayed(const Duration(milliseconds: 50));

  /// Espera los pedidos por condición: con la máquina cargada, 50 ms no siempre alcanzan. Después
  /// deja pasar el mismo rato, para que un pedido de más también se vea.
  Future<void> hastaPedir(int cuantos) async {
    while (gateway.pedidos.length < cuantos) {
      await Future<void>.delayed(const Duration(milliseconds: 1));
    }
    await asentarRed();
  }

  test('correcto: con sesión informa el envío tocado', () async {
    cuenta.conSesion(activa: true);
    toques.add(_envio);
    await hastaPedir(1);
    expect(gateway.pedidos.single.method, 'POST');
    expect(gateway.pedidos.single.path, '/campanas-push/toques/$_envio');
  });

  test('límite: el toque que abrió la app espera a que haya sesión', () async {
    toques.add(_envio);
    await asentarRed();
    expect(gateway.pedidos, isEmpty);
    cuenta.conSesion(activa: true);
    await hastaPedir(1);
    expect(gateway.pedidos, hasLength(1));
  });

  test('límite: el mismo aviso dos veces es un solo toque', () async {
    cuenta.conSesion(activa: true);
    toques
      ..add(_envio)
      ..add(_envio)
      ..add(_otro);
    await hastaPedir(2);
    expect(gateway.pedidos, hasLength(2));
  });

  test('inválido: lo que no es un identificador no llega a la red', () async {
    cuenta.conSesion(activa: true);
    toques
      ..add('')
      ..add('../billetera/retiros')
      ..add('$_envio/../x');
    await asentarRed();
    expect(gateway.pedidos, isEmpty);
  });

  test('inválido: si el servidor falla no rompe ni insiste', () async {
    gateway.estado = 500;
    cuenta.conSesion(activa: true);
    toques.add(_envio);
    await asentarRed();
    cuenta.conSesion(activa: true);
    await hastaPedir(1);
    expect(gateway.pedidos, hasLength(1));
  });

  test('Firebase: solo el aviso marcado como campaña sale por este canal, y '
      'su ruta se abre igual', () async {
    final pasarela = PasarelaFalsa();
    final avisos = avisosDePrueba(pasarela, RegistroFalso());
    final campanas = <String>[];
    final rutas = <String>[];
    final a = avisos.campanasTocadas.listen(campanas.add);
    final b = avisos.toques.listen(rutas.add);
    await vaciarCola();

    pasarela.toquesVivos
      ..add({'ruta': '/billetera', 'envioId': _otro})
      ..add({'ruta': '/alianzas', 'envioId': _envio, 'tipo': 'campana'})
      ..add({'ruta': '/alianzas', 'envioId': 7, 'tipo': 'campana'});
    await vaciarCola();

    expect(campanas, [_envio]);
    expect(rutas, ['/billetera', '/alianzas', '/alianzas']);
    await a.cancel();
    await b.cancel();
    await avisos.cerrar();
  });

  test('Firebase: el aviso que abrió la app desde cerrada también se cuenta, '
      'con los dos canales escuchando', () async {
    final pasarela = PasarelaFalsa(
      tocoParaAbrir: {'ruta': '/x', 'envioId': _envio, 'tipo': 'campana'},
    );
    final avisos = avisosDePrueba(pasarela, RegistroFalso());
    final campanas = <String>[];
    final b = avisos.toques.listen((_) {});
    final a = avisos.campanasTocadas.listen(campanas.add);
    await vaciarCola();
    await vaciarCola();
    expect(campanas, [_envio]);
    await a.cancel();
    await b.cancel();
    await avisos.cerrar();
  });
}
