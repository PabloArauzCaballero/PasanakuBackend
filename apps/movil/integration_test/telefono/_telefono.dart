// Andamiaje común de las pruebas «en teléfono» (dec11 lote15).
//
// Cada prueba de esta carpeta corre en un dispositivo real (`flutter test integration_test/telefono/<archivo> -d <id>`)
// y NO cierra por sí sola ninguna fila de dispositivo: emite líneas `FILA|<id>|<estado>|<detalle>` que
// `scripts/verificar_en_telefono.sh` convierte en `evidencia/<fila>.txt`. Los pasos que exigen manos
// (cámara, Face ID, escanear un QR) se piden en pantalla y esperan la confirmación de la persona.
//
// Privacidad (regla 90.2): jamás se imprime teléfono, clave, TOTP, código de invitación ni URL con secreto.
import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/pantallas/billetera/cuerpo_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:integration_test/integration_test.dart';

/// Puente local en memoria (`scripts/puente_telefono.py`). Android lo alcanza con `adb reverse`;
/// iOS, por la IP de la Mac (`--dart-define=PUENTE=http://<ip>:5099`).
const _puente = String.fromEnvironment(
  'PUENTE',
  defaultValue: 'http://127.0.0.1:5099',
);

/// Cuántos segundos espera una confirmación humana antes de marcar el paso como FAIL.
const _esperaHumana = int.fromEnvironment('ESPERA_HUMANA', defaultValue: 300);

IntegrationTestWidgetsFlutterBinding iniciar() =>
    IntegrationTestWidgetsFlutterBinding.ensureInitialized();

/// Registro de una fila: acumula pasos y escribe el veredicto literal.
class Fila {
  Fila(this.id) : _t0 = Stopwatch()..start();
  final String id;
  final Stopwatch _t0;
  final List<String> _fallos = [];

  /// Fila que declara compartir el recorrido de la primera: hereda sus fallos al cerrar (sin esto saldría PASS
  /// aunque el recorrido común hubiera fallado).
  bool _comparte = false;

  void paso(String nombre, {String detalle = ''}) {
    if (nombre == 'comparte-recorrido-con') _comparte = true;
    _linea('PASO', '$nombre ${_t0.elapsedMilliseconds} ms $detalle'.trim());
  }

  void heredarDe(Fila origen) {
    if (_comparte) {
      _fallos.addAll(origen._fallos.where((m) => !_fallos.contains(m)));
    }
  }

  void falla(String motivo) {
    _fallos.add(motivo);
    _linea('PASO', 'FALLA: $motivo');
  }

  /// Veredicto de la fila. «PASS» solo si no hubo fallos; nunca se usa HECHO aquí (lo decide Pablo).
  void cerrar() => _linea(
    _fallos.isEmpty ? 'PASS' : 'FAIL',
    _fallos.isEmpty ? 'sin fallos' : _fallos.join(' | '),
  );

  void _linea(String estado, String detalle) {
    // ignore: avoid_print
    print('FILA|$id|$estado|${detalle.replaceAll('\n', ' ')}');
  }

  /// Pide a la persona una captura al script anfitrión (adb/devicectl) y da tiempo a que ocurra.
  Future<void> captura(WidgetTester t, String nombre) async {
    for (var i = 0; i < 6; i++) {
      await t.pump(const Duration(milliseconds: 150));
    }
    // ignore: avoid_print
    print('CAPTURA|$id|$nombre');
    try {
      await _pedir('/foto/${_limpio(id)}-${_limpio(nombre)}');
    } on Object {
      // Sin puente (p. ej. iOS sin red local): el script hace la captura por su cuenta al ver la marca.
    }
    await t.pump(const Duration(seconds: 1));
  }
}

String _limpio(String s) =>
    s.toLowerCase().replaceAll(RegExp(r'[^a-z0-9]+'), '-');

Future<String> _pedir(String ruta) async {
  final cliente = HttpClient()..connectionTimeout = const Duration(seconds: 5);
  try {
    final r = await (await cliente.getUrl(Uri.parse('$_puente$ruta'))).close();
    return await r.transform(utf8.decoder).join();
  } finally {
    cliente.close();
  }
}

Future<void> esperar(WidgetTester t, Finder f, {int segundos = 40}) async {
  final fin = DateTime.now().add(Duration(seconds: segundos));
  while (DateTime.now().isBefore(fin)) {
    await t.pump(const Duration(milliseconds: 200));
    if (f.evaluate().isNotEmpty) return;
  }
  throw TestFailure('No apareció $f en $segundos s');
}

