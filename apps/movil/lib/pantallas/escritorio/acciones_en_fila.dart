import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/widgets.dart';

typedef AccionConAviso = ({Boton boton, Widget? aviso});

/// Acciones de escritorio en fila (R-D-07): cada botón a su ancho, con su aviso debajo
/// (el motivo de un botón apagado), y si no entran, bajan a la línea siguiente. En el
/// celular las mismas acciones van apiladas a lo ancho: esto no se usa ahí.
class AccionesEnFila extends StatelessWidget {
  const AccionesEnFila({super.key, required this.acciones});

  final List<AccionConAviso> acciones;

  /// Más ancho que esto, el aviso de debajo pasa de dos líneas a una muy larga.
  static const _anchoDeUnaAccion = 360.0;

  @override
  Widget build(BuildContext context) => Wrap(
    spacing: Espacio.s4,
    runSpacing: Espacio.s3,
    children: [
      for (final a in acciones)
        ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: _anchoDeUnaAccion),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [a.boton, ?a.aviso],
          ),
        ),
    ],
  );
}

/// La misma acción a su ancho: copia de [b] sin `expandido` (en escritorio un botón de
/// ancho completo es la píldora del celular estirada).
Boton botonASuAncho(Boton b) => Boton(
  key: b.key,
  texto: b.texto,
  onPressed: b.onPressed,
  variante: b.variante,
  tamano: b.tamano,
  cargando: b.cargando,
  icono: b.icono,
  maxLineas: b.maxLineas,
  motivoDeBloqueo: b.motivoDeBloqueo,
);
