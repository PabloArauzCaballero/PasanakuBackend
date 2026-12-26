/// CU-189 / ADR-090 · Qué se cuenta de un error de la app, y qué no.
///
/// El **mensaje** del error no sale nunca de acá: «no se encontró a Ana» es un mensaje válido.
/// Salen la clase del error, la pantalla sin identificadores y los pasos del código. El servidor
/// limpia otra vez. Es el equivalente Dart de `registro-de-errores.ts` de dominio-cliente: puro, la
/// red y la espera las pone `registro_de_errores.dart`.
library;

import 'dart:async';

import 'package:flutter/foundation.dart';

import 'errores.dart';

/// Lo que viaja, con los nombres del contrato (`EntradaErrorDeCliente`).
class ErrorParaRegistrar {
  ErrorParaRegistrar({
    required this.tipo,
    required this.pantalla,
    required this.pasos,
    this.codigo,
    this.correlacion,
  });

  final String tipo;
  final String pantalla;
  final List<String> pasos;
  final String? codigo;
  final String? correlacion;
  int veces = 1;

  String get clave =>
      [tipo, codigo, pantalla, pasos.isEmpty ? '' : pasos.first].join('|');

  Map<String, Object> aJson({
    required String superficie,
    required String version,
    required String plataforma,
    required String sesionId,
  }) => {
    'superficie': superficie,
    'version': version,
    'plataforma': plataforma,
    'sesionId': sesionId,
    'pantalla': pantalla,
    'tipo': tipo,
    'codigo': ?codigo,
    'correlacion': ?correlacion,
    'pasos': pasos,
    'veces': veces,
  };
}

final RegExp _palabra = RegExp(r'^[a-z]+(-[a-z]+)*$');

/// `/grupos/3fa8…/turnos?x=1` → `/grupos/:id/turnos`: solo queda lo que es una palabra de la ruta.
String pantallaSinDatos(String ruta) {
  final tramos = ruta
      .split(RegExp('[?#]'))
      .first
      .split('/')
      .where((t) => t.isNotEmpty)
      .take(8)
      .map((t) => t.length <= 40 && _palabra.hasMatch(t) ? t : ':id');
  return '/${tramos.join('/')}';
}

/// `#0      Clase.metodo (package:app/archivo.dart:10:5)`, la pila de Dart en un teléfono.
final RegExp _pasoDart = RegExp(r'^#\d+\s+(.+) \((\S+?):(\d+)(?::(\d+))?\)$');

/// `at fn (url:1:2)` y `fn@url:1:2`, las de un navegador.
final RegExp _pasoChromium = RegExp(
  r'^\s*at (?:(\S+) (?:\[as \S+\] )?\()?(\S+?):(\d+):(\d+)\)?$',
);
final RegExp _pasoFirefox = RegExp(r'^([^@\s]*)@(\S+?):(\d+):(\d+)$');

const int _maximoDePasos = 8;

/// Los pasos del código, como `función (archivo:línea:columna)`. Lo que no tiene esa forma se tira.
List<String> pasosDe(StackTrace? pila) {
  final pasos = <String>[];
  for (final linea in (pila?.toString() ?? '').split('\n')) {
    final m =
        _pasoDart.firstMatch(linea) ??
        _pasoChromium.firstMatch(linea) ??
        _pasoFirefox.firstMatch(linea);
    if (m == null) continue;
    final archivo = m[2]!.split(RegExp('[?#]')).first.split('/').last;
    if (!RegExp(r'^[A-Za-z0-9_.-]{1,100}$').hasMatch(archivo)) continue;
    final funcion = (m[1] ?? '')
        .replaceAll('<anonymous closure>', '<anonimo>')
        .replaceAll(' ', '.');
    final conNombre = RegExp(
      r'^[A-Za-z0-9_$.<>\[\]-]{1,80}$',
    ).hasMatch(funcion);
    final columna = m[4] == null ? '' : ':${m[4]}';
    pasos.add('${conNombre ? funcion : 'anonimo'} ($archivo:${m[3]}$columna)');
    if (pasos.length == _maximoDePasos) break;
  }
  return pasos;
}

/// La clase del error. En la web compilada `runtimeType` sale abreviado y cambia en cada build, así
/// que las conocidas se nombran a mano; de una desconocida se dice eso y no un nombre que no sirve.
String claseDe(Object error) {
  final conocida = switch (error) {
    ErrorDeApi() => 'ErrorDeApi',
    ErrorDeRed() => 'ErrorDeRed',
    FlutterError() => 'FlutterError',
    AssertionError() => 'AssertionError',
    TimeoutException() => 'TimeoutException',
    FormatException() => 'FormatException',
    RangeError() => 'RangeError',
    ArgumentError() => 'ArgumentError',
    StateError() => 'StateError',
    UnsupportedError() => 'UnsupportedError',
    NoSuchMethodError() => 'NoSuchMethodError',
    TypeError() => 'TypeError',
    _ => null,
  };
  if (conocida != null) return conocida;
  final nombre = '${error.runtimeType}';
  return RegExp(r'^[A-Za-z_$][A-Za-z0-9_$.<>]{0,79}$').hasMatch(nombre)
      ? nombre
      : 'ErrorSinClase';
}

ErrorParaRegistrar describirError(
  Object error,
  StackTrace? pila,
  String ruta,
) => ErrorParaRegistrar(
  tipo: claseDe(error),
  pantalla: pantallaSinDatos(ruta),
  pasos: pasosDe(pila),
  codigo: _siTieneForma(
    error is ErrorDeApi ? error.codigo : null,
    r'^AP-[A-Z0-9-]{2,17}$',
  ),
  correlacion: _siTieneForma(
    error is ErrorDeApi ? error.trazaId : null,
    r'^[0-9a-fA-F-]{16,36}$',
  ),
);

String? _siTieneForma(String? valor, String forma) =>
    valor != null && RegExp(forma).hasMatch(valor) ? valor : null;
