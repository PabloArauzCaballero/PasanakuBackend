import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/correo_del_perfil.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_correo_de_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_correo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'pantalla_del_correo.dart';

/// CU-09 §6 · lo que pasa mientras un pedido viaja, contra un doble declarado.
void main() {
  Future<void> enElPasoDelCodigo(WidgetTester tester) async {
    await abrir(tester, espera: Duration.zero);
    await tocar(tester, TextosDelCorreo.agregar);
    await pedirCodigo(tester);
    servidor.retener = Completer<void>();
  }

  VoidCallback? otroCorreo(WidgetTester tester) => tester
      .widget<Boton>(find.widgetWithText(Boton, TextosDelCorreo.otroCorreo))
      .onPressed;

  /// El texto está dentro de una región viva: el lector de pantalla lo dice solo.
  bool seAnuncia(WidgetTester tester, String texto) => tester
      .widgetList<Semantics>(
        find.ancestor(of: find.text(texto), matching: find.byType(Semantics)),
      )
      .any((s) => s.properties.liveRegion ?? false);

  testWidgets('con un reenvío en camino no se puede usar otro correo', (
    tester,
  ) async {
    await enElPasoDelCodigo(tester);
    expect(otroCorreo(tester), isNotNull);
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    expect(otroCorreo(tester), isNull);
    servidor.retener!.complete();
    await tester.pumpAndSettle();
    expect(otroCorreo(tester), isNotNull);
  });

  testWidgets('un reenvío no dice que está comprobando el código', (
    tester,
  ) async {
    await enElPasoDelCodigo(tester);
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    expect(find.text(TextosDelCorreo.comprobando), findsNothing);
    expect(find.text(TextosDelCorreo.enviando), findsOneWidget);
    expect(seAnuncia(tester, TextosDelCorreo.enviando), isTrue);
    servidor.retener!.complete();
    await tester.pumpAndSettle();
    expect(find.text(TextosDelCorreo.enviando), findsNothing);
  });

  testWidgets('al confirmar se dice que se comprueba el código', (
    tester,
  ) async {
    await enElPasoDelCodigo(tester);
    final codigo = find.descendant(
      of: find.byType(CampoOTP),
      matching: find.byType(TextField),
    );
    await tester.enterText(codigo.first, '123456');
    await tester.pump(const Duration(milliseconds: 500));
    expect(find.text(TextosDelCorreo.comprobando), findsOneWidget);
    expect(find.text(TextosDelCorreo.enviando), findsNothing);
    expect(seAnuncia(tester, TextosDelCorreo.comprobando), isTrue);
    servidor.retener!.complete();
    await tester.pumpAndSettle();
    expect(find.text(TextosDelCorreo.listo), findsOneWidget);
  });

  testWidgets('una respuesta que ya no corresponde no cambia de paso', (
    tester,
  ) async {
    await enElPasoDelCodigo(tester);
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    final pantalla = find.byType(PantallaCorreoDeCuenta);
    ProviderScope.containerOf(
      tester.element(pantalla),
    ).read(correoDelPerfilProvider.notifier).otroCorreo();
    await tester.pump();
    servidor.retener!.complete();
    await tester.pumpAndSettle();
    expect(find.byType(CampoOTP), findsNothing);
    expect(find.text(TextosDelCorreo.enviar), findsOneWidget);
  });

  testWidgets('sin respuesta, otro correo lleva otra clave de idempotencia', (
    tester,
  ) async {
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    servidor.sinRespuesta = true;
    await pedirCodigo(tester);
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.pedidos.length, greaterThan(1));
    expect(servidor.claves.toSet(), hasLength(1));

    await tester.enterText(find.byType(TextField).at(0), 'otra@example.com');
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.pedidos.last['correo'], 'otra@example.com');
    expect(servidor.claves.toSet(), hasLength(2));
  });
}
