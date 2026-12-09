import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:aportaya_diseno/moviles/alcance_haptica.dart';

import 'dominio/cierre_de_sesion.dart';
import 'localizacion.dart';
import 'navegacion/escritorio/corte.dart';
import 'navegacion/escritorio/escritorio_de_la_app.dart';
import 'navegacion/escritorio/shell_a_la_vista.dart';
import 'navegacion/refrescar_al_cambiar_de_pestana.dart';
import 'pantallas/identidad/capa_de_bloqueo.dart';
import 'pantallas/soporte/capa_de_apertura.dart';
import 'pantallas/soporte/capa_de_aviso_de_contrato.dart';
import 'pantallas/soporte/capa_de_tutorial.dart';
import 'proveedores/haptica.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';

class AppAportaYaReal extends StatelessWidget {
  const AppAportaYaReal({
    super.key,
    required this.enrutador,
    required this.ref,
  });

  final GoRouter enrutador;
  final WidgetRef ref;

  @override
  Widget build(BuildContext context) {
    return AlcanceHaptica(
      haptica: ref.read(hapticaProvider),
      child: MaterialApp.router(
        title: 'Aporteo',
        locale: localeDeAportaYa,
        supportedLocales: idiomasDeLaApp,
        localizationsDelegates: delegadosDeIdioma,
        theme: temaDesde(Tokens.claro, Brightness.light),
        darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
        themeMode: ThemeMode.system,
        routerConfig: enrutador,
        debugShowCheckedModeBanner: false,
        // El registro de anclas y la capa del tutorial envuelven a TODA la app: un
        // recorrido cruza pantallas, así que no puede vivir dentro de una. Con el
        // tutorial apagado, las dos piezas no dibujan ni escuchan nada.
        builder: (context, child) => CapaDeBloqueo(
          hijo: ComoEnUnTelefono(
            // H7: lo que tiene versión de escritorio se ve sin marco y con el menú.
            sinMarco: () => rutaConEscritorio(enrutador),
            cambios: enrutador.routerDelegate,
            anchoSinMarco: anchoDeEscritorio,
            child: ProveedorDeAnclas(
              hijo: CapaDeTutorial(
                enrutador: enrutador,
                hijo: CapaDeApertura(
                  enrutador: enrutador,
                  child: EscritorioDeLaApp(
                    enrutador: enrutador,
                    alElegir: (ruta) {
                      refrescarAlCambiarDePestana(ref);
                      enrutador.go(ruta);
                    },
                    // Fondo del tema DETRÁS del Navigator: el fundido «a través» de
                    // `TransicionDeEje` deja un instante sin ninguna página opaca y, sin esto,
                    // asoma el fondo de la ventana (blanco puro en tema oscuro; H3.S1.M4).
                    child: Builder(
                      builder: (contexto) => ColoredBox(
                        color: Tokens.of(contexto).bg,
                        child: CapaDeAvisoDeContrato(child: child),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
          onIngresarDeNuevo: () => ref
              .read(cierreDeSesionProvider)
              .ejecutar(motivo: null, esperarAlServidor: false)
              .ignore(),
        ),
      ),
    );
  }
}
