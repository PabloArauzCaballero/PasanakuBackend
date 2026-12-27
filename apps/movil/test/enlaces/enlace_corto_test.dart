import 'dart:io';

import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/navegacion/enlace_corto.dart';
import 'package:aportaya_movil/navegacion/enlaces_profundos.dart';
import 'package:aportaya_movil/navegacion/lectura_de_qr.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const codigo = 'Ab3dEf7hJk';
  const web = 'app.ejemplo.test';

  test('CU-188 · /e/ y /q/ abren la pantalla que los resuelve', () {
    expect(
      rutaInternaDesde(Uri.parse('https://$web/e/$codigo')),
      '/enlace/e/$codigo',
    );
    expect(
      rutaInternaDesde(Uri.parse('https://$web/q/$codigo')),
      '/enlace/q/$codigo',
    );
    expect(accesoDe('/enlace/q/$codigo'), AccesoDeRuta.publica);
  });

  test('CU-188 · un código mal formado no entra', () {
    for (final mala in [
      'e/corto',
      'e/${codigo}x',
      'x/$codigo',
      'e/Ab3dEf7hJ0',
    ]) {
      expect(rutaDeEnlaceCorto(Uri.parse('https://$web/$mala')), isNull);
    }
  });

  test('CU-188 · un destino propio es una pantalla de la app', () {
    String? propia(String destino) =>
        rutaPropiaDe(Uri.parse(destino), hostDeLaWeb: web);
    expect(
      propia('https://$web/#/pasanaku/unirse/abc.def'),
      '/pasanaku/unirse/abc.def',
    );
    expect(propia('aportaya://billetera'), '/billetera/inicio');
  });

  test('CU-188 · un destino ajeno va al navegador', () {
    for (final ajeno in [
      'https://otro.ejemplo.test/#/pasanaku/unirse/abc.def',
      'https://$web/promo',
      'https://$web/#/ruta-que-no-existe',
      'https://$web/#/billetera/inicio/../../x',
    ]) {
      expect(
        rutaPropiaDe(Uri.parse(ajeno), hostDeLaWeb: web),
        isNull,
        reason: ajeno,
      );
    }
  });

  test('CU-188 · el escáner de la app no acepta un QR de enlace corto', () {
    expect(
      rutaDeInvitacionDesdeQr('https://$web/q/$codigo', appWeb: 'https://$web'),
      isNull,
    );
  });

  test('CU-188 · Android declara /e/ y /q/ con el dominio como variable', () {
    final manifiesto = File(
      'android/app/src/main/AndroidManifest.xml',
    ).readAsStringSync();
    for (final camino in ['/e/', '/q/']) {
      expect(manifiesto, contains('android:pathPrefix="$camino"'));
    }
    expect(manifiesto, contains(r'android:host="${hostDeEnlaces}"'));
  });

  test('CU-188 · el permiso de iPhone está listo y el dominio es variable', () {
    expect(
      File('ios/Runner/RunnerConEnlaces.entitlements').readAsStringSync(),
      contains(r'applinks:$(DOMINIO_DE_ENLACES)'),
    );
  });
}
