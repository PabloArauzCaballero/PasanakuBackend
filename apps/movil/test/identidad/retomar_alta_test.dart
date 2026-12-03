import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/verificacion_correo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Retomar el alta con solo el correo (pedido de Pablo, 2026-12-03). El servidor
/// está simulado con el adaptador de Dio (doble declarado, regla 65): el contrato es
/// `POST /usuarios/verificaciones/correo` (`identidad.yaml`), que corta con
/// AP-CU01-03 `detalle.campo=correo` si el correo ya tiene una cuenta que no es un
/// alta a medias (`SolicitarVerificacionCorreo.java`). Falta verificarlo contra el
/// servicio `identidad` real (sin Docker en el contenedor de esta sesión).
const _correo = 'persona.sintetica@example.invalid';
const _ruta = '/usuarios/verificaciones/correo';

void main() {
  ({ProviderContainer c, DioAdapter adaptador}) preparar() {
    final (:dio, :adaptador) = dioSimulado();
    final c = ProviderContainer(
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
    );
    addTearDown(c.dispose);
    return (c: c, adaptador: adaptador);
  }

  Future<VerificacionCorreoException> rechazo(
    DioAdapter adaptador,
    ProviderContainer c,
    Map<String, Object> cuerpo,
  ) async {
    adaptador.onPost(_ruta, (s) => s.reply(422, cuerpo), data: Matchers.any);
    try {
      await c.read(verificacionCorreoProvider).solicitar(_correo);
    } on VerificacionCorreoException catch (e) {
      return e;
    }
    fail('el servidor rechazó y no se informó');
  }

  group('VerificacionCorreoException conserva código y campo', () {
    test('correcto: correo con cuenta → cuentaExistente', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-03',
        'mensaje': 'Ya hay una cuenta con ese correo.',
        'trazaId': 't-cuenta',
        'detalle': {'campo': 'correo'},
      });
      expect(e.cuentaExistente, isTrue);
      expect(e.trazaId, 't-cuenta');
    });

    test('límite: el mismo código sobre otro campo no es «cuenta con ese '
        'correo»', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-03',
        'mensaje': 'Ya hay una cuenta con ese teléfono.',
        'trazaId': 't-tel',
        'detalle': {'campo': 'telefono'},
      });
      expect(e.cuentaExistente, isFalse);
    });

    test('inválido: tope de códigos (AP-CU01-08) no se confunde', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-08',
        'mensaje': 'Alcanzaste el límite de códigos por hora.',
        'trazaId': 't-tope',
      });
      expect(e.cuentaExistente, isFalse);
      expect(e.codigo, 'AP-CU01-08');
      expect(e.mensaje, isNotEmpty);
    });
  });
}
