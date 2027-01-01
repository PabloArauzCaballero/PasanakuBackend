import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/cu01_registrar.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'servidor_del_celular.dart';

/// CU-01 · qué viaja en el alta según por dónde se confirmó (ADR-100).
void main() {
  test(
    'por WhatsApp viaja la confirmación del celular y ningún correo',
    () async {
      final (:dio, adaptador: _) = dioSimulado();
      final enviados = <Map<String, dynamic>>[];
      dio.httpClientAdapter = _Captura(enviados);
      final contenedor = ProviderContainer(
        overrides: [dioProvider.overrideWithValue(dio)],
      );
      addTearDown(contenedor.dispose);
      Future<void> crear(
        String canal, {
        String? correoId,
        String? telefonoId,
      }) => contenedor
          .read(registroProvider)
          .crear(
            telefonoE164: '+59170000000',
            nombres: 'Ana',
            apellidos: 'Quispe',
            fechaNacimiento: DateTime(1990),
            tipoDocumento: null,
            numeroDocumento: '',
            lugarExpedicion: null,
            fechaExpiracion: null,
            correo: 'persona@example.invalid',
            canalVerificacion: canal,
            verificacionCorreoId: correoId,
            verificacionTelefonoId: telefonoId,
            contrasena: 'x',
            contratosAceptados: const ['c'],
          );

      await crear('WHATSAPP', telefonoId: 't');
      expect(enviados.last['verificacionTelefonoId'], 't');
      expect(enviados.last.containsKey('correo'), isFalse);
      await crear('CORREO', correoId: 'c');
      expect(enviados.last['correo'], 'persona@example.invalid');
      expect(enviados.last.containsKey('verificacionTelefonoId'), isFalse);
      await expectLater(
        crear('WHATSAPP', correoId: 'c'),
        throwsA(isA<VerificacionCorreoFaltante>()),
      );
    },
  );
}

class _Captura extends ServidorDelCelular {
  _Captura(this.enviados);
  final List<Map<String, dynamic>> enviados;

  @override
  Future<ResponseBody> fetch(o, cuerpo, cancelar) async {
    enviados.add(jsonDecode(o.data as String) as Map<String, dynamic>);
    return ResponseBody.fromString(
      '{"usuarioId":"u"}',
      202,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }
}
