import 'dart:io';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/cu04_autenticar.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_clave_olvidada.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// CU-09 §4-§5 con la lógica de la app contra una `identidad` REAL en esta máquina. Se saltea si
/// falta el entorno: la dirección del servicio, el celular de una persona sintética con el correo
/// confirmado y la clave `Clave-Primera-1`, y el archivo donde el doble del canal de correo anota lo que habría mandado.
void main() {
  final e = Platform.environment;
  final base = e['CLAVE_OLVIDADA_BASE_URL'];
  final celular = e['CLAVE_OLVIDADA_CELULAR'];
  final correos = e['CLAVE_OLVIDADA_CORREOS'];
  final listo = base != null && celular != null && correos != null;

  test(
    'pide el código, cambia la clave y entra solo con la nueva',
    () async {
      expect(Uri.parse(base!).host, anyOf('localhost', '127.0.0.1'));
      final dio = Dio(BaseOptions(baseUrl: base));
      final sesion = Sesion(AlmacenEnMemoria());
      instalarInterceptores(dio, sesion);
      final contenedor = ProviderContainer(
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
        ],
      );
      addTearDown(contenedor.dispose);
      final oyente = contenedor.listen(estadoClaveOlvidadaProvider, (_, _) {});
      final n = contenedor.read(estadoClaveOlvidadaProvider.notifier);

      // Un teléfono donde nunca ingresó no recibe nada: primero entra.
      final yaHabia = _correosDe(correos!, celular!).length;
      expect(
        await contenedor
            .read(autenticacionProvider)
            .conCredenciales(
              identificador: celular,
              credencial: 'Clave-Primera-1',
            ),
        ResultadoDeAutenticacion.entro,
      );

      await n.pedir(celular);
      expect(oyente.read().paso, PasoDeClaveOlvidada.codigo);
      expect(oyente.read().minutosDeVigencia, 15);

      final codigo = await _codigo(correos, celular, yaHabia);
      final malo = codigo == '00000000' ? '00000001' : '00000000';
      await n.confirmar(codigo: malo, claveNueva: 'Turno4821Meta');
      expect(oyente.read().paso, PasoDeClaveOlvidada.codigo);
      expect(oyente.read().error, contains('Ese código no es correcto'));

      await n.confirmar(codigo: codigo, claveNueva: 'Turno4821Meta');
      expect(oyente.read().paso, PasoDeClaveOlvidada.lista);
      final espera = oyente.read().retirosDesde!.difference(DateTime.now());
      expect(espera.inHours, anyOf(23, 24));

      final ingreso = contenedor.read(autenticacionProvider);
      await expectLater(
        ingreso.conCredenciales(
          identificador: celular,
          credencial: 'otra-cualquiera-1',
        ),
        throwsA(isA<ErrorDeApi>()),
      );
      expect(
        await ingreso.conCredenciales(
          identificador: celular,
          credencial: 'Turno4821Meta',
        ),
        ResultadoDeAutenticacion.entro,
      );
    },
    skip: listo ? false : 'sin servicio local configurado',
  );
}

List<String> _correosDe(String archivo, String celular) => File(archivo)
    .readAsLinesSync()
    .where((l) => l.startsWith('CLAVE p${celular.substring(4)}@'))
    .toList();

Future<String> _codigo(String archivo, String celular, int yaHabia) async {
  for (var i = 0; i < 50; i += 1) {
    final lineas = _correosDe(archivo, celular);
    if (lineas.length > yaHabia) return lineas.last.split(' ').last;
    await Future<void>.delayed(const Duration(milliseconds: 100));
  }
  throw StateError('no llegó el correo del ensayo');
}
