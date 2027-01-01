// Ayudas de las pruebas que corren en el emulador de CI (cámara virtual + pila local).
// Reusan el andamiaje de `../telefono/`; ninguna pide manos.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

const _puente = String.fromEnvironment(
  'PUENTE',
  defaultValue: 'http://127.0.0.1:5099',
);

Future<String> codigoDelAutenticador() => _delPuente('totp');

/// El dato sintético que el recorrido no puede saber al compilarse (lo emite la pila después).
Future<String> datoDelPuente() => _delPuente('dato');

Future<String> _delPuente(String ruta) async {
  final cliente = HttpClient();
  try {
    final r = await (await cliente.getUrl(Uri.parse('$_puente/$ruta'))).close();
    return (await r.transform(utf8.decoder).join()).trim();
  } finally {
    cliente.close();
  }
}

/// Un código ya presentado no sirve otra vez: se espera a que el autenticador dé el siguiente.
Future<String> codigoNuevo(WidgetTester t) async {
  final usado = await codigoDelAutenticador();
  final fin = DateTime.now().add(const Duration(seconds: 45));
  var actual = usado;
  while (actual == usado && DateTime.now().isBefore(fin)) {
    await t.pump(const Duration(milliseconds: 500));
    actual = await codigoDelAutenticador();
  }
  return actual;
}

/// Deja correr la pantalla [segundos] (la cámara y las animaciones pintan cuadro a cuadro).
Future<void> dejarPintar(WidgetTester t, {int segundos = 3}) async {
  for (var i = 0; i < segundos * 5; i++) {
    await t.pump(const Duration(milliseconds: 200));
  }
}
