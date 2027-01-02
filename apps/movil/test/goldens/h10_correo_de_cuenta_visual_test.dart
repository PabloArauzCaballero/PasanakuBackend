import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/correo_de_la_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/verificacion_celular.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_correo_de_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_correo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart' show HttpClientAdapter;
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../identidad/servidor_del_celular.dart';
import '../identidad/servidor_del_correo.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// CU-09 §6 y CU-01: el correo desde el perfil y el paso del código del celular.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  Future<ProviderContainer> montar(
    WidgetTester tester,
    String tema,
    HttpClientAdapter servidor,
    Widget pantalla,
  ) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    final (:dio, adaptador: _) = dioSimulado();
    dio.httpClientAdapter = servidor;
    final contenedor = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
    );
    addTearDown(contenedor.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: contenedor,
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: temaDesde(Tokens.claro, Brightness.light),
          darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
          themeMode: tema == 'oscuro' ? ThemeMode.dark : ThemeMode.light,
          builder: (context, child) => MediaQuery(
            data: MediaQuery.of(context).copyWith(disableAnimations: true),
            child: child!,
          ),
          home: pantalla,
        ),
      ),
    );
    await asentar(tester);
    return contenedor;
  }

  Future<void> foto(String nombre) => expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('imagenes/$nombre.png'),
  );

  for (final tema in ['claro', 'oscuro']) {
    testWidgets('perfil sin correo y con correo · $tema', (tester) async {
      for (final (nombre, correo) in [
        ('sin', null),
        ('con', 'rosa@example.com'),
      ]) {
        await tester.pumpWidget(const SizedBox.shrink());
        await montar(
          tester,
          tema,
          ServidorDelCorreo()..correo = correo,
          const Scaffold(
            body: SafeArea(
              child: Padding(
                padding: EdgeInsets.all(Espacio.s4),
                child: CorreoDeLaCuenta(),
              ),
            ),
          ),
        );
        await foto('correo-perfil-$nombre-$tema');
      }
    });

    testWidgets('agregar correo: datos, código y listo · $tema', (
      tester,
    ) async {
      await montar(
        tester,
        tema,
        ServidorDelCorreo(),
        const PantallaCorreoDeCuenta(),
      );
      await foto('correo-datos-$tema');

      await tester.enterText(find.byType(TextField).at(0), 'rosa@example.com');
      await tester.enterText(
        find.byType(TextField).at(1),
        'Clave-sintetica-2027',
      );
      FocusManager.instance.primaryFocus?.unfocus();
      await tester.ensureVisible(find.text(TextosDelCorreo.enviar));
      await tester.pumpAndSettle();
      await tester.tap(find.text(TextosDelCorreo.enviar));
      await asentar(tester);
      await foto('correo-codigo-$tema');

      final codigo = find.descendant(
        of: find.byType(CampoOTP),
        matching: find.byType(TextField),
      );
      await tester.enterText(codigo.first, '123456');
      await asentar(tester);
      await foto('correo-listo-$tema');
    });

    testWidgets('alta: código del celular · $tema', (tester) async {
      final contenedor = await montar(
        tester,
        tema,
        ServidorDelCelular(),
        const PantallaDeRegistro(),
      );
      final alta = contenedor.read(altaProvider.notifier);
      alta.actualizarDatos(
        contenedor
            .read(altaProvider)
            .datos
            .copiarCon(
              canalVerificacion: porWhatsApp,
              telefono: '+59170000000',
            ),
      );
      final pedido = contenedor
          .read(celularProvider.notifier)
          .pedir('+59170000000');
      await asentar(tester);
      expect(await pedido, isTrue);
      alta.siguiente();
      await asentar(tester);
      await foto('alta-codigo-del-celular-$tema');
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }
}
