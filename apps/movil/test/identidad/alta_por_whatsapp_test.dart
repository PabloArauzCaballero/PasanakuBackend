import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'servidor_del_celular.dart';

/// CU-01 · el celular confirmado por WhatsApp (ADR-100), contra un doble declarado.
void main() {
  late ServidorDelCelular servidor;

  Future<ProviderContainer> abrir(
    WidgetTester tester, {
    List<String>? canales = const ['CORREO', 'WHATSAPP'],
  }) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    servidor = ServidorDelCelular()..canales = canales;
    final (:dio, adaptador: _) = dioSimulado();
    dio.httpClientAdapter = servidor;
    final sesion = await sesionAnonimaDePrueba();
    addTearDown(sesion.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          capacidadesProvider.overrideWithValue(
            capacidadesDeLaPlataforma(forzarIOSParaPruebas: true),
          ),
          verificacionContratoProvider.overrideWith(
            (_) async => EstadoContrato.compatible,
          ),
        ],
        child: const AppAportaYa(inicial: '/registro'),
      ),
    );
    await tester.pumpAndSettle();
    return ProviderScope.containerOf(
      tester.element(find.byType(AppAportaYa).first),
      listen: false,
    );
  }

  Future<void> tocar(WidgetTester tester, String texto) async {
    final boton = find.text(texto).last;
    await tester.ensureVisible(boton);
    await tester.pumpAndSettle();
    await tester.tap(boton);
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pump(const Duration(milliseconds: 500));
  }

  Future<void> completarPorWhatsApp(WidgetTester tester) async {
    await tocar(tester, TextosDelCelular.opcion);
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(0), '70000000');
    await tester.enterText(campos.at(1), 'Clave-sintetica-2027');
    await tester.enterText(campos.at(2), 'Clave-sintetica-2027');
    await tester.pump();
    await tocar(tester, TextosIdentidad.continuar);
  }

  for (final (nombre, canales) in [
    ('apagado', <String>['CORREO']),
    ('sin respuesta del servidor', null),
  ]) {
    testWidgets('$nombre: solo correo, como siempre', (tester) async {
      await abrir(tester, canales: canales);
      expect(find.byType(SelectorSegmentado<String>), findsNothing);
      expect(find.text(TextosIdentidad.correo), findsWidgets);
      expect(find.text(TextosDelCelular.opcion), findsNothing);
    });
  }

  testWidgets('encendido: se elige, se pide, se espera y se confirma', (
    tester,
  ) async {
    await abrir(tester);
    expect(find.text(TextosDelCelular.opcionCorreo), findsOneWidget);
    await completarPorWhatsApp(tester);

    expect(servidor.envios, 1);
    expect(find.text(destinoDelCelular), findsOneWidget);
    expect(find.text(TextosDelCelular.reenviarEn(60)), findsOneWidget);
    await tocar(tester, TextosIdentidad.reenviarCodigo);
    expect(servidor.envios, 1, reason: 'durante la espera no se reenvía');
    for (var i = 0; i < 60; i++) {
      await tester.pump(const Duration(seconds: 1));
    }
    await tocar(tester, TextosIdentidad.reenviarCodigo);
    expect(servidor.envios, 2);
    expect(servidor.claves.toSet(), hasLength(2));

    servidor.fallaAlConfirmar = 'AP-CU01-26';
    final codigo = find.descendant(
      of: find.byType(CampoOTP),
      matching: find.byType(TextField),
    );
    await tester.enterText(codigo.first, '000000');
    await tester.pump(const Duration(milliseconds: 500));
    expect(find.text('Ese código no es correcto. Revisalo.'), findsOneWidget);

    servidor.fallaAlConfirmar = null;
    await tester.enterText(codigo.first, '');
    await tester.enterText(codigo.first, '123456');
    await tester.pump(const Duration(milliseconds: 500));
    expect(find.text(TextosDelCelular.confirmado), findsOneWidget);
    await tester.pump(const Duration(seconds: 61));
  });

  String enDiezMinutos() =>
      DateTime.now().toUtc().add(const Duration(minutes: 10)).toIso8601String();

  Future<void> escribirCodigo(WidgetTester tester) async {
    final codigo = find.descendant(
      of: find.byType(CampoOTP),
      matching: find.byType(TextField),
    );
    await tester.enterText(codigo.first, '123456');
    await tester.pump(const Duration(milliseconds: 500));
  }

  testWidgets('celular confirmado que vence: se avisa y deja pedir otro', (
    tester,
  ) async {
    await abrir(tester);
    servidor.venceEn = enDiezMinutos();
    await completarPorWhatsApp(tester);
    await escribirCodigo(tester);
    expect(find.text(TextosDelCelular.confirmado), findsOneWidget);

    await tester.pump(const Duration(minutes: 11));
    await tester.pump(const Duration(milliseconds: 500));

    expect(find.text(TextosDelCelular.confirmado), findsNothing);
    expect(
      find.text(TextosDelCodigoDeAlta.confirmacionVencida),
      findsOneWidget,
    );
    await tocar(tester, TextosIdentidad.reenviarCodigo);
    expect(servidor.envios, 2);
    await tester.pump(const Duration(seconds: 61));
  });

  testWidgets('correo confirmado que vence: se avisa y deja pedir otro', (
    tester,
  ) async {
    final contenedor = await abrir(tester);
    servidor.venceEn = enDiezMinutos();
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(0), '70000000');
    await tester.enterText(campos.at(1), 'rosa@example.com');
    await tester.enterText(campos.at(2), 'Clave-sintetica-2027');
    await tester.enterText(campos.at(3), 'Clave-sintetica-2027');
    await tester.pump();
    await tocar(tester, TextosIdentidad.continuar);
    await escribirCodigo(tester);
    expect(contenedor.read(altaProvider).codigoConfirmado, isTrue);

    await tester.pump(const Duration(minutes: 11));
    await tester.pump(const Duration(milliseconds: 500));

    expect(contenedor.read(altaProvider).codigoConfirmado, isFalse);
    expect(
      // En el paso del correo el aviso sale arriba y junto al código.
      find.text(TextosDelCodigoDeAlta.confirmacionVencida),
      findsWidgets,
    );
    await tocar(tester, TextosIdentidad.reenviarCodigo);
    expect(servidor.envios, 2);
  });

  testWidgets('WhatsApp caído: se avisa y se puede seguir con el correo', (
    tester,
  ) async {
    await abrir(tester);
    servidor.fallaAlPedir = 'AP-CU01-23';
    await completarPorWhatsApp(tester);
    expect(find.textContaining('Usá tu correo'), findsOneWidget);
    expect(find.text(TextosDelCelular.titulo.toUpperCase()), findsNothing);
    await tocar(tester, TextosDelCelular.opcionCorreo);
    expect(find.text(TextosIdentidad.correo), findsWidgets);
  });

  testWidgets('desde el código se puede volver al correo', (tester) async {
    await abrir(tester);
    await completarPorWhatsApp(tester);
    await tocar(tester, TextosDelCelular.usarCorreo);
    await tester.pumpAndSettle();
    expect(find.text(TextosIdentidad.correo), findsWidgets);
  });
}