Future<void> tocar(WidgetTester t, Finder f) async {
  await esperar(t, f);
  await t.ensureVisible(f.first);
  await t.pump(const Duration(milliseconds: 300));
  await t.tap(f.first);
  await t.pump(const Duration(milliseconds: 300));
}

Future<void> montar(WidgetTester t, {String? inicial}) async {
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      child: AppAportaYa(inicial: inicial),
    ),
  );
  for (var i = 0; i < 15; i++) {
    await t.pump(const Duration(milliseconds: 200));
  }
}

/// Entra con la cuenta SINTÉTICA que sirve el puente (en memoria; nada se imprime).
Future<void> entrar(WidgetTester t) async {
  final cuenta = jsonDecode(await _pedir('/cuenta')) as Map<String, dynamic>;
  // Sin el teclado simulado, `enterText` solo llega en debug: en profile Flutter descarta el texto en silencio.
  t.testTextInput.register();
  await montar(t, inicial: '/ingreso');
  await esperar(t, find.byKey(const Key('pantalla-de-ingreso')));
  if (find.byKey(const Key('campo-correo-de-ingreso')).evaluate().isNotEmpty) {
    await tocar(t, find.text(TextosIdentidad.sesionUsarCelular));
  }
  await esperar(t, find.text('+591'));
  final campos = find.byType(EditableText);
  await t.enterText(campos.at(0), cuenta['telefono'] as String);
  await t.enterText(campos.at(1), cuenta['clave'] as String);
  await t.pump(const Duration(milliseconds: 300));
  await tocar(t, find.widgetWithText(InkWell, TextosIdentidad.ingresar));
  final fin = DateTime.now().add(const Duration(seconds: 40));
  // Solo existe con cuenta y saldo cargados: el título se dibuja aunque fallen.
  final inicio = find.byType(CuerpoDeSaldo);
  while (inicio.evaluate().isEmpty &&
      find.byType(CampoOTP).evaluate().isEmpty &&
      DateTime.now().isBefore(fin)) {
    await t.pump(const Duration(milliseconds: 200));
  }
  if (inicio.evaluate().isEmpty && find.byType(CampoOTP).evaluate().isEmpty) {
    // Diagnóstico (dec11 lote21, H1.S2.M2): en profile no hay otro rastro de en qué pantalla quedó el login.
    // Solo textos de la interfaz (nunca el contenido de un campo editable).
    final textos = t
        .widgetList<Text>(find.byType(Text))
        .map((w) => w.data ?? '')
        .where((x) => x.isNotEmpty)
        .take(12)
        .join(' / ');
    // ignore: avoid_print
    print('PASO|login-sin-billetera|textos visibles: $textos');
  }
  if (find.byType(CampoOTP).evaluate().isNotEmpty) {
    await t.enterText(
      find.descendant(
        of: find.byType(CampoOTP),
        matching: find.byType(EditableText),
      ),
      await _pedir('/totp'),
    );
    await t.pump(const Duration(milliseconds: 500));
    if (find.text(TextosIdentidad.confirmarMfa).evaluate().isNotEmpty) {
      await t.tap(find.text(TextosIdentidad.confirmarMfa));
    }
  }
  await esperar(t, inicio);
  t.testTextInput.unregister();
  if (find.text('Dejar el tutorial').evaluate().isNotEmpty) {
    await tocar(t, find.text('Dejar el tutorial'));
  }
}

void irA(WidgetTester t, String ruta) {
  final ctx = t.element(find.byType(Navigator).first);
  GoRouter.of(ctx).go(ruta);
}

