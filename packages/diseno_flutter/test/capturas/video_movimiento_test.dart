import 'dart:io';

import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto_con_rodillo.dart';
import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:aportaya_diseno/moleculas/tipo_de_movimiento.dart';
import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:aportaya_diseno/organismos/lista_de_movimientos.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Evidencia de movimiento del rediseño (H3.S1.M4, H4.S1.M3, H4.S1.M6, H4.S2.M2/M3,
/// H4.S3.M2/M5/M6): cuadros a ~30 cuadros por segundo de cada pieza animada, en claro y oscuro,
/// con movimiento normal y reducido. Un script (`herramientas/cuadros_a_mp4.sh`) los une en MP4.
/// `flutter test test/capturas/video_movimiento_test.dart --update-goldens`
/// NO son goldens de comparación: son cuadros para mirar.
const _raiz =
    '../../../../docs/trabajo/2026-10-21-rediseno-bancario/evidencia/movimiento/cuadros';

/// Ancho del viewport en dp (360, 412 o 640); el alto crece con él. Con 360 los cuadros van sin sufijo.
const _ancho = int.fromEnvironment('ANCHO', defaultValue: 360);
const _tam = Size(_ancho + 0.0, _ancho == 360 ? 640 : 900);
const _sufijoDeAncho = _ancho == 360 ? '' : '-$_ancho';
const _paso = Duration(milliseconds: 33);

Future<void> _fuentes() async {
  Future<void> familia(String nombre, List<String> rutas) async {
    final c = FontLoader(nombre);
    for (final r in rutas) {
      c.addFont(File(r).readAsBytes().then((b) => ByteData.view(b.buffer)));
    }
    await c.load();
  }

  await familia('Bricolage', [
    for (final w in [600, 700, 800]) 'lib/fuentes/Bricolage-$w.ttf',
  ]);
  await familia('Instrument', [
    for (final w in [400, 500, 600]) 'lib/fuentes/Instrument-$w.ttf',
  ]);
  final cache =
      Platform.environment['PUB_CACHE'] ??
      '${Platform.environment['HOME']}/.pub-cache';
  await familia('packages/lucide_icons_flutter/Lucide', [
    '$cache/hosted/pub.dev/lucide_icons_flutter-3.1.20/assets/lucide.ttf',
  ]);
  final sdk = Platform.environment['FLUTTER_ROOT'];
  if (sdk != null) {
    await familia('MaterialIcons', [
      '$sdk/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
    ]);
  }
}

Widget _app(Widget home, Brightness brillo, bool reducido) {
  final base = conTema(home, brillo: brillo, pantallaEntera: true);
  return MediaQuery(
    data: MediaQueryData(size: _tam, disableAnimations: reducido),
    child: base,
  );
}

/// Pieza dentro de un fondo de pantalla, para que el cuadro se lea.
Widget _pantalla(Widget hijo) => Builder(
  builder: (context) => Scaffold(
    body: SafeArea(
      child: Padding(padding: const EdgeInsets.all(Espacio.s4), child: hijo),
    ),
  ),
);

Future<void> _cuadro(WidgetTester t, String dir, int n) => expectLater(
  find.byType(MaterialApp),
  matchesGoldenFile('$_raiz/$dir/${n.toString().padLeft(3, '0')}.png'),
);

/// Avanza `ms` en pasos de ~33 ms y fotografía cada paso.
Future<int> _grabar(WidgetTester t, String dir, int desde, int ms) async {
  var n = desde;
  for (var acum = 0; acum <= ms; acum += _paso.inMilliseconds) {
    await _cuadro(t, dir, n++);
    await t.pump(_paso);
  }
  return n;
}

void main() {
  setUpAll(_fuentes);

  for (final (tema, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    for (final (modo, reducido) in [('normal', false), ('reducido', true)]) {
      final sufijo = '$tema-$modo$_sufijoDeAncho';

      Future<void> montar(WidgetTester t, Widget home) async {
        t.view.physicalSize = _tam;
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        debugDisableShadows = false;
        await t.pumpWidget(_app(home, brillo, reducido));
      }

      testWidgets('barra de pestañas · $sufijo', (t) async {
        Widget barra(int actual) => MediaQuery(
          data: MediaQueryData(size: _tam, disableAnimations: reducido),
          child: conTema(
            Scaffold(
              body: const SizedBox.shrink(),
              bottomNavigationBar: BarraPestanas(
                destinos: const [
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
                    novedades: 2,
                  ),
                  (
                    texto: 'Tienda',
                    icono: IconosDeMarca.tienda,
                    iconoActivo: IconosDeMarca.tienda,
                    novedades: 0,
                  ),
                  (
                    texto: 'Perfil',
                    icono: IconosDeMarca.perfil,
                    iconoActivo: IconosDeMarca.perfil,
                    novedades: 0,
                  ),
                ],
                actual: actual,
                onChanged: (_) {},
                central: (
                  icono: IconosDeMarca.escanear,
                  etiqueta: 'Escanear invitación',
                  alTocar: () {},
                ),
              ),
            ),
            brillo: brillo,
            pantallaEntera: true,
          ),
        );
        t.view.physicalSize = _tam;
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        debugDisableShadows = false;
        await t.pumpWidget(barra(0));
        await t.pumpAndSettle();
        await t.pumpWidget(barra(3));
        await _grabar(t, 'barra-$sufijo', 0, 500);
        debugDisableShadows = true;
      });

      testWidgets('esqueleto brillante · $sufijo', (t) async {
        await montar(
          t,
          _pantalla(
            const EsqueletoBrillante(child: Esqueleto(filas: 5, alto: 24)),
          ),
        );
        await t.pump();
        await _grabar(t, 'esqueleto-$sufijo', 0, 2000);
        debugDisableShadows = true;
      });

      testWidgets('rodillo del monto · $sufijo', (t) async {
        await montar(
          t,
          _pantalla(
            const Center(
              child: MontoConRodillo(monto: '1240.00', moneda: 'BOB'),
            ),
          ),
        );
        await t.pump();
        await t.pump(const Duration(milliseconds: 400));
        await t.pumpWidget(
          _app(
            _pantalla(
              const Center(
                child: MontoConRodillo(monto: '1245.75', moneda: 'BOB'),
              ),
            ),
            brillo,
            reducido,
          ),
        );
        await _grabar(t, 'rodillo-$sufijo', 0, 700);
        debugDisableShadows = true;
      });

      testWidgets('acciones rápidas escalonadas · $sufijo', (t) async {
        await montar(
          t,
          _pantalla(
            Align(
              alignment: Alignment.topCenter,
              child: AccionesRapidas(
                entradaEscalonada: true,
                destacada: 0,
                acciones: [
                  (
                    texto: 'Recargar',
                    icono: IconosDeMarca.recargar,
                    onTap: () {},
                  ),
                  (
                    texto: 'Retirar',
                    icono: IconosDeMarca.retirar,
                    onTap: () {},
                  ),
                  (
                    texto: 'Vales',
                    icono: IconosDeMarca.movimientos,
                    onTap: () {},
                  ),
                  (texto: 'Aportes', icono: IconosDeMarca.grupos, onTap: () {}),
                ],
              ),
            ),
          ),
        );
        await _grabar(t, 'acciones-$sufijo', 0, 600);
        debugDisableShadows = true;
      });

      testWidgets('tarjeta héroe · brillo al tocar · $sufijo', (t) async {
        await montar(
          t,
          _pantalla(
            const Align(
              alignment: Alignment.topCenter,
              child: EncabezadoDeSaldo(
                etiqueta: 'Saldo disponible',
                monto: '1240.00',
                moneda: 'BOB',
                cifras: [
                  (etiqueta: 'Retenido', monto: '150.00'),
                  (etiqueta: 'En pasanakus', monto: '2400.00'),
                ],
              ),
            ),
          ),
        );
        await t.pumpAndSettle();
        // El dedo baja sobre la tarjeta, la recorre de derecha a izquierda y se levanta
        // (H4.S2.M2): con movimiento reducido no debe verse ningún brillo.
        var n = await _grabar(t, 'tarjeta-$sufijo', 0, 200);
        final caja = t.getRect(find.byType(EncabezadoDeSaldo));
        final dedo = await t.startGesture(
          caja.topRight + Offset(-caja.width * 0.2, Espacio.s7 * 1.5),
        );
        n = await _grabar(t, 'tarjeta-$sufijo', n, 200);
        for (var i = 0; i < 6; i++) {
          await dedo.moveBy(Offset(-caja.width * 0.1, Espacio.s2));
          n = await _grabar(t, 'tarjeta-$sufijo', n, 66);
        }
        await dedo.up();
        await _grabar(t, 'tarjeta-$sufijo', n, 300);
        debugDisableShadows = true;
      });

      testWidgets('celebración con confeti · $sufijo', (t) async {
        await montar(
          t,
          _pantalla(
            CelebracionDeExito(
              onCompleto: () {},
              etiqueta: 'Aporte confirmado',
              confeti: true,
            ),
          ),
        );
        await _grabar(t, 'confeti-$sufijo', 0, 1100);
        debugDisableShadows = true;
      });

      testWidgets('transición de pantalla · $sufijo', (t) async {
        late BuildContext ctx;
        t.view.physicalSize = _tam;
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        debugDisableShadows = false;
        // Igual que la raíz de la app (`app_real.dart`): fondo del tema detrás del Navigator.
        await t.pumpWidget(
          MediaQuery(
            data: MediaQueryData(size: _tam, disableAnimations: reducido),
            child: MaterialApp(
              theme: temaDesde(Tokens.claro, Brightness.light),
              darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
              themeMode: brillo == Brightness.dark
                  ? ThemeMode.dark
                  : ThemeMode.light,
              debugShowCheckedModeBanner: false,
              builder: (context, child) => Builder(
                builder: (c) =>
                    ColoredBox(color: Tokens.of(c).bg, child: child),
              ),
              home: Builder(
                builder: (c) {
                  ctx = c;
                  return Scaffold(
                    appBar: AppBar(title: const Text('Inicio')),
                    body: const Center(child: Text('Pantalla de partida')),
                  );
                },
              ),
            ),
          ),
        );
        await t.pump();
        Navigator.of(ctx).push(
          MaterialPageRoute<void>(
            builder: (_) => Scaffold(
              appBar: AppBar(title: const Text('Destino')),
              body: const Center(child: Text('Pantalla que llega')),
            ),
          ),
        );
        await t.pump();
        await _grabar(t, 'transicion-$sufijo', 0, 400);
        debugDisableShadows = true;
      });

      testWidgets('hoja de confirmación · $sufijo', (t) async {
        late BuildContext ctx;
        await montar(
          t,
          Builder(
            builder: (c) {
              ctx = c;
              return const Scaffold(
                body: Center(child: Text('Detrás de la hoja')),
              );
            },
          ),
        );
        await t.pump();
        HojaDeConfirmacion.mostrar<void>(
          ctx,
          hoja: HojaDeConfirmacion(
            titulo: 'Confirmar aporte de Bs 250',
            detalle: const Text('Se debita de tu saldo disponible.'),
            textoConfirmar: 'Confirmar',
            onConfirmar: () {},
            onCancelar: () {},
          ),
        );
        await t.pump();
        var n = await _grabar(t, 'hoja-$sufijo', 0, 500);
        // Arrastre hacia abajo sin soltar: banda elástica y fondo que se aclara.
        final g = await t.startGesture(
          Offset(_ancho / 2, 470.0 + (_tam.height - 640)),
        );
        for (var i = 0; i < 10; i++) {
          await g.moveBy(const Offset(0, 14));
          await t.pump(_paso);
          await _cuadro(t, 'hoja-$sufijo', n++);
        }
        await g.up();
        await t.pump();
        await _grabar(t, 'hoja-$sufijo', n, 400);
        debugDisableShadows = true;
      });

      testWidgets('encabezados de día fijos · $sufijo', (t) async {
        final movs = [
          for (var d = 0; d < 4; d++)
            for (var i = 0; i < 4; i++)
              (
                fechaIso: '2026-09-${(20 - d).toString().padLeft(2, '0')}',
                tipo: i.isEven
                    ? TipoDeMovimiento.aporte
                    : TipoDeMovimiento.recargaQR,
                concepto: i.isEven ? 'Aporte · La Ramada' : 'Recarga por QR',
                monto: i.isEven ? '-250.00' : '500.00',
                saldoCorrido: '1240.00',
                pendiente: false,
              ),
        ];
        await montar(
          t,
          Scaffold(
            body: SafeArea(
              child: ListaDeMovimientos(movimientos: movs, moneda: 'BOB'),
            ),
          ),
        );
        await t.pumpAndSettle();
        var n = 0;
        for (var i = 0; i < 24; i++) {
          await _cuadro(t, 'encabezados-$sufijo', n++);
          await t.drag(
            find.byType(CustomScrollView),
            const Offset(0, -18),
            touchSlopY: 0,
          );
          await t.pump(_paso);
        }
        debugDisableShadows = true;
      });
    }
  }
}
