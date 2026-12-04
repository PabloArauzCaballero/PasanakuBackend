import 'dart:math' as matematica;

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter/scheduler.dart';

import '../tokens/tokens.dart';

/// En una pantalla ancha, la app se muestra DENTRO de un teléfono.
///
/// Esto es la app móvil corriendo en el navegador, no una version de escritorio: sin
/// esta contención, en un monitor de 1440 px los botones cruzaban la pantalla entera
/// de lado a lado y el contenido quedaba flotando en el medio. No es solo feo — una
/// pantalla pensada para el pulgar, estirada a un metro de ancho, deja de decir la
/// verdad sobre cómo se ve en un celular, que es justamente para lo que sirve tener la
/// app en la web.
///
/// Solo en web y solo cuando la ventana es mas ancha que un telefono: en un celular de
/// verdad —y en la app compilada— esto no se interpone, el árbol sigue igual.
///
/// El `MediaQuery` se reescribe a proposito. Sin eso, la app de adentro seguiria
/// creyendo que la pantalla mide lo que mide el monitor, y todo lo que decide por ancho
/// disponible tomaria la decision equivocada dentro de un marco angosto.
///
/// UX-M-17: al cruzar los 600 px (rotar una tableta, partir la ventana) el árbol pasa de
/// `child` suelto a `child` dentro del marco. Sin una llave global, Flutter tiraba todo
/// el estado de la app y lo creaba de nuevo: se repetía la apertura de marca y se perdía
/// lo que la persona estaba escribiendo. Con la llave, la app se MUEVE de lugar y
/// conserva su estado.
///
/// **Pantallas con versión de escritorio (H7, 2026-12-04).** Desde [anchoSinMarco], si
/// [sinMarco] dice que lo que está a la vista ya sabe maquetarse a lo ancho, el marco se
/// retira y la app usa la ventana entera. [cambios] avisa cuándo volver a preguntar (la
/// app le pasa su enrutador). Sin [sinMarco], todo queda como antes: siempre el marco.
class ComoEnUnTelefono extends StatefulWidget {
  const ComoEnUnTelefono({
    super.key,
    required this.child,
    this.sinMarco,
    this.cambios,
    this.anchoSinMarco = 1024,
    this.esWeb = kIsWeb,
  });

  final Widget child;

  /// ¿Lo que está a la vista tiene versión de escritorio?
  final bool Function()? sinMarco;

  /// Avisa cuando la respuesta de [sinMarco] puede haber cambiado.
  final Listenable? cambios;

  /// Desde este ancho de ventana se puede soltar el marco.
  final double anchoSinMarco;

  /// En la app compilada nunca hay marco. Las pruebas lo fuerzan para ver la web.
  final bool esWeb;

  /// Un telefono grande (un iPhone Pro Max mide 430 puntos de ancho).
  static const double _anchoDeTelefono = 430;

  /// Por debajo de esto la ventana ya es del tamano de un telefono: no hay nada que
  /// contener y meterla en un marco solo le robaria lugar.
  static const double _desdeAca = 600;

  /// Alto de un telefono grande. Con una ventana mas alta, el marco no crece: un
  /// telefono de dos metros de alto no se parece a ningun telefono.
  static const double _altoDeTelefono = 932;

  /// Aire alrededor del marco, para que no toque los bordes de la ventana.
  static const double _margen = 48;

  /// Hasta donde se agranda. Mas que esto deja de parecer un telefono grande y empieza a
  /// parecer un telefono de juguete.
  static const double _escalaMaxima = 1.8;

  @override
  State<ComoEnUnTelefono> createState() => _ComoEnUnTelefonoState();
}

class _ComoEnUnTelefonoState extends State<ComoEnUnTelefono> {
  final _llave = GlobalKey(debugLabel: 'como-en-un-telefono');

  static const _anchoDeTelefono = ComoEnUnTelefono._anchoDeTelefono;
  static const _desdeAca = ComoEnUnTelefono._desdeAca;
  static const _altoDeTelefono = ComoEnUnTelefono._altoDeTelefono;
  static const _margen = ComoEnUnTelefono._margen;
  static const _escalaMaxima = ComoEnUnTelefono._escalaMaxima;

  @override
  void initState() {
    super.initState();
    widget.cambios?.addListener(_alCambiar);
  }

  @override
  void didUpdateWidget(ComoEnUnTelefono anterior) {
    super.didUpdateWidget(anterior);
    if (anterior.cambios == widget.cambios) return;
    anterior.cambios?.removeListener(_alCambiar);
    widget.cambios?.addListener(_alCambiar);
  }

  @override
  void dispose() {
    widget.cambios?.removeListener(_alCambiar);
    super.dispose();
  }

  /// Si el aviso llega en medio de un cuadro, se reconstruye al terminarlo.
  void _alCambiar() {
    if (!mounted) return;
    final fase = SchedulerBinding.instance.schedulerPhase;
    if (fase == SchedulerPhase.persistentCallbacks) {
      SchedulerBinding.instance.addPostFrameCallback((_) {
        if (mounted) setState(() {});
      });
      return;
    }
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final child = KeyedSubtree(key: _llave, child: widget.child);
    if (!widget.esWeb) return child;

    final medios = MediaQuery.of(context);
    if (medios.size.width < _desdeAca) return child;
    final sinMarco = widget.sinMarco;
    if (sinMarco != null &&
        medios.size.width >= widget.anchoSinMarco &&
        sinMarco()) {
      return child;
    }

    final tokens = Tokens.of(context);
    final alto = matematica.min(medios.size.height - _margen, _altoDeTelefono);
    final pantalla = Size(_anchoDeTelefono, alto);

    // El telefono se AGRANDA cuando sobra pantalla, en vez de quedar como una estampilla
    // en medio del monitor. En un monitor de 3440x1440, 430 puntos sobre 3440 es una
    // franja ilegible; escalado ocupa el alto disponible y se lee de lejos.
    //
    // Es un escalado visual, no un cambio de tamano: por dentro la app sigue midiendo
    // 430 puntos, asi que maqueta igual que en un telefono. Si en vez de esto se le diera
    // mas ancho, dejaria de ser la pantalla que se esta probando.
    //
    // Solo hacia arriba y hasta 1,8: mas que eso no parece un telefono grande, parece un
    // telefono de juguete. Y nunca mas ancho que la ventana.
    final escala = matematica.min(
      ((medios.size.height - _margen) / _altoDeTelefono).clamp(
        1.0,
        _escalaMaxima,
      ),
      (medios.size.width - _margen) / _anchoDeTelefono,
    );

    return ColoredBox(
      color: tokens.surface2,
      child: Center(
        child: SizedBox(
          width: _anchoDeTelefono * escala,
          height: alto * escala,
          child: FittedBox(
            fit: BoxFit.fill,
            child: SizedBox(
              width: _anchoDeTelefono,
              height: alto,
              child: DecoratedBox(
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(28),
                  border: Border.all(color: tokens.border),
                  boxShadow: Elevacion.superpuesta(tokens),
                ),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(28),
                  child: MediaQuery(
                    // Sin muescas ni barra de gestos: adentro de un marco en el navegador
                    // no hay nada que esquivar, y dejar el `padding` del monitor le abriria
                    // un hueco arriba que en un telefono no existe.
                    data: medios.copyWith(
                      size: pantalla,
                      padding: EdgeInsets.zero,
                      viewPadding: EdgeInsets.zero,
                      viewInsets: EdgeInsets.zero,
                    ),
                    child: child,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