/// Pide manos: muestra [instruccion] en un diálogo y espera «Listo» (true) o «No pude» (false).
/// Si nadie responde en [_esperaHumana] s devuelve false (el paso queda FAIL, nunca PASS por omisión).
Future<bool> pedirManos(WidgetTester t, Fila fila, String instruccion) async {
  // ignore: avoid_print
  print('MANOS|${fila.id}|$instruccion');
  bool? respuesta;
  BuildContext? ctxDialogo;
  final ctx = t.element(find.byType(Navigator).first);
  unawaited(
    showDialog<void>(
      context: ctx,
      barrierDismissible: false,
      builder: (c) {
        ctxDialogo = c;
        return AlertDialog(
          title: const Text('Paso con las manos'),
          content: Text(instruccion),
          actions: [
            TextButton(
              key: const Key('manos-no'),
              onPressed: () {
                respuesta = false;
                Navigator.of(c).pop();
              },
              child: const Text('No pude'),
            ),
            FilledButton(
              key: const Key('manos-listo'),
              onPressed: () {
                respuesta = true;
                Navigator.of(c).pop();
              },
              child: const Text('Listo, lo hice'),
            ),
          ],
        );
      },
    ),
  );
  final fin = DateTime.now().add(const Duration(seconds: _esperaHumana));
  var vuelta = 0;
  while (respuesta == null && DateTime.now().isBefore(fin)) {
    await t.pump(const Duration(milliseconds: 250));
    // Sin manos sobre la pantalla (simulador o emulador, D38): quien opera responde por el puente.
    if (++vuelta % 4 == 0) {
      final r = (await _pedir('/manos')).trim();
      if (r == 'listo' || r == 'no') {
        // Se cierra el diálogo sin tocar la pantalla: el candado puede estar encima y es justo lo que se
        // va a mirar después (tocar «Listo» exigiría desbloquear antes y arruinaría la comprobación).
        respuesta = r == 'listo';
        final c = ctxDialogo;
        if (c != null && c.mounted) Navigator.of(c).pop();
        await t.pump(const Duration(milliseconds: 300));
      }
    }
  }
  if (respuesta == null &&
      find.byKey(const Key('manos-no')).evaluate().isNotEmpty) {
    await t.tap(find.byKey(const Key('manos-no')).last);
    await t.pump(const Duration(milliseconds: 300));
  }
  final ok = respuesta ?? false;
  fila.paso('manos', detalle: ok ? 'confirmado' : 'NO confirmado');
  return ok;
}

/// Pide manos y, si la persona no confirma, registra FAIL.
Future<void> exigirManos(WidgetTester t, Fila fila, String instruccion) async {
  if (!await pedirManos(t, fila, instruccion)) {
    fila.falla('paso manual no confirmado: $instruccion');
  }
}

/// Mide cuadros mientras corre [accion]: total, lentos (>16,7 ms de build o raster) y p90/p99 (ms).
Future<String> medirCuadros(Future<void> Function() accion) async {
  final build = <int>[];
  final raster = <int>[];
  void cb(List<FrameTiming> l) {
    for (final f in l) {
      build.add(f.buildDuration.inMicroseconds);
      raster.add(f.rasterDuration.inMicroseconds);
    }
  }

  SchedulerBinding.instance.addTimingsCallback(cb);
  try {
    await accion();
    await Future<void>.delayed(const Duration(milliseconds: 500));
  } finally {
    SchedulerBinding.instance.removeTimingsCallback(cb);
  }
  if (build.isEmpty) return 'cuadros=0';
  int pct(List<int> v, double p) {
    final s = [...v]..sort();
    return s[((s.length - 1) * p).round()];
  }

  final lentos = [
    for (var i = 0; i < build.length; i++)
      if (build[i] > 16700 || raster[i] > 16700) 1,
  ].length;
  String ms(int us) => (us / 1000).toStringAsFixed(1);
  return 'cuadros=${build.length} lentos=$lentos build_p90=${ms(pct(build, .9))}ms build_p99=${ms(pct(build, .99))}ms '
      'raster_p90=${ms(pct(raster, .9))}ms raster_p99=${ms(pct(raster, .99))}ms';
}

/// Textos visibles (hasta 25) para diagnosticar sin imprimir datos.
List<String> textosVisibles() => find
    .byType(Text)
    .evaluate()
    .map((e) => (e.widget as Text).data)
    .whereType<String>()
    .take(25)
    .toList();

/// Corre [cuerpo] una vez y reparte el veredicto a todas las [filas] que comparten la comprobación.
/// Una excepción cuenta como FAIL con su mensaje (recortado; nunca el árbol completo).
void recorrido(
  String nombre,
  List<String> filas,
  Future<void> Function(WidgetTester t, List<Fila> filas) cuerpo,
) {
  iniciar();
  testWidgets(nombre, (t) async {
    final registros = [for (final f in filas) Fila(f)];
    try {
      await cuerpo(t, registros);
    } on Object catch (e) {
      final msg = e.toString().split('\n').first;
      for (final r in registros) {
        r.falla('excepción: ${msg.length > 160 ? msg.substring(0, 160) : msg}');
      }
    } finally {
      for (final r in registros.skip(1)) {
        r.heredarDe(registros.first);
      }
      for (final r in registros) {
        r.cerrar();
      }
    }
  }, timeout: const Timeout(Duration(minutes: 20)));
}
