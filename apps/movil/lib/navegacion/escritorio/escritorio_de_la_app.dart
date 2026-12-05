import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:flutter/material.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';

import 'ancho_por_pagina.dart';
import 'columna_de_entrada.dart';
import 'corte.dart';
import 'destinos_de_escritorio.dart';
import 'emergentes.dart';
import 'menu_lateral.dart';
import 'shell_a_la_vista.dart';

/// La web en escritorio (H7): el menú lateral fijo a la izquierda y, al lado, la app.
/// Vive por encima del navegador (en el `builder` de la app), así que el menú sigue a la
/// vista también en las rutas de arriba que tienen versión de escritorio (R-D-06), y cada
/// página lleva su ancho ([conAnchoPorPagina], R-D-05). Por debajo del corte, o dentro
/// del marco de teléfono, devuelve la app tal cual.
///
/// Accesibilidad:
/// - El contenido va en su propio contenedor semántico (R-D-01): la barrera modal de las
///   rutas usa `BlockSemantics`, que borra lo pintado antes en la misma frontera, y el
///   menú se pinta antes.
/// - El foco recorre primero el menú y después el contenido (R-D-04, WCAG 2.4.3). Si
///   nada tiene el foco todavía, el primer Tab va al logo.
class EscritorioDeLaApp extends StatefulWidget {
  const EscritorioDeLaApp({
    super.key,
    required this.enrutador,
    required this.alElegir,
    required this.child,
  });

  final GoRouter enrutador;
  final ValueChanged<String> alElegir;
  final Widget child;

  @override
  State<EscritorioDeLaApp> createState() => _EscritorioDeLaAppState();
}

class _EscritorioDeLaAppState extends State<EscritorioDeLaApp> {
  final _focoDelLogo = FocusNode(debugLabel: 'menu-lateral.logo');
  final _nodoDelMenu = FocusNode(
    debugLabel: 'menu-lateral',
    canRequestFocus: false,
    skipTraversal: true,
  );

  /// La app (el navegador) cambia de lugar al cruzar el corte: sin llave, Flutter tiraría
  /// la pila de pantallas entera y la volvería a crear.
  final _llave = GlobalKey(debugLabel: 'escritorio-de-la-app');

  GoRouterDelegate get _delegado => widget.enrutador.routerDelegate;
  Emergentes get _emergentes => emergentesDe(widget.enrutador);

  @override
  void initState() {
    super.initState();
    _delegado.addListener(_alCambiar);
    _emergentes.addListener(_alCambiar);
  }

  @override
  void dispose() {
    _delegado.removeListener(_alCambiar);
    _emergentes.removeListener(_alCambiar);
    _focoDelLogo.dispose();
    _nodoDelMenu.dispose();
    super.dispose();
  }

  /// El enrutador avisa a veces en medio de un cuadro: se reconstruye al terminarlo.
  /// Siempre se vuelve a mirar después del cuadro: un cambio de ruta descarta o tapa
  /// navegadores (y sus hojas) recién al construirse, sin que ningún observador avise
  /// (R-D-19).
  void _alCambiar() {
    if (!mounted) return;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      if (mounted) setState(() {});
    });
    final fase = SchedulerBinding.instance.schedulerPhase;
    if (fase != SchedulerPhase.persistentCallbacks) setState(() {});
  }

  /// Al elegir con el teclado, el foco vuelve a la entrada elegida: cambiar de pestaña
  /// suelta el foco (`refrescarAlCambiarDePestana`) y Tab volvería a empezar del logo.
  void _elegir(String ruta) {
    final foco = FocusManager.instance.primaryFocus;
    widget.alElegir(ruta);
    if (foco == null || !foco.ancestors.contains(_nodoDelMenu)) return;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      if (mounted && foco.context != null) foco.requestFocus();
    });
  }

  KeyEventResult _alTeclear(FocusNode _, KeyEvent evento) {
    final tab =
        evento is KeyDownEvent &&
        evento.logicalKey == LogicalKeyboardKey.tab &&
        !HardwareKeyboard.instance.isShiftPressed;
    final sinFoco = FocusManager.instance.primaryFocus is FocusScopeNode;
    // Con un modal abierto el foco no sale de él (R-D-15).
    if (!tab || !sinFoco || _emergentes.hayAbierta) {
      return KeyEventResult.ignored;
    }
    _focoDelLogo.requestFocus();
    return KeyEventResult.handled;
  }

  @override
  Widget build(BuildContext context) {
    final app = KeyedSubtree(key: _llave, child: widget.child);
    if (!esEscritorio(context)) return app;
    // CORR-D2: sin sesión y en el alta, columna de entrada sin menú (AD5).
    if (composicionDe(widget.enrutador) == ComposicionDeEscritorio.entrada) {
      return ColumnaDeEntrada(child: app);
    }
    // R-D-16: en una ruta de arriba sin entrada propia (la bandeja), sigue encendida la
    // de la pantalla de abajo.
    final arriba = widget.enrutador.state.uri.toString();
    final ubicacion = destinoActivo(arriba) != null
        ? arriba
        : _delegado.currentConfiguration.uri.toString();
    // R-D-15: con un diálogo u hoja abierta, el menú queda detrás de su barrera: no se
    // toca, no entra en el orden de foco y el lector no lo ve.
    final tapado = _emergentes.hayAbierta;
    return Focus(
      canRequestFocus: false,
      skipTraversal: true,
      onKeyEvent: _alTeclear,
      child: FocusTraversalGroup(
        policy: OrderedTraversalPolicy(),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            FocusTraversalOrder(
              order: const NumericFocusOrder(1),
              // La guía de primeros pasos señala la navegación con esta ancla.
              child: MarcaDeTutorial(
                id: 'shell.pestanas',
                // Por encima del navegador no hay `Material`: el del menú.
                hijo: Material(
                  type: MaterialType.transparency,
                  child: Focus(
                    focusNode: _nodoDelMenu,
                    child: IgnorePointer(
                      ignoring: tapado,
                      child: ExcludeSemantics(
                        excluding: tapado,
                        child: ExcludeFocus(
                          excluding: tapado,
                          child: MenuLateral(
                            ubicacion: ubicacion,
                            alElegir: _elegir,
                            focoDelLogo: _focoDelLogo,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
            Expanded(
              child: FocusTraversalOrder(
                order: const NumericFocusOrder(2),
                child: Semantics(
                  container: true,
                  explicitChildNodes: true,
                  child: Theme(
                    data: conAnchoPorPagina(Theme.of(context)),
                    child: app,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
