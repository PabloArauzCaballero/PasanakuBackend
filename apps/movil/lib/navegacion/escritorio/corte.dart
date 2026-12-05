import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/widgets.dart';

/// Desde este ancho de ventana la web deja de ser un teléfono: entra el menú lateral fijo
/// (264) y al contenido le quedan 760 o más, lo justo para dos columnas legibles.
/// Por debajo, la app es exactamente la del celular (H7, 2026-12-04).
const anchoDeEscritorio = 1024.0;

/// El ancho del menú lateral: entra el texto más largo («Unirme a un grupo») con su ícono
/// sin cortarse a escala de texto 1,3.
const anchoDelMenuLateral = 264.0;

/// Formularios y lecturas de una columna: más ancho que esto, una línea de texto pasa de
/// los ~75 caracteres y un botón «expandido» cruza la pantalla.
const anchoDeLectura = 720.0;

/// Pantallas de entrada (sin sesión y alta) en escritorio (CORR-D2, AD5): el ancho de un
/// celular grande con aire, para que un formulario no cruce la pantalla.
const anchoDeEntrada = 480.0;

/// Pantallas en columnas (billetera, grupos, un grupo): más ancho que esto, las columnas se
/// separan tanto que el ojo pierde la fila.
const anchoAmplio = 1200.0;

/// Una tarjeta en grilla no se angosta por debajo de esto: el título y su estado entran
/// en una línea a escala de texto 1,3.
const anchoMinimoDeTarjeta = 380.0;

/// Si la composición de escritorio puede usarse en esta app. Solo en web (AD3 del plan:
/// la app de iOS declara iPad y ese cambio no se revisó en un iPad). Las pruebas la
/// encienden envolviendo la app con `EscritorioHabilitado(habilitado: true, …)`.
class EscritorioHabilitado extends InheritedWidget {
  const EscritorioHabilitado({
    super.key,
    required this.habilitado,
    required super.child,
  });

  final bool habilitado;

  static bool of(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<EscritorioHabilitado>()
          ?.habilitado ??
      kIsWeb;

  @override
  bool updateShouldNotify(EscritorioHabilitado anterior) =>
      anterior.habilitado != habilitado;
}

/// ¿Esta pantalla se dibuja en su versión de escritorio? Habilitado y con lugar. Dentro
/// del marco de teléfono el ancho es 430, así que ahí siempre es `false`.
bool esEscritorio(BuildContext context) =>
    EscritorioHabilitado.of(context) &&
    MediaQuery.sizeOf(context).width >= anchoDeEscritorio;
