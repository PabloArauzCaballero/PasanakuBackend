import 'dart:io';

import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _cuadro = Duration(milliseconds: 16);

/// Costo de UI por cuadro (construir + componer + dibujar en el hilo de la interfaz) medido en
/// el arnés de pruebas: Linux, **modo debug (JIT)**, sin GPU. NO es el perfil de un dispositivo
/// (`flutter run --profile`, H5.S3.M1) y no lo sustituye: el rasterizado y la gama baja quedan
/// sin medir. Sirve de DOBLE declarado (regla 65): detecta una regresión del costo de construir
/// Inicio (capas, listas, animaciones de layout) sin esperar al dispositivo.
class _Medidas {
  _Medidas(this.cuadros);
  final List<double> cuadros; // milisegundos por cuadro

  double get maximo => cuadros.reduce((a, b) => a > b ? a : b);
  double get p95 {
    final o = [...cuadros]..sort();
    return o[((o.length - 1) * 0.95).round()];
  }

  int sobre(double ms) => cuadros.where((c) => c > ms).length;

  @override
  String toString() =>
      '${cuadros.length} cuadros · p95 ${p95.toStringAsFixed(2)} ms · '
      'máx ${maximo.toStringAsFixed(2)} ms · > 16 ms: ${sobre(16)}';
}

Future<_Medidas> _medir(
  WidgetTester t,
  int cuadros, {
  Future<void> Function(int i)? alCuadro,
}) async {
  final ms = <double>[];
  for (var i = 0; i < cuadros; i++) {
    if (alCuadro != null) await alCuadro(i);
    final reloj = Stopwatch()..start();
    await t.pump(_cuadro);
    reloj.stop();
    ms.add(reloj.elapsedMicroseconds / 1000);
  }
  return _Medidas(ms);
}

void _registrar(String nombre, _Medidas m) {
  final destino = Platform.environment['AY_PERFIL'];
  if (destino == null) return;
  File(destino).writeAsStringSync('$nombre: $m\n', mode: FileMode.append);
}

void main() {
  Future<void> montar(WidgetTester t, {bool con40 = false}) async {
    t.view.physicalSize = const Size(412, 915);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    adaptador
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      )
      ..onGet(
        '/billetera/$_cuenta/movimientos',
        (s) => s.reply(200, {
          'cuentaId': _cuenta,
          'movimientos': [
            for (var k = 0; k < (con40 ? 40 : 4); k++)
              {
                'id':
                    '00000000-0000-4000-8000-${k.toString().padLeft(12, '0')}',
                'sentido': k.isEven ? 'DEBITO' : 'CREDITO',
                'monto': {'monto': '${(k + 1) * 10}.00', 'moneda': 'BOB'},
                'saldoDisponiblePosterior': {
                  'monto': '100.00',
                  'moneda': 'BOB',
                },
                'saldoRetenidoPosterior': {'monto': '0.00', 'moneda': 'BOB'},
                'glosa': 'Movimiento sintético $k',
                'registradoEn': '2026-12-01T10:00:00Z',
              },
          ],
        }),
      );
    await t.pumpWidget(
      conApp(const PantallaDeSaldo(cuentaId: _cuenta), dio: dio),
    );
  }

  // Un tope generoso para el modo debug sin GPU: atrapa un costo patológico (layout que se
  // recalcula entero en cada cuadro), no pretende demostrar los 16 ms de un dispositivo.
  const topeDeDebug = 250.0;

  testWidgets('correcto: la entrada de Inicio no tiene cuadros patológicos', (
    t,
  ) async {
    await montar(t);
    final m = await _medir(t, 40);
    _registrar('inicio-entrada', m);
    expect(m.cuadros, hasLength(40));
    expect(m.p95, lessThan(topeDeDebug), reason: '$m');
  });

  testWidgets('límite: desplazar Inicio con 40 movimientos', (t) async {
    await montar(t, con40: true);
    await asentar(t);
    final lista = find.byType(CustomScrollView).first;
    final m = await _medir(
      t,
      45,
      alCuadro: (i) async {
        if (i == 0) {
          await t.fling(lista, const Offset(0, -900), 1500);
        }
      },
    );
    _registrar('inicio-desplazar-40', m);
    expect(m.p95, lessThan(topeDeDebug), reason: '$m');
  });

  testWidgets(
    'inválido: el medidor SÍ detecta un cuadro lento (no es decorativo)',
    (t) async {
      await t.pumpWidget(const MaterialApp(home: _Lento()));
      final m = await _medir(t, 5);
      expect(m.maximo, greaterThan(16), reason: '$m');
      expect(m.sobre(16), greaterThan(0));
    },
  );
}

/// Un widget que gasta a propósito más de un cuadro al construirse, EN CADA cuadro.
class _Lento extends StatefulWidget {
  const _Lento();
  @override
  State<_Lento> createState() => _LentoState();
}

class _LentoState extends State<_Lento> with SingleTickerProviderStateMixin {
  late final _c = AnimationController(
    vsync: this,
    duration: const Duration(seconds: 2),
  )..repeat();

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AnimatedBuilder(
    animation: _c,
    builder: (_, _) {
      final fin = DateTime.now().add(const Duration(milliseconds: 30));
      while (DateTime.now().isBefore(fin)) {}
      return const SizedBox();
    },
  );
}
