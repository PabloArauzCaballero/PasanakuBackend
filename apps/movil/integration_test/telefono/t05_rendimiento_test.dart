// Filas: alta-atlas-sesion-premium H6.S3.M8 · rediseno-bancario H5.S3.M1 · dec3-alta-atlas H1.S1.M8 ·
// dec6-rediseno-resto H1.S1.M7 · dec7-atlas H1.S1.M4 (parte H6.S3.M8).
// CA: perfil sin jank — cuadros medidos con FrameTiming mientras se recorre el héroe, la barra y la cámara.

import '_telefono.dart';

/// Umbral declarado: ≤ 5 % de cuadros lentos (> 16,7 ms) en el recorrido. Supuesto a confirmar con Pablo.
const _maxLentosPct = 5;

void main() {
  recorrido(
    'rendimiento: héroe, barra de pestañas y visor, con cuadros medidos',
    [
      'alta-atlas-sesion-premium/H6.S3.M8',
      'rediseno-bancario/H5.S3.M1',
      'dec3-alta-atlas/H1.S1.M8',
      'dec6-rediseno-resto/H1.S1.M7',
      'dec7-atlas/H1.S1.M4',
    ],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      final resumen = await medirCuadros(() async {
        for (var i = 0; i < 40; i++) {
          await t.pump(const Duration(milliseconds: 100));
        }
        irA(t, '/pasanaku/escanear');
        for (var i = 0; i < 40; i++) {
          await t.pump(const Duration(milliseconds: 100));
        }
        irA(t, '/billetera/inicio');
        for (var i = 0; i < 40; i++) {
          await t.pump(const Duration(milliseconds: 100));
        }
      });
      f.paso('cuadros', detalle: resumen);
      final m = RegExp(r'cuadros=(\d+) lentos=(\d+)').firstMatch(resumen);
      if (m == null || int.parse(m[1]!) == 0) {
        f.falla('no se midieron cuadros');
      } else if (int.parse(m[2]!) * 100 > _maxLentosPct * int.parse(m[1]!)) {
        f.falla('cuadros lentos por encima de $_maxLentosPct %: $resumen');
      }
      await f.captura(t, 'recorrido');
      await exigirManos(
        t,
        f,
        'Verificá que el dispositivo es el declarado (gama media Android o iPhone) y que corrió en modo profile/release.',
      );
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
