import 'package:aportaya_diseno/atomos/titulo_entero.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Con la letra del sistema al doble, «Notificaciones», «Guardados» y «Movimientos» se
/// partían por el medio de la palabra.
void main() {
  /// En cuántos renglones cae [palabra], en el título más grande que la muestra.
  int renglones(WidgetTester t, String palabra) {
    final parrafo = t
        .renderObjectList<RenderParagraph>(find.text(palabra))
        .reduce((a, b) => a.size.height >= b.size.height ? a : b);
    final cajas = parrafo.getBoxesForSelection(
      TextSelection(baseOffset: 0, extentOffset: palabra.length),
    );
    return {for (final c in cajas) c.top.round()}.length;
  }

  void pantalla(WidgetTester t) {
    // La tipografía de prueba mide el doble que la real: 420 acá equivale a unos 210.
    t.view.physicalSize = const Size(420, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
  }

  testWidgets('correcto: los tres encabezados dejan la palabra entera', (
    t,
  ) async {
    pantalla(t);
    await t.pumpWidget(
      conTema(
        const Scaffold(
          body: PantallaConCabecera(
            titulo: 'Notificaciones',
            cuerpo: SizedBox.shrink(),
          ),
        ),
        escala: 2,
        pantallaEntera: true,
      ),
    );
    expect(renglones(t, 'Notificaciones'), 1);

    await t.pumpWidget(
      conTema(
        Column(
          children: [
            const CabeceraDeInicio(titulo: 'Guardados'),
            TituloDeSeccion(
              titulo: 'Movimientos',
              accion: 'Extracto',
              alTocarAccion: () {},
            ),
          ],
        ),
        escala: 2,
      ),
    );
    expect(renglones(t, 'Guardados'), 1);
    expect(renglones(t, 'Movimientos'), 1);
    // El enlace baja: al lado, el título quedaba más chico que él.
    expect(
      t.getTopLeft(find.text('Extracto')).dy,
      greaterThanOrEqualTo(t.getBottomLeft(find.text('Movimientos')).dy),
    );
    expect(t.takeException(), isNull);
  });

  testWidgets('el resultado de un trámite y la cuenta regresiva no parten', (
    t,
  ) async {
    pantalla(t);
    final ahora = DateTime.utc(2026, 12, 25);
    await t.pumpWidget(
      conTema(
        Column(
          children: [
            const EstadoDeTramite(
              icono: IconosDeMarca.tramiteListo,
              tono: Tono.ok,
              titulo: 'Transferencia',
            ),
            CuentaRegresiva(
              vence: ahora.add(const Duration(minutes: 5)),
              etiqueta: 'Vencimiento:',
              ahora: () => ahora,
            ),
          ],
        ),
        escala: 2,
      ),
    );
    await t.pump(const Duration(seconds: 1));
    expect(renglones(t, 'Transferencia'), 1);
    expect(renglones(t, 'Vencimiento:'), 1);
    expect(
      t.getTopLeft(find.text('05:00')).dy,
      greaterThanOrEqualTo(t.getBottomLeft(find.text('Vencimiento:')).dy),
    );
    expect(t.takeException(), isNull);
  });

  test('límite: con la letra normal, o si entra, el estilo no cambia', () {
    TextStyle con(double escala, double ancho) => estiloSinPartir(
      'Notificaciones',
      estilo: Tipo.titulo1,
      escala: TextScaler.linear(escala),
      ancho: ancho,
    );
    expect(con(1, 40), same(Tipo.titulo1));
    expect(con(2, 4000), same(Tipo.titulo1));
  });

  test('inválido: sin lugar, no baja del tamaño sin agrandar', () {
    final chico = estiloSinPartir(
      'Notificaciones',
      estilo: Tipo.titulo1,
      escala: const TextScaler.linear(2),
      ancho: 10,
    );
    expect(chico.fontSize! * 2, greaterThanOrEqualTo(Tipo.titulo1.fontSize!));
  });
}
