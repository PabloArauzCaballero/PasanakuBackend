import '../proveedores/sesion.dart';
import 'aviso_de_verificacion.dart';
import 'escritorio/corte.dart';
import 'rama_con_transicion.dart';
import 'refrescar_al_cambiar_de_pestana.dart';
import 'vigilante_de_aprobacion.dart';
import 'dart:async';

import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/alcance_haptica.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

/// La tab bar de la app: Inicio · Grupos · [QR] · Tienda · Perfil (ADR-053, A6; «Tienda» en el
/// lugar de «Movimientos» desde CORR-C, REV-C R-C-09).
///
/// **El shell no dibuja cabecera.** Antes ponía una barra con «AportaYa» y la campana,
/// y encima cada pantalla ponía su propio título: dos cabeceras apiladas para una sola
/// pantalla, con el nombre de la app ocupando el renglón más valioso cada vez. Ahora
/// cada pantalla trae la suya —saludo y título en las de nivel superior, volver y
/// título en las interiores— y la campana viaja con ella ([AccionDeAvisos]).
///
/// **Supuesto declarado:** `Inicio` es la entrada de la barra al dominio `billetera`; el
/// extracto (`/billetera/extracto`) vive en la misma rama y se llega desde Inicio
/// («Movimientos · Todos»). Hasta CORR-C también tenía su pestaña; la cedió a «Tienda»
/// (REV-C R-C-09, decisión a confirmar con Pablo).
class ShellPrincipal extends ConsumerWidget {
  const ShellPrincipal({super.key, required this.navigationShell});

  final StatefulNavigationShell navigationShell;

  // Ayuda salió de la barra (ADR-053, A6): vive en la cabecera del inicio y en el perfil.
  static const _destinos = [
    (
      texto: 'Inicio',
      icono: IconosDeMarca.inicio,
      rama: 0,
      ruta: '/billetera/inicio',
    ),
    (
      texto: 'Grupos',
      icono: IconosDeMarca.grupos,
      rama: 1,
      ruta: '/pasanaku/mi-estado',
    ),
    // CORR-C (D1-b, REV-C R-C-09): la Tienda toma el lugar de «Movimientos». Con cinco destinos el
    // QR no queda en el medio sin bajar algún destino de 48 px a 320 de ancho (3×48 + QR + 3×48 no
    // entra en 296 px). El extracto sigue a un toque desde Inicio («Movimientos · Todos»).
    (
      texto: 'Tienda',
      icono: IconosDeMarca.tienda,
      rama: 4,
      ruta: '/alianzas/tienda',
    ),
    (
      texto: 'Perfil',
      icono: IconosDeMarca.perfil,
      rama: 2,
      ruta: '/identidad/perfil',
    ),
  ];

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ubicacion = GoRouterState.of(context).uri.toString();
    final actual = _indiceVisibleDesde(navigationShell.currentIndex, ubicacion);
    // El `indexedStack` cambia de rama sin transición: la pantalla nueva aparece de
    // golpe y no queda claro que uno se movió. Un fundido con un empujón corto hacia
    // arriba lo cuenta sin hacer esperar —180 ms, menos que el tiempo de sacar el
    // dedo—. La clave es el índice de rama: sin ella, Flutter reusa el mismo
    // elemento y no hay nada que fundir.
    // El vigilante se entera solo de que aprobaron la identidad y activa la cuenta.
    final cuerpo = VigilanteDeAprobacion(
      hijo: AvisoDeVerificacion(
        hijo: RamaConTransicion(
          indice: navigationShell.currentIndex,
          child: navigationShell,
        ),
      ),
    );
    // H7: en la web de escritorio el menú lateral lo pone `EscritorioDeLaApp`, por
    // encima del navegador; acá solo se saca la barra. El cuerpo queda en el mismo lugar
    // del árbol en los dos casos: cruzar el corte no recrea al vigilante (R-D-09).
    // Una cuenta suspendida no puede entrar a ningún destino de la barra (CU-134).
    if (esEscritorio(context) || ref.watch(sesionProvider).limitada) {
      return Scaffold(body: cuerpo);
    }
    return Scaffold(
      body: cuerpo,
      bottomNavigationBar: MarcaDeTutorial(
        id: 'shell.pestanas',
        hijo: BarraPestanas(
          destinos: [
            for (final d in _destinos)
              (
                texto: d.texto,
                icono: d.icono,
                iconoActivo: d.icono,
                novedades: 0,
              ),
          ],
          actual: actual,
          // El QR del medio abre el escáner de invitaciones: es lo más rápido para entrar
          // a un grupo (A6). Se apila encima de la pestaña actual, como el de la cabecera.
          central: (
            icono: IconosDeMarca.escanear,
            etiqueta: 'Escanear invitación',
            alTocar: () {
              unawaited(AlcanceHaptica.maybeOf(context)?.seleccion());
              context.push('/pasanaku/escanear');
            },
          ),
          onChanged: (i) {
            final d = _destinos[i];
            // El mismo golpecito que da el sistema al cambiar de pestaña: confirma el
            // toque sin esperar a que la pantalla nueva termine de dibujarse.
            unawaited(AlcanceHaptica.maybeOf(context)?.seleccion());
            refrescarAlCambiarDePestana(ref);
            // Siempre a la ruta del destino (H6.S4.M8): con `goBranch(rama, initialLocation)`
            // un destino desde otra rama caía en la casa de la rama, no en su pantalla.
            context.go(d.ruta);
          },
        ),
      ),
    );
  }

  /// Qué destino se enciende según la rama: la tienda es la rama 4, el perfil cuelga Ayuda (3), y
  /// toda la billetera —incluido el extracto— enciende Inicio.
  int _indiceVisibleDesde(int rama, String ubicacion) => switch (rama) {
    1 => 1,
    4 => 2,
    // Ayuda (rama 3) cuelga del perfil desde que dejó la barra.
    2 || 3 => 3,
    // El extracto vive en la rama de la billetera: se llega desde Inicio, y Inicio queda encendido.
    _ => 0,
  };
}
