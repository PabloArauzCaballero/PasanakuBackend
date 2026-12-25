import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu11_cuenta_de_retiro.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const instrumento = '22222222-2222-4222-8222-222222222222';
const ruta = '/billetera/retiros';
final _ahora = DateTime.utc(2026, 12, 9, 12);

/// Doble del contrato `PuertoCuentaDeRetiro` (regla 65): `nucleo-financiero` todavía no lista
/// la cuenta de retiro de un participante. Verificado contra el doble, no contra el servidor.
class _Doble implements PuertoCuentaDeRetiro {
  _Doble(this.respuesta);
  final Future<CuentaDeRetiro?> Function() respuesta;
  @override
  Future<CuentaDeRetiro?> actual() => respuesta();
}

CuentaDeRetiro _cuenta({
  EstadoDeInstrumento estado = EstadoDeInstrumento.verificado,
  DateTime? hasta,
}) => CuentaDeRetiro(
  instrumentoId: instrumento,
  entidadFinanciera: 'Banco de prueba',
  enmascarado: '•••• 4321',
  estado: estado,
  bloqueadoHasta: hasta,
);

/// H6.S1.M3 · Retirar con la cuenta destino enmascarada en tarjeta y el aviso de enfriamiento.
void main() {
  Future<List<Map<String, dynamic>>> montar(
    WidgetTester tester,
    Future<CuentaDeRetiro?> Function() puerto,
  ) async {
    tester.view.physicalSize = const Size(412, 1800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final cuerpos = <Map<String, dynamic>>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' && o.path == ruta) {
            final d = o.data;
            cuerpos.add(
              Map<String, dynamic>.from(
                (d is String ? jsonDecode(d) : d) as Map,
              ),
            );
          }
          h.next(o);
        },
      ),
    );
    // dec11 lote8: el segundo factor es un desafío ligado al retiro; el código se pide después de abrirlo.
    adaptador
      ..onPost(
        '/sesiones/desafios',
        (s) => s.reply(201, {
          'desafioId': '33333333-3333-4333-8333-333333333333',
          'expiraEn': _ahora.add(const Duration(minutes: 5)).toIso8601String(),
          'tipoDeFactor': 'TOTP',
        }),
      )
      ..onPost(
        RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
        (s) => s.reply(200, {
          'evidencia': 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1In0.firma-de-prueba',
          'expiraEn': _ahora.add(const Duration(minutes: 5)).toIso8601String(),
          'jti': '44444444-4444-4444-8444-444444444444',
        }),
      )
      ..onPost(
        ruta,
        (s) => s.reply(
          201,
          ejemplo('nucleo-financiero', 'solicitarRetiro', 'ok')['cuerpo'],
        ),
      );
    await tester.pumpWidget(
      conApp(
        const PantallaRetirar(cuentaId: cuenta),
        dio: dio,
        extra: [
          puertoCuentaDeRetiroProvider.overrideWithValue(_Doble(puerto)),
          relojDeSesionProvider.overrideWithValue(() => _ahora),
        ],
      ),
    );
    await tester.pump();
    await tester.pump();
    return cuerpos;
  }

  testWidgets(
    'correcto: la cuenta sale enmascarada en tarjeta y el retiro va a su id',
    (tester) async {
      final cuerpos = await montar(tester, () async => _cuenta());
      expect(find.text('Banco de prueba · •••• 4321'), findsOneWidget);
      expect(find.text('Verificada'), findsOneWidget);
      expect(find.text('Tu cuenta está en espera de seguridad'), findsNothing);
      // El campo del identificador ya no se pide.
      expect(
        find.text('Cuenta de destino'),
        findsOneWidget,
      ); // solo la etiqueta de la tarjeta
      await teclearMonto(tester, '50');
      await tester.pump();
      await tester.tap(
        find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
      );
      await asentar(tester);
      await tester.enterText(
        find
            .descendant(
              of: find.byType(CampoOTP),
              matching: find.byType(TextField),
            )
            .first,
        '123456',
      );
      await asentar(tester);
      expect(cuerpos, hasLength(1));
      expect(cuerpos.single['instrumentoDestinoId'], instrumento);
      expect(cuerpos.single.containsKey('factorMfa'), isFalse);
      expect(cuerpos.single['evidenciaMfa'], isNotNull);
    },
  );

  testWidgets(
    'límite: en enfriamiento muestra el aviso con el plazo; pendiente bloquea el botón',
    (tester) async {
      await montar(
        tester,
        () async => _cuenta(hasta: _ahora.add(const Duration(hours: 30))),
      );
      expect(
        find.text('Tu cuenta está en espera de seguridad'),
        findsOneWidget,
      );
      expect(find.text('Disponible desde'), findsOneWidget);
    },
  );

  testWidgets('límite: una cuenta pendiente de verificación no deja retirar', (
    tester,
  ) async {
    await montar(
      tester,
      () async => _cuenta(estado: EstadoDeInstrumento.pendiente),
    );
    expect(find.text('Pendiente de verificación'), findsOneWidget);
    await teclearMonto(tester, '50');
    await tester.pump();
    final boton = tester.widget<FilledButton>(
      find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
    );
    expect(boton.onPressed, isNull);
  });

  testWidgets(
    'inválido: sin cuenta conocida (o si el puerto falla) se pide el identificador',
    (tester) async {
      await montar(
        tester,
        () async => throw DioException(requestOptions: RequestOptions()),
      );
      // El monto (teclado propio) y el identificador del destino; el código se pide después, no acá.
      expect(find.byType(TextField), findsNWidgets(2));
      expect(find.text('Banco de prueba · •••• 4321'), findsNothing);
    },
  );
}
