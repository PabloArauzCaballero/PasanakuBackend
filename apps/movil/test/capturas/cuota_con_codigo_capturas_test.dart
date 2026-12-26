@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import 'ayudas_de_captura.dart';

/// Pagar la cuota con código: el pedido del código, sin respuesta y dos rechazos. Servidor DOBLE,
/// datos SINTÉTICOS.
const _cuota = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _ruta = '/aportes/obligaciones/$_cuota/pago-con-saldo';
const _salida =
    '../../../../docs/trabajo/2026-12-26-s4-dinero-app/evidencia/capturas';
const _tamanos = {
  '360': Size(360, 740),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

Dio _doble(String? rechazo) {
  final (:dio, :adaptador) = dioSimulado();
  conSegundoFactor(adaptador);
  Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};
  adaptador
    ..onGet(
      '/aportes/obligaciones/$_cuota',
      (s) => s.reply(200, {
        'obligacionId': _cuota,
        'grupoId': '00000000-0000-4000-8000-0000000000f1',
        'periodoId': '00000000-0000-4000-8000-0000000000e1',
        'tipo': 'APORTE_PERIODICO',
        'pendiente': bs('500.00'),
        'estado': 'PENDIENTE',
        'vence': '2027-01-05',
      }),
    )
    ..onGet(
      '/billetera/cuentas/propia',
      (s) => s.reply(200, {
        'cuentaId': _cuenta,
        'moneda': 'BOB',
        'estado': 'ACTIVA',
      }),
      queryParameters: {'moneda': 'BOB'},
    )
    ..onGet(
      '/billetera/$_cuenta/saldo',
      (s) => s.reply(200, {
        'cuentaId': _cuenta,
        'disponible': bs('900.00'),
        'retenido': bs('0.00'),
        'alCorteDe': '2026-12-26T12:00:00Z',
      }),
    )
    ..onPost(
      _ruta,
      (s) => rechazo == null
          ? s.reply(503, {'codigo': 'AP-SIS-503', 'trazaId': 't'})
          : s.reply(422, {'codigo': rechazo, 'trazaId': 't'}),
    );
  return dio;
}

void main() {
  setUpAll(cargarFuentesReales);

  const casos = <String, (bool, String?)>{
    'cuota-codigo': (false, null),
    'cuota-en-duda': (true, null),
    'cuota-no-vale': (true, 'AP-CU21-14'),
    'cuota-contrasena-reciente': (true, 'AP-CU21-17'),
  };
  for (final MapEntry(key: nombre, value: (escribe, rechazo))
      in casos.entries) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      for (final brillo in Brightness.values) {
        final archivo = '$nombre-$ancho-${brillo.name}';
        testWidgets(archivo, (t) async {
          await montarParaCaptura(
            t,
            const PantallaAportar(obligacionId: _cuota),
            _doble(rechazo),
            brillo,
            tam,
            escalaDeTexto: 1,
            pagosDePrueba: false,
          );
          await asentar(t);
          await t.tap(find.widgetWithText(Boton, 'Aportar Bs 500,00'));
          await asentar(t);
          if (escribe) await escribirCodigo(t);
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
          await t.pumpWidget(const SizedBox.shrink());
          await t.pump(const Duration(seconds: 20));
        });
      }
    }
  }
}
