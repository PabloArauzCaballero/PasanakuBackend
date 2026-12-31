import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'servidor_del_codigo.dart';

/// El paso del código del alta (queja de TEST, 2026-12-30: «dice que mandó un código, no llega y no dice nada»).
const _correo = 'persona.sintetica@example.invalid';

void main() {
  Future<ServidorDelCodigo> abrir(
    WidgetTester tester, {
    Size tamano = const Size(1170, 2532),
    double texto = 1,
    Brightness brillo = Brightness.light,
  }) async {
    tester.view.physicalSize = tamano;
    tester.view.devicePixelRatio = 3;
    tester.platformDispatcher.textScaleFactorTestValue = texto;
    tester.platformDispatcher.platformBrightnessTestValue = brillo;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    final servidor = ServidorDelCodigo();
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
        child: const AppAportaYa(inicial: rutaContinuarAlta),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField).first, _correo);
    await tester.pump(const Duration(seconds: 4));
    return servidor;
  }

  Future<void> tocar(WidgetTester tester, String texto) async {
    final boton = find.text(texto);
    await tester.ensureVisible(boton);
    await tester.pumpAndSettle();
    await tester.tap(boton);
    await tester.pump(const Duration(seconds: 4));
    await tester.pumpAndSettle();
  }

  Future<void> enviar(WidgetTester tester) =>
      tocar(tester, TextosContinuarAlta.enviarCodigo);

  for (final (nombre, brillo, escala) in [
    ('claro', Brightness.light, 1.0),
    ('oscuro y texto al 200 %', Brightness.dark, 2.0),
  ]) {
    testWidgets('el paso del código se entiende sin buscar · $nombre', (
      tester,
    ) async {
      await abrir(tester, brillo: brillo, texto: escala);
      await enviar(tester);

      expect(
        find.text(TextosDelCodigoDeAlta.titulo.toUpperCase()),
        findsOneWidget,
      );
      expect(find.text(destinoDeMentira), findsOneWidget);
      expect(find.text(TextosDelCodigoDeAlta.revisaSpam), findsOneWidget);
      expect(find.text(TextosDelCodigoDeAlta.yaTenesCuenta), findsOneWidget);
      expect(find.textContaining('Te enviamos'), findsNothing);
      // El lector escucha destino y aviso de spam juntos.
      expect(
        find.bySemanticsLabel(
          RegExp('${RegExp.escape(destinoDeMentira)}[\\s\\S]*spam'),
        ),
        findsOneWidget,
      );
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets(
    'en un teléfono chico «Ya tengo una cuenta» entra sin desplazar',
    (tester) async {
      await abrir(tester, tamano: const Size(1125, 2001));
      await enviar(tester);
      final boton = tester.getRect(find.text(TextosIdentidad.yaTengoCuenta));
      expect(boton.bottom, lessThanOrEqualTo(667));

      await tocar(tester, TextosIdentidad.yaTengoCuenta);
      expect(find.text(TextosContinuarAlta.enlace), findsOneWidget);
    },
  );

  for (final alto in [640.0, 740.0]) {
    testWidgets('con el teclado abierto se ven las casillas · 360×$alto', (
      tester,
    ) async {
      await abrir(tester, tamano: Size(1080, alto * 3), texto: 1.3);
      await enviar(tester);
      // 300 dp de teclado. El paso ya puso el foco en las casillas: nadie desplaza a mano.
      tester.view.viewInsets = const FakeViewPadding(bottom: 900);
      await tester.pumpAndSettle();
      final casillas = tester.getRect(find.byType(CampoOTP));
      expect(casillas.top, greaterThanOrEqualTo(0));
      expect(casillas.bottom, lessThanOrEqualTo(alto - 300));
      expect(tester.takeException(), isNull);
    });
  }

  final casos = <String, ({Falla? falla, String texto})>{
    'AP-CU01-07 envío fallido': (
      falla: (estado: 422, codigo: 'AP-CU01-07', desde: null),
      texto: 'No pudimos enviar un código al correo',
    ),
    'AP-CU01-08 límite del correo': (
      falla: (estado: 422, codigo: 'AP-CU01-08', desde: null),
      texto: 'Pediste varios códigos',
    ),
    'AP-CU01-15 límite de la red': (
      falla: (estado: 422, codigo: 'AP-CU01-15', desde: '2099-01-01T12:00:00Z'),
      texto: 'por esta conexión',
    ),
    'AP-CU01-16 límite de todos': (
      falla: (estado: 422, codigo: 'AP-CU01-16', desde: null),
      texto: 'Por hoy no podemos mandar más códigos',
    ),
    'sin conexión': (falla: null, texto: TextosDelCodigoDeAlta.sinConexion),
    'error 500': (
      falla: (estado: 500, codigo: null, desde: null),
      texto: 'Algo salió mal de nuestro lado',
    ),
    'error 503': (
      falla: (estado: 503, codigo: null, desde: null),
      texto: 'El servicio no está disponible',
    ),
  };

  for (final MapEntry(key: nombre, value: caso) in casos.entries) {
    void romper(ServidorDelCodigo s) {
      s.falla = caso.falla;
      s.sinRed = caso.falla == null;
    }

    void arreglar(ServidorDelCodigo s) {
      s.falla = null;
      s.sinRed = false;
    }

    testWidgets('$nombre al pedir el primer código: se ve y se reintenta', (
      tester,
    ) async {
      final servidor = await abrir(tester);
      romper(servidor);
      await enviar(tester);

      expect(find.textContaining(caso.texto).hitTestable(), findsWidgets);
      expect(find.text(TextosDelCodigoDeAlta.yaTenesCuenta), findsNothing);
      arreglar(servidor);
      await enviar(tester);
      expect(find.text(destinoDeMentira), findsOneWidget);
      expect(find.textContaining(caso.texto), findsNothing);
    });

    testWidgets('$nombre al pedir otro código: se ve y se reintenta', (
      tester,
    ) async {
      final servidor = await abrir(tester);
      await enviar(tester);
      romper(servidor);
      await tocar(tester, TextosIdentidad.reenviarCodigo);

      expect(find.textContaining(caso.texto).hitTestable(), findsWidgets);
      arreglar(servidor);
      await tocar(tester, TextosIdentidad.reenviarCodigo);
      expect(find.textContaining(caso.texto), findsNothing);
      expect(servidor.pedidos, 3);
    });
  }
}
