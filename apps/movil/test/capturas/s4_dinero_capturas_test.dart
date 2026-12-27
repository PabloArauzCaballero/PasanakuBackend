@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_qr_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import 'ayudas_de_captura.dart';

/// Capturas del trabajo S4: el código al cambiar la cuenta, el retiro en duda, la recarga sin QR y
/// la transferencia igual, a 360, 412 y 768, en claro y oscuro. NO son goldens: los PNG no se
/// versionan. El servidor es un DOBLE; los datos son SINTÉTICOS.
///
/// `bash scripts/test_capturas.sh --plain-name s4` las genera.
const _salida =
    '../../../../docs/trabajo/2026-12-26-s4-dinero-app/evidencia/capturas';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';
const _tamanos = {
  '360': Size(360, 740),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

void main() {
  setUpAll(cargarFuentesReales);

  Dio doble({String recarga = 'PENDIENTE', bool rechazada = false}) {
    final (:dio, :adaptador) = dioSimulado();
    conRetiroDisponible(adaptador);
    conSegundoFactor(adaptador);
    void no(RequestOptions o, RequestInterceptorHandler h, String codigo) =>
        h.reject(
          DioException.badResponse(
            statusCode: 422,
            requestOptions: o,
            response: Response(
              requestOptions: o,
              statusCode: 422,
              data: {
                'codigo': codigo,
                'mensaje': 'x',
                'trazaId': 't',
                'detalle': {
                  'ejecutadaEn': DateTime.now()
                      .toUtc()
                      .subtract(const Duration(minutes: 3, seconds: 5))
                      .toIso8601String(),
                },
              },
            ),
          ),
          true,
        );
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          void ok(Object d) =>
              h.resolve(Response(requestOptions: o, statusCode: 200, data: d));
          switch (o.path) {
            case '/cuentas-bancarias/confirmacion':
              if ('${o.data}'.contains('99990001')) {
                return no(o, h, 'AP-CU18-01');
              }
              if ('${o.data}'.contains('99990019')) {
                return no(o, h, 'AP-CU18-19');
              }
              ok(<String, dynamic>{
                'numeroEnmascarado': '****4821',
                'entidadFinanciera': 'Banco registrado',
                'hayQueConfirmar': true,
                'proposito': 'CUENTA_DESTINO',
                'ligadura': <String, dynamic>{
                  'cuentaBilleteraId': _cuenta,
                  'instrumentoDestinoId': _orden,
                  'monto': '0.00',
                  'moneda': 'BOB',
                  'claveIdempotencia': 'registrar',
                },
              });
            case '/cuentas-bancarias/mia' when rechazada:
              ok({
                'cuenta': {
                  'cuentaId': _cuenta,
                  'numeroEnmascarado': '****4821',
                  'entidadFinanciera': 'Banco de prueba',
                  'estado': 'RECHAZADA',
                  'moneda': 'BOB',
                },
              });
            case '/billetera/retiros' when o.method == 'POST':
              h.reject(
                DioException.connectionError(requestOptions: o, reason: 'x'),
                true,
              );
            case '/billetera/transferencias':
              no(o, h, 'AP-CU12-25');
            case '/billetera/transferencias/destino':
              ok({'destinoDeConfirmacion': _orden, 'destinatario': '****4321'});
            case '/billetera/$_cuenta/movimientos':
              ok({'cuentaId': _cuenta, 'movimientos': <Object>[]});
            case '/billetera/$_cuenta/saldo':
              ok({
                'cuentaId': _cuenta,
                'disponible': _bs('350.00'),
                'retenido': _bs('0.00'),
                'alCorteDe': '2026-12-26T12:00:00Z',
              });
            case '/billetera/recargas/$_orden':
              ok({
                'ordenRecargaId': _orden,
                'estado': recarga,
                'expiraEn': DateTime.now()
                    .toUtc()
                    .add(const Duration(minutes: 9, seconds: 40))
                    .toIso8601String(),
                'acreditara': _bs('100.00'),
              });
            default:
              h.next(o);
          }
        },
      ),
    );
    return dio;
  }

  Future<void> avanzar(WidgetTester t) async {
    for (var i = 0; i < 12; i++) {
      await t.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> tocar(WidgetTester t, Finder f) async {
    await t.ensureVisible(f);
    await avanzar(t);
    await t.tap(f);
    await avanzar(t);
  }

  Future<void> codigo(WidgetTester t) async {
    await t.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      '123456',
    );
    await avanzar(t);
  }

  Future<void> cuenta(WidgetTester t, String numero) async {
    final campos = find.byType(EditableText);
    for (final (i, v) in [
      'Banco de prueba',
      numero,
      'Persona Sintética',
      '0000000',
    ].indexed) {
      await t.enterText(campos.at(i), v);
    }
    await tocar(t, find.text('Guardar cuenta'));
  }

  Future<void> retiro(WidgetTester t) async {
    await teclearMonto(t, '50');
    await tocar(t, find.text('Ver cuánto recibís'));
    await tocar(t, find.text('Confirmar con tu segundo factor'));
  }

  Future<void> transferencia(WidgetTester t) async {
    await teclearMonto(t, '25,50');
    await t.enterText(find.byType(TextField).at(1), 'maria.lopez');
    await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
    await t.pump();
    await tocar(t, find.widgetWithText(FilledButton, 'Transferir'));
    await tocar(t, find.text('Confirmar transferencia'));
    await codigo(t);
  }

  const recarga = PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden);
  final casos =
      <String, (Widget, Dio Function(), Future<void> Function(WidgetTester)?)>{
        'cuenta-codigo': (
          const PantallaMiCuentaDeCobro(),
          () => doble(),
          (t) => cuenta(t, '10000004821'),
        ),
        'cuenta-rechazo': (
          const PantallaMiCuentaDeCobro(),
          () => doble(),
          (t) => cuenta(t, '99990001'),
        ),
        'cuenta-otro-banco': (
          const PantallaMiCuentaDeCobro(),
          () => doble(),
          (t) => cuenta(t, '99990019'),
        ),
        'cuenta-rechazada': (
          const PantallaMiCuentaDeCobro(),
          () => doble(rechazada: true),
          null,
        ),
        'retiro-en-duda': (
          const PantallaRetirar(cuentaId: _cuenta),
          () => doble(),
          (t) async {
            await retiro(t);
            await codigo(t);
            await t.ensureVisible(
              find.text('No sabemos si el retiro se pidió'),
            );
            await avanzar(t);
          },
        ),
        'transferencia-igual': (
          const PantallaTransferir(cuentaOrigenId: _cuenta),
          () => doble(),
          transferencia,
        ),
        for (final e in [
          'PENDIENTE',
          'ACREDITADA',
          'RECHAZADA',
          'EXPIRADA',
          'REVERSADA',
        ])
          'recarga-${e.toLowerCase()}': (
            recarga,
            () => doble(recarga: e),
            null,
          ),
      };

  for (final MapEntry(key: nombre, value: (pantalla, dio, guion))
      in casos.entries) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      for (final brillo in Brightness.values) {
        final archivo = '$nombre-$ancho-${brillo.name}';
        testWidgets('s4 $archivo', (t) async {
          await montarParaCaptura(
            t,
            pantalla,
            dio(),
            brillo,
            tam,
            escalaDeTexto: 1,
            pagosDePrueba: false,
          );
          await avanzar(t);
          // La cuenta sin registrar: el doble de «Retirar» trae una verificada.
          final cambiar = find.text('Cambiar de cuenta');
          if (cambiar.evaluate().isNotEmpty && nombre.startsWith('cuenta')) {
            await tocar(t, cambiar);
          }
          await guion?.call(t);
          await precargarImagenesDeMarca(t);
          await t.pump();
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
          await t.pumpWidget(const SizedBox.shrink());
          await t.pump(const Duration(seconds: 20));
        });
      }
    }
  }
}
