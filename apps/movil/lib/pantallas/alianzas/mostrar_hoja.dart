import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:flutter/material.dart';

/// Abre una hoja de la tienda (filtros, calificar, sugerir) como panel inferior que sube con
/// el teclado. Igual que `HojaDeConfirmacion.mostrar`, pero SIN el asa del tema: la hoja ya
/// dibuja la suya y con las dos se veía una segunda asa flotando sobre el fondo (defecto del
/// helper compartido, registrado en el REPORTE de L3 para quien sea dueño de `moviles/`).
/// El movimiento (resorte, reducir movimiento) es el de [mostrarHojaDeMarca].
Future<T?> mostrarHojaDeLaTienda<T>(BuildContext context, Widget hoja) =>
    mostrarHojaDeMarca<T>(
      context,
      showDragHandle: false,
      backgroundColor: Colors.transparent,
      builder: (_) => hoja,
    );
