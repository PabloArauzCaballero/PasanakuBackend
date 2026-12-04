import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'corte.dart';
import 'menu_lateral.dart';

/// El shell de la web en escritorio (H7): menú lateral fijo a la izquierda y, a la
/// derecha, la pantalla actual centrada con su ancho máximo. Sin barra inferior: con el
/// menú a la vista, la barra repetiría los mismos destinos.
///
/// Cada pantalla trae su propia cabecera (título y acciones, `shell.dart`): el shell no
/// dibuja otra encima.
class ShellDeEscritorio extends StatelessWidget {
  const ShellDeEscritorio({
    super.key,
    required this.ubicacion,
    required this.alElegir,
    required this.cuerpo,
  });

  final String ubicacion;
  final ValueChanged<String> alElegir;
  final Widget cuerpo;

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // La guía de primeros pasos señala la navegación con esta ancla: en escritorio
        // es el menú (en el celular, la barra).
        MarcaDeTutorial(
          id: 'shell.pestanas',
          hijo: MenuLateral(ubicacion: ubicacion, alElegir: alElegir),
        ),
        Expanded(
          // Aire a los costados: sin esto el título de la página queda pegado al menú.
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
            child: Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: BoxConstraints(maxWidth: anchoParaRuta(ubicacion)),
                child: cuerpo,
              ),
            ),
          ),
        ),
      ],
    ),
  );
}

/// El ancho máximo del contenido según la pantalla. Las que se componen en columnas o
/// grilla usan [anchoAmplio]; el resto —formularios como aportar, cobrar, recargar; el
/// perfil; las que todavía no tienen versión de escritorio— va en una columna de
/// lectura centrada, que es su forma correcta en escritorio y no la del celular estirada.
double anchoParaRuta(String ubicacion) {
  final uri = Uri.parse(ubicacion);
  final camino = uri.path;
  final amplia =
      camino == '/billetera/inicio' ||
      // Sin participante en la ruta es la lista de mis grupos; con él, el estado de uno.
      (camino == '/pasanaku/mi-estado' &&
          !uri.queryParameters.containsKey('participante')) ||
      RegExp(r'^/pasanaku/grupos/(?!nuevo$)[^/]+$').hasMatch(camino);
  return amplia ? anchoAmplio : anchoDeLectura;
}
