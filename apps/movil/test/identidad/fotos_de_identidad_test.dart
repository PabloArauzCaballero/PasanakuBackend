import 'dart:convert';
import 'dart:io';

import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/fotos_de_identidad.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// R-B-10 (pasada 2 de REV-B): las fotos del carnet y las selfies son datos de
/// identidad (regla 90.2). Se borran en TODO cierre de sesión (voluntario, tope de
/// 8 h, revocación) y, al arrancar, las que quedaron sueltas de una ejecución
/// anterior. Tres niveles: correcto (cierre → borradas), límite (app matada con
/// fotos: el arranque siguiente las borra), inválido (registro corrupto: no rompe).
String _token(String sub) {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({'sub': sub})}.';
}

Captura _captura(String ruta) =>
    Captura(ruta: ruta, bytes: 3, ancho: 1600, alto: 1000, sha256Corto: 'x');

Future<File> _foto(Directory dir, String nombre) =>
    File('${dir.path}/$nombre.jpg').writeAsBytes([1, 2, 3]);

void main() {
  late Directory dir;
  setUp(() => dir = Directory.systemTemp.createTempSync('fotos-identidad'));
  tearDown(() => dir.deleteSync(recursive: true));

  for (final (nombre, motivo) in [
    ('voluntario', null),
    ('tope de 8 h', MotivoDeSalida.caducada),
    ('revocación', MotivoDeSalida.cerrada),
  ]) {
    test(
      'correcto: cierre $nombre → las fotos de la verificación se borran',
      () async {
        final almacen = AlmacenEnMemoria();
        final sesion = Sesion(almacen, () => DateTime.utc(2026, 12, 4));
        await sesion.abrir(acceso: _token('u-1'), refresco: 'r');
        final c = ProviderContainer(
          overrides: [
            sesionProvider.overrideWithValue(sesion),
            almacenSeguroProvider.overrideWithValue(almacen),
          ],
        );
        addTearDown(c.dispose);
        final anverso = await _foto(dir, 'anverso');
        final alta = c.read(altaProvider.notifier);
        alta.empezarSoloVerificacion();
        // ignore: invalid_use_of_protected_member, invalid_use_of_visible_for_testing_member
        alta.state = c
            .read(altaProvider)
            .copiarCon(
              capturas: CapturasDelExpediente(
                porCara: {CaraDelCarril.anverso: _captura(anverso.path)},
              ),
            );
        await c.read(fotosDeIdentidadProvider).anotar(const []);

        // R-B-14: el cierre mismo borra; NO se vuelve a leer el alta.
        final fotos = c.read(fotosDeIdentidadProvider);
        await sesion.cerrar(motivo: motivo);
        await fotos.anotar(const []); // espera la cola de borrado

        expect(anverso.existsSync(), isFalse);
      },
    );
  }

  test(
    'límite: la app se mató con fotos; el arranque siguiente las borra',
    () async {
      final almacen = AlmacenEnMemoria();
      final selfie = await _foto(dir, 'selfie');
      await FotosDeIdentidad(almacen).anotar([selfie.path]);

      // Otra instancia = otra ejecución: no tiene nada en memoria.
      await FotosDeIdentidad(almacen).borrarTodas();

      expect(selfie.existsSync(), isFalse);
      expect(await almacen.leer('identidad.fotos-en-el-telefono'), isNull);
    },
  );

  test('inválido: un registro corrupto no rompe el arranque', () async {
    final almacen = AlmacenEnMemoria();
    await almacen.guardar('identidad.fotos-en-el-telefono', '{no es json');

    await FotosDeIdentidad(almacen).borrarTodas();

    expect(await almacen.leer('identidad.fotos-en-el-telefono'), isNull);
  });

  test('límite (R-B-16): una foto que no se pudo borrar queda anotada y el '
      'arranque siguiente la reintenta', () async {
    final almacen = AlmacenEnMemoria();
    final trabada = await _foto(dir, 'trabada');
    final fallaUnaVez = FotosDeIdentidad(almacen, (ruta) async => false);
    await fallaUnaVez.anotar([trabada.path]);

    await fallaUnaVez.borrarTodas();
    expect(
      await almacen.leer('identidad.fotos-en-el-telefono'),
      contains('trabada.jpg'),
    );

    await FotosDeIdentidad(almacen).borrarTodas();
    expect(trabada.existsSync(), isFalse);
    expect(await almacen.leer('identidad.fotos-en-el-telefono'), isNull);
  });
}
