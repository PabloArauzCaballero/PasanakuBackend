import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_correo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'pantalla_del_correo.dart';

/// CU-09 §6 · cuando el pedido del código falla, contra un doble declarado.
void main() {
  testWidgets('si el reenvío dice que la clave no coincide, se corrige ahí', (
    tester,
  ) async {
    await abrir(tester, espera: Duration.zero);
    await tocar(tester, TextosDelCorreo.agregar);
    await pedirCodigo(tester);
    expect(find.byType(CampoContrasena), findsNothing);
    servidor.fallaAlPedir = 'AP-CU09-01';
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    expect(find.text(TextosDelCorreo.claveNoCoincide), findsOneWidget);

    servidor.fallaAlPedir = null;
    final campo = find.descendant(
      of: find.byType(CampoContrasena),
      matching: find.byType(TextField),
    );
    await tester.enterText(campo, 'Otra-clave-sintetica-2027');
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    expect(
      servidor.pedidos.last['claveActual'],
      'Otra-clave-sintetica-2027',
    );
    expect(find.text(TextosDelCorreo.claveNoCoincide), findsNothing);
    expect(find.byType(CampoOTP), findsOneWidget);
  });

  testWidgets('un 5xx conserva la clave y un rechazo la suelta', (
    tester,
  ) async {
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    servidor
      ..fallaAlPedir = 'AP-CU07-00'
      ..estadoDeLaFalla = 503;
    await pedirCodigo(tester);
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.claves.toSet(), hasLength(1));

    servidor
      ..fallaAlPedir = 'AP-CU01-07'
      ..estadoDeLaFalla = 422;
    await tocar(tester, TextosDelCorreo.enviar);
    servidor.fallaAlPedir = null;
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.claves.toSet(), hasLength(2));
    expect(find.byType(CampoOTP), findsOneWidget);
  });

  testWidgets('un 2xx sin cuerpo es un error y deja reintentar', (
    tester,
  ) async {
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    servidor.sinCuerpo = true;
    await pedirCodigo(tester);
    expect(find.text(TextosDelCorreo.noSePudoPedir), findsOneWidget);
    final enviar = find.widgetWithText(Boton, TextosDelCorreo.enviar);
    expect(tester.widget<Boton>(enviar).onPressed, isNotNull);

    servidor.sinCuerpo = false;
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.claves.toSet(), hasLength(1));
    expect(find.byType(CampoOTP), findsOneWidget);
  });
}
