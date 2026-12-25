import 'dart:convert';
import 'dart:io';

import 'package:aportaya_movil/dominio/cu11_retirar_saldo.dart';
import 'package:aportaya_movil/dominio/cu11_segundo_factor_de_retiro.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '22222222-2222-4222-8222-222222222222';
const _evidencia =
    'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1In0.firma-de-prueba-del-doble';

/// dec11 lote8 · la prueba de contrato app ↔ identidad ↔ nucleo-financiero, con el pacto
/// `contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json`.
///
/// - **Productor** (identidad) y **consumidor** (nucleo-financiero) ya leen el pacto en sus pruebas Java.
/// - **Esta app** es el tercer lado: lo que manda tiene que ser lo que el pacto describe, y el simulado
///   (`packages/simulado/scripts/guardias.mjs`, el MISMO código que corre el mock) tiene que aceptarlo; el cuerpo que
///   mandaba antes del arreglo (el código en `factorMfa`) tiene que ser rechazado por ese mismo simulado.
void main() {
  final raiz = raizDelRepositorio();
  final pacto =
      jsonDecode(
            File(
              '$raiz/contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json',
            ).readAsStringSync(),
          )
          as Map<String, dynamic>;

  String huella(Map<String, dynamic> ligadura) {
    final texto = [
      pacto['algoritmo']['version'],
      ligadura['cuentaBilleteraId'],
      ligadura['instrumentoDestinoId'],
      ligadura['monto'],
      ligadura['moneda'],
      ligadura['claveIdempotencia'],
    ].join('|');
    return sha256.convert(utf8.encode(texto)).toString();
  }

  Future<Map<String, dynamic>?> simulado(
    String metodo,
    String ruta,
    Map<String, dynamic> cuerpo,
  ) async {
    final p = await Process.start('node', [
      '$raiz/packages/simulado/scripts/guardia-cli.mjs',
    ]);
    p.stdin.write(
      jsonEncode({'metodo': metodo, 'ruta': ruta, 'cuerpo': cuerpo}),
    );
    await p.stdin.close();
    final salida = await utf8.decodeStream(p.stdout);
    expect(await p.exitCode, 0);
    return salida.trim() == 'null'
        ? null
        : jsonDecode(salida) as Map<String, dynamic>;
  }

  test(
    'el vector del pacto: la huella del texto canónico es la que identidad y nucleo-financiero esperan',
    () {
      final v = pacto['vector'] as Map<String, dynamic>;
      expect(huella(v), v['huella']);
    },
  );

  test(
    'la app abre el desafío como el pacto y pide el retiro con la MISMA ligadura y la evidencia (no el código)',
    () async {
      final (:dio, :adaptador) = dioSimulado();
      final pedidos =
          <({String ruta, Map<String, dynamic> cuerpo, String? clave})>[];
      dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (o, h) {
            final d = o.data;
            pedidos.add((
              ruta: o.path,
              cuerpo: d == null
                  ? <String, dynamic>{}
                  : Map<String, dynamic>.from(
                      (d is String ? jsonDecode(d) : d) as Map,
                    ),
              clave: o.headers['Idempotency-Key'] as String?,
            ));
            h.next(o);
          },
        ),
      );
      adaptador
        ..onPost(
          '/sesiones/desafios',
          (s) => s.reply(201, {
            'desafioId': '33333333-3333-4333-8333-333333333333',
            'expiraEn': DateTime.now()
                .add(const Duration(minutes: 5))
                .toUtc()
                .toIso8601String(),
            'tipoDeFactor': 'TOTP',
          }),
        )
        ..onPost(
          RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
          (s) => s.reply(200, {
            'evidencia': _evidencia,
            'expiraEn': DateTime.now()
                .add(const Duration(minutes: 5))
                .toUtc()
                .toIso8601String(),
            'jti': '44444444-4444-4444-8444-444444444444',
          }),
        )
        ..onPost(
          '/billetera/retiros',
          (s) => s.reply(
            201,
            ejemplo('nucleo-financiero', 'solicitarRetiro', 'ok')['cuerpo'],
          ),
        );
      final c = ProviderContainer(
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
        ],
      );
      addTearDown(c.dispose);
      // Como la pantalla: mientras alguien lo mira, el retiro no se libera.
      c.listen(retirarSaldoProvider, (_, _) {});

      final factor = c.read(segundoFactorDeRetiroProvider.notifier);
      await factor.abrir(
        cuentaId: _cuenta,
        monto: '10',
        instrumentoDestinoId: _destino,
      );
      await factor.verificar(
        cuentaId: _cuenta,
        codigo: '123456',
        ahora: DateTime.now(),
      );
      final estado = c.read(segundoFactorDeRetiroProvider);
      expect(estado.fase, FaseDelSegundoFactor.verificado);
      await c.read(
        retirarSaldoProvider.future,
      ); // el notificador asíncrono ya construyó su estado
      await c
          .read(retirarSaldoProvider.notifier)
          .enviar(
            cuentaId: _cuenta,
            monto: '10',
            instrumentoDestinoId: _destino,
            evidenciaMfa: estado.evidencia!,
            cotizacionId: '99999999-9999-4999-8999-999999999999',
          );

      final fallo = c.read(retirarSaldoProvider);
      expect(fallo.hasError, isFalse, reason: '${fallo.error}');
      // 1. El desafío, tal como lo describe la interacción `abrir-ligado` del pacto.
      final abrir = (pacto['interacciones'] as List).firstWhere(
        (i) => i['id'] == 'abrir-ligado',
      );
      final peticion = abrir['peticion'] as Map<String, dynamic>;
      final desafio = pedidos.singleWhere((p) => p.ruta == peticion['ruta']);
      final esperado = peticion['cuerpo'] as Map<String, dynamic>;
      expect(desafio.cuerpo['proposito'], esperado['proposito']);
      final ligadura = Map<String, dynamic>.from(
        desafio.cuerpo['ligadura'] as Map,
      );
      expect(ligadura.keys.toSet(), (esperado['ligadura'] as Map).keys.toSet());
      expect(ligadura['monto'], matches(RegExp(r'^\d{1,12}\.\d{2}$')));
      expect(ligadura['moneda'], 'BOB');

      // 2. El retiro es EL MISMO que se ligó: el servidor recalcula la huella con estos valores.
      final retiro = pedidos.singleWhere((p) => p.ruta == '/billetera/retiros');
      final delRetiro = {
        'cuentaBilleteraId': retiro.cuerpo['cuentaBilleteraId'],
        'instrumentoDestinoId': retiro.cuerpo['instrumentoDestinoId'],
        'monto': (retiro.cuerpo['monto'] as Map)['monto'],
        'moneda': (retiro.cuerpo['monto'] as Map)['moneda'],
        'claveIdempotencia': retiro.clave,
      };
      expect(huella(delRetiro), huella(ligadura));

      // 3. Lo que viaja en el segundo factor es la evidencia, y el simulado la acepta.
      expect(retiro.cuerpo['evidenciaMfa'], _evidencia);
      expect(retiro.cuerpo.containsKey('factorMfa'), isFalse);
      expect(
        await simulado('POST', '/billetera/retiros', retiro.cuerpo),
        isNull,
      );

      // 4. El cuerpo de ANTES (el código en `factorMfa`) lo rechaza el mismo simulado, con el código del servicio real.
      final rechazo = await simulado('POST', '/billetera/retiros', {
        ...retiro.cuerpo..remove('evidenciaMfa'),
        'factorMfa': '123456',
      });
      expect(rechazo?['estado'], 422);
      expect((rechazo?['cuerpo'] as Map)['codigo'], 'AP-CU11-07');
    },
  );
}
