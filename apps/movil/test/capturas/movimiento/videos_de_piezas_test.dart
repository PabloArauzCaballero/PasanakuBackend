@Tags(['capturas'])
library;

import 'dart:async';

import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/rodillo_de_cifras.dart';
import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/atomos/heroe_de_texto.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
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

/// H5.S2.M3: la tarjeta del grupo (su nombre) y el detalle, con el nombre que viaja de una a
/// otro (`HeroeDeTexto` + `PantallaConCabecera(heroe:)`), con la misma etiqueta que la app.
class _OrigenDelHeroe extends StatelessWidget {
  const _OrigenDelHeroe();

  static const _etiqueta = 'grupo-video';
  static const _nombre = 'Pasanaku de la oficina';

  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Tus grupos',
              style: Theme.of(context).textTheme.headlineSmall,
            ),
            const SizedBox(height: 16),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    HeroeDeTexto(
                      etiqueta: _etiqueta,
                      texto: _nombre,
                      // El mismo estilo que la tarjeta real (`TarjetaDeMiGrupo`): `Tipo.titulo3` del sistema.
                      estilo: Tipo.titulo3.copyWith(
                        color: Tokens.of(context).text,
                      ),
                    ),
                    const SizedBox(height: 8),
                    TextButton(
                      onPressed: () => Navigator.of(context).push(
                        MaterialPageRoute<void>(
                          builder: (_) => const Scaffold(
                            body: PantallaConCabecera(
                              titulo: _nombre,
                              heroe: _etiqueta,
                              cuerpo: SizedBox.expand(),
                            ),
                          ),
                        ),
                      ),
                      child: const Text('Abrir el grupo'),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    ),
  );
}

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

      testWidgets('video heroe del grupo · $tema · $modo', (t) async {
        const tam = Size(360, 640);
        // La ruta que se empuja cuelga del `Navigator`, por encima del `home`: un MediaQuery
        // dentro del `home` no la alcanza. Con la señal de plataforma sí (como en un teléfono).
        if (reducido) {
          t.platformDispatcher.accessibilityFeaturesTestValue =
              const FakeAccessibilityFeatures(disableAnimations: true);
          addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
        }
        await _montar(t, const _OrigenDelHeroe(), brillo, tam);
        await t.pumpAndSettle();
        await grabarVideo(
          t,
          nombre: 'heroe-del-grupo__${modo}__$tema',
          duracion: const Duration(milliseconds: 700),
          antes: () async {
            await t.tap(find.text('Abrir el grupo'));
          },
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
          duracion: const Duration(milliseconds: 3200),
          alCuadro: (i) async {
            // 0–0,8 s: tira con el dedo (el rebote lo reduce a la mitad); 0,9 s: suelta;
            // 2,3 s: llega la respuesta y el indicador se cierra.
            if (i > 0 && i <= 24) await dedo.moveBy(const Offset(0, 12));
            if (i == 27) await dedo.up();
            if (i == 70 && !espera.isCompleted) espera.complete();
          },
        );
      });

      testWidgets('video exito de aporte · $tema · $modo', (t) async {
        const tam = Size(360, 420);
        await _montar(
          t,
          _conMovimiento(
            reducido,
            Scaffold(
              body: Center(
                child: CelebracionDeExito(
                  etiqueta: 'Aporte confirmado',
                  confeti: true,
                  onCompleto: () {},
                ),
              ),
            ),
          ),
          brillo,
          tam,
        );
        await grabarVideo(
          t,
          nombre: 'exito-de-aporte__${modo}__$tema',
          duracion: const Duration(milliseconds: 1800),
        );
      });

      testWidgets('video hoja con gesto · $tema · $modo', (t) async {
        const tam = Size(360, 640);
        await _montar(
          t,
          // La hoja es una ruta del Navigator: cuelga del MaterialApp, no de este árbol, así que
          // «reducir movimiento» se simula en la plataforma, como lo ve la app real.
          Scaffold(
            body: Builder(
              builder: (c) => Center(
                child: FilledButton(
                  onPressed: () => HojaDeConfirmacion.mostrar(
                    c,
                    hoja: HojaDeConfirmacion(
                      titulo: 'Confirmar aporte',
                      detalle: const Text(
                        'Aportás Bs 150,00 al grupo Vecinos.',
                      ),
                      textoConfirmar: 'Aportar',
                      onConfirmar: () {},
                      onCancelar: () {},
                    ),
                  ),
                  child: const Text('Abrir hoja'),
                ),
              ),
            ),
          ),
          brillo,
          tam,
        );
        t.platformDispatcher.accessibilityFeaturesTestValue =
            FakeAccessibilityFeatures(disableAnimations: reducido);
        addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
        await t.pumpAndSettle();
        await t.tap(find.text('Abrir hoja'));
        // El video arranca con la hoja entrando (cuadro 0 = recién tocado).
        late TestGesture dedo;
        await grabarVideo(
          t,
          nombre: 'hoja-con-gesto__${modo}__$tema',
          duracion: const Duration(milliseconds: 3600),
          alCuadro: (i) async {
            // 0–0,6 s entra; 0,7–1,1 s arrastra poco; 1,2 s suelta (vuelve); 1,6–2,1 s
            // arrastra hasta pasar el umbral y 2,2 s suelta (se cierra).
            if (i == 21) {
              dedo = await t.startGesture(
                t.getCenter(find.text('Confirmar aporte')),
              );
            }
            if (i > 21 && i <= 33) await dedo.moveBy(const Offset(0, 5));
            if (i == 36) await dedo.up();
            if (i == 52) {
              dedo = await t.startGesture(
                t.getCenter(find.text('Confirmar aporte')),
              );
            }
            if (i > 52 && i <= 66) await dedo.moveBy(const Offset(0, 14));
            if (i == 69) await dedo.up();
          },
        );
      });
    }
  }
}
