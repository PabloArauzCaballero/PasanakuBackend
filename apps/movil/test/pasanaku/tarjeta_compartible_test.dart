import 'dart:typed_data';

import 'package:aportaya_diseno/organismos/tarjeta_de_invitacion.dart';
import 'package:aportaya_movil/dominio/puertos/compartir.dart';
import 'package:aportaya_movil/pantallas/pasanaku/compartir_invitacion.dart';
import 'package:aportaya_movil/proveedores/compartir.dart';
import 'package:aportaya_movil/proveedores/imagen_del_qr.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../goldens/cargar_fuentes_de_aplicacion.dart';

/// H7.S2.M2 — la tarjeta de invitación como imagen compartible. Doble declarado del
/// sistema de archivos y de la hoja de compartir; la conversión a PNG es real.
class _Compartir implements Compartir {
  String? ruta;
  @override
  Future<bool> imagen({
    required String ruta,
    required String texto,
    bool porWhatsApp = true,
  }) async {
    this.ruta = ruta;
    return true;
  }

  @override
  Future<bool> porWhatsApp({
    required String telefono,
    required String texto,
  }) async => true;
  @override
  Future<bool> porSms({
    required String telefono,
    required String texto,
  }) async => true;
  @override
  Future<bool> conOtraApp({required String texto}) async => true;
}

class _Arnes extends ConsumerWidget {
  const _Arnes(this.clave, this.alTerminar, {this.conTarjeta = true});
  final GlobalKey clave;
  final ValueChanged<String?> alTerminar;
  final bool conTarjeta;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Column(
    children: [
      if (conTarjeta)
        RepaintBoundary(
          key: clave,
          child: const TarjetaDeInvitacion(
            nombre: 'Del barrio',
            resumen: 'Aporte de Bs 500,00 · mensual · quedan 2 cupos libres',
            enlace: 'https://app.aportaya.example/g/ABC123',
          ),
        ),
      TextButton(
        onPressed: () async => alTerminar(
          await compartirTarjetaDelGrupo(
            ref,
            clave,
            'https://app.aportaya.example/g/ABC123',
            nombre: 'Del barrio',
          ),
        ),
        child: const Text('compartir'),
      ),
    ],
  );
}

Future<(_Compartir, List<Uint8List>, List<String?>)> _montar(
  WidgetTester t, {
  bool guardaFalla = false,
  bool conTarjeta = true,
}) async {
  final compartir = _Compartir();
  final guardadas = <Uint8List>[];
  final avisos = <String?>[];
  final clave = GlobalKey();
  final (:dio, adaptador: _) = dioSimulado();
  await t.pumpWidget(
    conApp(
      Scaffold(
        body: SingleChildScrollView(
          child: _Arnes(clave, avisos.add, conTarjeta: conTarjeta),
        ),
      ),
      dio: dio,
      extra: [
        compartirProvider.overrideWithValue(compartir),
        imagenDeLaTarjetaProvider.overrideWithValue((png) async {
          if (guardaFalla) throw StateError('disco lleno');
          guardadas.add(png);
          return '/cache/compartir/tarjeta-del-grupo.png';
        }),
        imagenDelQrProvider.overrideWithValue(
          (contenido, {titulo}) async => '/cache/compartir/qr-del-grupo.png',
        ),
      ],
    ),
  );
  return (compartir, guardadas, avisos);
}

/// Toca «compartir» y espera por condición (no por tiempo fijo) a que termine: la
/// conversión a PNG corre en el reloj real.
Future<void> _tocar(WidgetTester t, List<String?> avisos) =>
    t.runAsync(() async {
      await t.tap(find.text('compartir'));
      final limite = DateTime.now().add(const Duration(seconds: 10));
      while (avisos.isEmpty && DateTime.now().isBefore(limite)) {
        await Future<void>.delayed(const Duration(milliseconds: 20));
      }
    });

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  testWidgets('correcto: se guarda un PNG de verdad y se comparte esa ruta', (
    t,
  ) async {
    final (compartir, guardadas, avisos) = await _montar(t);
    await _tocar(t, avisos);
    expect(guardadas, hasLength(1));
    // Firma PNG: 89 50 4E 47 0D 0A 1A 0A.
    expect(guardadas.single.sublist(0, 8), [137, 80, 78, 71, 13, 10, 26, 10]);
    expect(guardadas.single.length, greaterThan(1000));
    expect(compartir.ruta, '/cache/compartir/tarjeta-del-grupo.png');
    expect(avisos, [null]);
  });

  testWidgets('límite: sin la tarjeta pintada cae al QR solo', (t) async {
    final (compartir, guardadas, avisos) = await _montar(t, conTarjeta: false);
    await _tocar(t, avisos);
    expect(guardadas, isEmpty);
    expect(compartir.ruta, '/cache/compartir/qr-del-grupo.png');
    expect(avisos, [null]);
  });

  testWidgets('inválido: si guardar la imagen falla, también cae al QR solo', (
    t,
  ) async {
    final (compartir, guardadas, avisos) = await _montar(t, guardaFalla: true);
    await _tocar(t, avisos);
    expect(guardadas, isEmpty);
    expect(compartir.ruta, '/cache/compartir/qr-del-grupo.png');
    expect(avisos, [null]);
  });

  for (final brillo in [Brightness.light, Brightness.dark]) {
    final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
    testWidgets('golden: la tarjeta con resumen · $tema · 412 dp', (t) async {
      t.view.physicalSize = const Size(412, 700);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final (:dio, adaptador: _) = dioSimulado();
      await t.pumpWidget(
        conApp(
          const Scaffold(
            body: Padding(
              padding: EdgeInsets.all(16),
              child: TarjetaDeInvitacion(
                nombre: 'Del barrio',
                resumen:
                    'Aporte de Bs 500,00 · mensual · quedan 2 cupos libres',
                enlace: 'https://app.aportaya.example/g/ABC123',
              ),
            ),
          ),
          dio: dio,
          brillo: brillo,
        ),
      );
      await expectLater(
        find.byType(TarjetaDeInvitacion),
        matchesGoldenFile(
          '../goldens/goldens/h7-s2-m2-tarjeta-resumen-$tema.png',
        ),
      );
    });
  }
}
