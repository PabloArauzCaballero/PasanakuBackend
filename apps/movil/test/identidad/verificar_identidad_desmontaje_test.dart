import 'dart:convert';
import 'dart:io';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_verificar_identidad.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// R-B-09 (pasada 2 de REV-B): `dispose()` de «Verificar identidad» usaba `ref`,
/// Riverpod 3 lanzaba `StateError` y `abandonar()` nunca corría: las fotos del
/// carnet quedaban en el teléfono. Se monta y se desmonta la pantalla de verdad.
String _token(String sub) {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({'sub': sub})}.';
}

void main() {
  Future<(ProviderContainer, Sesion, File)> montar(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final almacen = AlmacenEnMemoria();
    final sesion = Sesion(almacen, () => DateTime.utc(2026, 12, 4));
    await sesion.abrir(acceso: _token('u-1'), refresco: 'r');
    final (:dio, adaptador: _) = dioSimulado();
    final c = ProviderContainer(
      retry: (r, e) => null,
      overrides: [
        sesionProvider.overrideWithValue(sesion),
        almacenSeguroProvider.overrideWithValue(almacen),
        dioProvider.overrideWithValue(dio),
      ],
    );
    addTearDown(c.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: c,
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const PantallaVerificarIdentidad(),
        ),
      ),
    );
    await tester.pump();
    final foto = await tester.runAsync(() async {
      final dir = Directory.systemTemp.createTempSync('verificar');
      addTearDown(() => dir.deleteSync(recursive: true));
      return File('${dir.path}/anverso.jpg').writeAsBytes([1, 2, 3]);
    });
    final alta = c.read(altaProvider.notifier);
    // ignore: invalid_use_of_protected_member, invalid_use_of_visible_for_testing_member
    alta.state = c
        .read(altaProvider)
        .copiarCon(
          capturas: CapturasDelExpediente(
            porCara: {
              CaraDelCarril.anverso: Captura(
                ruta: foto!.path,
                bytes: 3,
                ancho: 1600,
                alto: 1000,
                sha256Corto: 'x',
              ),
            },
          ),
        );
    await tester.pump();
    return (c, sesion, foto);
  }

  testWidgets('correcto: salir de la pantalla con sesión no lanza, vacía el '
      'alta y borra las fotos', (tester) async {
    final (c, _, foto) = await montar(tester);
    expect(c.read(altaProvider).modo, ModoDelAlta.soloVerificacion);

    await tester.pumpWidget(const SizedBox());
    expect(tester.takeException(), isNull);
    // El borrado sale sin esperar (unawaited) y en CI la E/S real puede tardar más de un turno:
    // se espera por condición, con tope de 1 s, nunca por un tiempo fijo.
    await tester.runAsync(() async {
      for (var i = 0; i < 50 && await foto.exists(); i++) {
        await Future<void>.delayed(const Duration(milliseconds: 20));
      }
    });
    await tester.pump();

    expect(c.read(altaProvider).modo, isNot(ModoDelAlta.soloVerificacion));
    expect(c.read(altaProvider).capturas.porCara, isEmpty);
    expect(await tester.runAsync(foto.exists), isFalse);
  });

  testWidgets('límite: si se fue porque se cerró la sesión, no lanza y no '
      'vacía lo cargado para retomar (las fotos las borra el cierre: '
      'fotos_de_identidad_test)', (tester) async {
    final (c, sesion, _) = await montar(tester);
    c
        .read(altaProvider.notifier)
        .actualizarDatos(
          c.read(altaProvider).datos.copiarCon(numeroDocumento: '1234567'),
        );

    await sesion.cerrar(motivo: MotivoDeSalida.cerrada);
    await tester.pumpWidget(const SizedBox());
    expect(tester.takeException(), isNull);

    // Vuelve a entrar la misma persona: los datos siguen, las fotos no.
    await sesion.abrir(acceso: _token('u-1'), refresco: 'r2');
    expect(c.read(altaProvider).datos.numeroDocumento, '1234567');
    expect(c.read(altaProvider).capturas.porCara, isEmpty);
  });
}
