import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import 'comun.dart';

/// DOBLE declarado (regla 65) de lo que «Retirar» lee y escribe además del segundo factor: la
/// cuenta de cobro propia (`entregas` 5.2.0), la cotización y los retiros propios
/// (`nucleo-financiero` 2.2.0, rama de E1). Datos SINTÉTICOS.
const cotizacionDelRetiro = '99999999-9999-4999-8999-999999999999';

Map<String, dynamic>? cuentaDeCobroJson({
  String id = '22222222-2222-4222-8222-222222222222',
  String estado = 'VERIFICADA',
  DateTime? disponibleDesde,
}) => {
  'cuentaId': id,
  'numeroEnmascarado': '•••• 4321',
  'entidadFinanciera': 'Banco de prueba',
  'estado': estado,
  'moneda': 'BOB',
  'disponibleDesde': ?disponibleDesde?.toUtc().toIso8601String(),
};

Map<String, dynamic> _bs(String monto) => {'monto': monto, 'moneda': 'BOB'};

/// Un retiro de Bs 50,00 con Bs 1,00 de costo, como `MiRetiro`.
Map<String, dynamic> miRetiroJson({
  String orden = '55555555-5555-4555-8555-555555555555',
  String estado = 'AUTORIZADA',
  String? resueltoEn,
}) => {
  'ordenRetiroId': orden,
  'estado': estado,
  'monto': _bs('50.00'),
  'costoRetiro': _bs('1.00'),
  'montoNeto': _bs('49.00'),
  'solicitadoEn': '2026-12-25T14:05:00Z',
  'resueltoEn': ?resueltoEn,
  'destino': {
    'entidadFinanciera': 'Banco de prueba',
    'enmascarado': '•••• 4321',
  },
};

Map<String, dynamic> cotizacionDeRetiroJson({bool gratuita = false}) => {
  'cotizacionId': ?(gratuita ? null : cotizacionDelRetiro),
  'base': _bs('50.00'),
  'comision': _bs(gratuita ? '0.00' : '0.87'),
  'impuesto': _bs(gratuita ? '0.00' : '0.13'),
  'costoTotal': _bs(gratuita ? '0.00' : '1.00'),
  'neto': _bs(gratuita ? '50.00' : '49.00'),
  'validaHasta': ?(gratuita ? null : '2026-12-25T15:00:00Z'),
  'gratuita': gratuita,
};

/// Deja el adaptador listo con la cuenta verificada, el costo y sin retiros anteriores.
void conRetiroDisponible(
  DioAdapter adaptador, {
  Map<String, dynamic>? Function()? cuenta,
  List<Map<String, dynamic>> anteriores = const [],
  bool gratuita = false,
}) {
  adaptador
    ..onGet(
      '/cuentas-bancarias/mia',
      (s) => s.replyCallback(
        200,
        (_) => {'cuenta': (cuenta ?? cuentaDeCobroJson)()},
      ),
    )
    ..onPost(
      '/billetera/cotizaciones',
      (s) => s.reply(200, cotizacionDeRetiroJson(gratuita: gratuita)),
    )
    ..onGet(
      RegExp(r'/billetera/[^/]+/retiros$'),
      (s) => s.reply(200, {'items': anteriores}),
    )
    ..onGet(
      RegExp(r'/billetera/[^/]+/retiros/[^/]+$'),
      (s) => s.reply(200, miRetiroJson()),
    );
}

/// El camino de siempre hasta el código: monto, cuánto recibo, confirmar.
Future<void> llegarAlCodigo(WidgetTester t, {String monto = '50'}) async {
  await teclearMonto(t, monto);
  await t.pump();
  await t.tap(find.widgetWithText(FilledButton, 'Ver cuánto recibís'));
  await asentar(t);
  await t.tap(
    find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
  );
  await asentar(t);
}

/// Evidencia SINTÉTICA: la app la trata como texto opaco.
const evidenciaDePrueba = 'evidencia-sintetica-e2';

/// DOBLE declarado del segundo factor de `identidad`: abre un desafío de app de autenticación y
/// acepta el código, salvo que [rechazos] diga otra cosa para ese intento.
void conSegundoFactor(
  DioAdapter adaptador, {
  List<String> rechazos = const [],
  DateTime? ahora,
}) {
  final pendientes = [...rechazos];
  var numero = 0;
  final vence = (ahora ?? DateTime.now()).toUtc().add(
    const Duration(minutes: 5),
  );
  adaptador
    ..onPost(
      '/sesiones/desafios',
      (s) => s.replyCallback(
        201,
        (_) => {
          'desafioId': '3333333${numero++}-3333-4333-8333-333333333333',
          'expiraEn': vence.toIso8601String(),
          'tipoDeFactor': 'TOTP',
        },
      ),
    )
    ..onPost(
      RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
      (s) => pendientes.isEmpty
          ? s.reply(200, {
              'evidencia': evidenciaDePrueba,
              'expiraEn': vence.toIso8601String(),
              'jti': '44444444-4444-4444-8444-444444444444',
            })
          : s.reply(422, {
              'codigo': pendientes.first,
              'mensaje': 'texto crudo del servidor',
              'trazaId': 'traza-2f',
            }),
    );
}

/// Escribe el código: se pega en la primera celda y se reparte entre las seis.
Future<void> escribirCodigo(WidgetTester t, [String codigo = '123456']) async {
  await t.enterText(
    find
        .descendant(of: find.byType(CampoOTP), matching: find.byType(TextField))
        .first,
    codigo,
  );
  await asentar(t);
}
