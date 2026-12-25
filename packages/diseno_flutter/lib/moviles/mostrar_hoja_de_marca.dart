import 'package:flutter/material.dart';

import '../atomos/movimiento.dart';

/// El estilo de animación de las hojas inferiores (H5.S2.M5, `apple-design` §momentum):
/// entra con el **resorte crítico** (sin rebote, termina exacto) y sale rápido con la curva
/// de salida. Con «reducir movimiento» no anima: aparece y desaparece de una vez.
///
/// Lo que Flutter ya hace por su cuenta y esto no toca: la hoja se arrastra con el dedo,
/// al soltar hereda la velocidad del gesto (si va rápido hacia abajo se cierra, si va lento
/// vuelve a su sitio) y se puede agarrar de nuevo a mitad de la animación.
AnimationStyle estiloDeHoja(BuildContext context) => reducirMovimiento(context)
    ? AnimationStyle.noAnimation
    : const AnimationStyle(
        duration: Movimiento.pagina,
        reverseDuration: Movimiento.paginaDeVuelta,
        curve: Movimiento.llegaConResorte,
        reverseCurve: Movimiento.sale,
      );

/// Abre una hoja inferior con el movimiento de la casa. [showDragHandle] nulo = lo que diga el
/// tema (con asa): solo cambia lo que cada llamada ya cambiaba. Único punto de entrada: las hojas
/// compartidas (`HojaDeConfirmacion.mostrar`, `mostrarHojaDeSeleccion`, la de la tienda)
/// pasan por acá para no repetir cada una su propia animación.
Future<T?> mostrarHojaDeMarca<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  bool isScrollControlled = true,
  bool useSafeArea = false,
  bool? showDragHandle,
  Color? backgroundColor,
  bool enableDrag = true,
  bool isDismissible = true,
}) => showModalBottomSheet<T>(
  context: context,
  isScrollControlled: isScrollControlled,
  useSafeArea: useSafeArea,
  showDragHandle: showDragHandle,
  backgroundColor: backgroundColor,
  // Arrastrar y tocar fuera cierran la hoja salvo que quien la abre diga que no (una operación
  // de dinero en curso): arrastrar no es la única salida, el botón de cancelar sigue ahí.
  enableDrag: enableDrag,
  isDismissible: isDismissible,
  sheetAnimationStyle: estiloDeHoja(context),
  builder: builder,
);
