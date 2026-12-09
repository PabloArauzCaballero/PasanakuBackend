@Tags(['capturas'])
library;

import 'dart:async';

import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/rodillo_de_cifras.dart';
import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../ayudas_de_captura.dart';
import '../ayudas_de_video.dart';
import '../../comun.dart';

/// Videos MP4 de las piezas de movimiento de H5 (normal y con «reducir movimiento», claro y
/// oscuro): `AY_VIDEOS=<carpeta> flutter test test/capturas/movimiento/videos_de_piezas_test.dart`.
const _temas = [('claro', Brightness.light), ('oscuro', Brightness.dark)];

Future<void> _montar(
  WidgetTester t,
  Widget w,
  Brightness brillo,
  Size tam,
) async {
  await montarParaCaptura(
    t,
    w,
    dioSimulado().dio,
    brillo,
    tam,
    escalaDeTexto: 1,
  );
  t.view.devicePixelRatio = 2;
  t.view.physicalSize = tam * 2;
}

Widget _conMovimiento(bool reducido, Widget hijo) => Builder(
  builder: (c) => MediaQuery(
    data: MediaQuery.of(c).copyWith(disableAnimations: reducido),
    child: hijo,
  ),
);

const _destinos = [
  (
    texto: 'Inicio',
    icono: IconosDeMarca.inicio,
    iconoActivo: IconosDeMarca.inicio,
    novedades: 0,
  ),
  (
    texto: 'Grupos',
    icono: IconosDeMarca.grupos,
    iconoActivo: IconosDeMarca.grupos,
    novedades: 0,
  ),
  (
    texto: 'Movimientos',
    icono: IconosDeMarca.movimientos,
    iconoActivo: IconosDeMarca.movimientos,
    novedades: 0,
  ),
  (
    texto: 'Perfil',
    icono: IconosDeMarca.perfil,
    iconoActivo: IconosDeMarca.perfil,
    novedades: 0,
  ),
];

void main() {
  setUpAll(cargarFuentesReales);

  for (final (tema, brillo) in _temas) {
    for (final reducido in [false, true]) {
      final modo = reducido ? 'reducido' : 'normal';

      testWidgets('video rodillo · $tema · $modo', (t) async {
        const tam = Size(360, 160);
        final monto = ValueNotifier('1240.50');
        await _montar(
          t,
          _conMovimiento(
            reducido,
            Scaffold(
              body: Center(
                child: ValueListenableBuilder<String>(
                  valueListenable: monto,
                  builder: (c, v, _) => RodilloDeCifras(
                    monto: v,
                    moneda: 'BOB',
                    etiqueta: 'Saldo disponible',
                    estilo: Theme.of(c).textTheme.displaySmall,
                  ),
                ),
              ),
            ),
          ),
          brillo,
          tam,
        );
        await t.pumpAndSettle();
        await grabarVideo(
          t,
          nombre: 'rodillo__${modo}__$tema',
          duracion: const Duration(milliseconds: 900),
          antes: () async => monto.value = '1258.75',
        );
      });

      testWidgets('video barra · $tema · $modo', (t) async {
        const tam = Size(360, 120);
        final actual = ValueNotifier(0);
        await _montar(
          t,
          _conMovimiento(
            reducido,
            ValueListenableBuilder<int>(
              valueListenable: actual,
              builder: (c, v, _) => Scaffold(
                body: const SizedBox.shrink(),
                bottomNavigationBar: BarraPestanas(
                  destinos: _destinos,
                  actual: v,
                  onChanged: (i) => actual.value = i,
                  central: (
                    icono: IconosDeMarca.escanear,
                    etiqueta: 'Escanear invitación',
                    alTocar: () {},
                  ),
                ),
              ),
            ),
          ),
          brillo,
          tam,
        );
        await t.pumpAndSettle();
        await grabarVideo(
          t,
          nombre: 'barra__${modo}__$tema',
          duracion: const Duration(milliseconds: 1500),
          alCuadro: (i) async {
            // Inicio → Perfil, y a mitad de camino (cuadro 15) se cambia de idea: Grupos.
            if (i == 2) actual.value = 3;
            if (i == 12) actual.value = 1;
            if (i == 30) actual.value = 2;
          },
        );
      });

      testWidgets('video refresco · $tema · $modo', (t) async {
        const tam = Size(360, 420);
        final espera = Completer<void>();
        await _montar(
          t,
          _conMovimiento(
            reducido,
            Scaffold(
              body: CustomScrollView(
                physics: const AlwaysScrollableScrollPhysics(
                  parent: BouncingScrollPhysics(),
                ),
                slivers: [
                  RefrescoDeMarca(alRefrescar: () => espera.future),
                  SliverList.list(
                    children: [
                      for (var i = 0; i < 12; i++)
                        ListTile(title: Text('Movimiento de prueba ${i + 1}')),
                    ],
                  ),
                ],
              ),
            ),
          ),
          brillo,
          tam,
        );
        await t.pumpAndSettle();
        final dedo = await t.startGesture(const Offset(180, 200));
        await grabarVideo(
          t,
          nombre: 'refresco__${modo}__$tema',
          duracion: const Duration(milliseconds: 2400),
          alCuadro: (i) async {
            // 0–0,6 s: tira con el dedo; 0,6–0,9 s: suelta; 1,8 s: llega la respuesta.
            if (i > 0 && i <= 18) await dedo.moveBy(const Offset(0, 6));
            if (i == 20) await dedo.up();
            if (i == 54 && !espera.isCompleted) espera.complete();
          },
        );
      });
    }
  }
}
