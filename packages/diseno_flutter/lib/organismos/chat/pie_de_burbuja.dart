import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';

/// El estado de un mensaje propio, **en palabras** (regla 95.4.6): el ícono acompaña,
/// no reemplaza al texto.
enum EstadoDeEnvio {
  enviando('Enviando', Icons.schedule),
  enviado('Enviado', Icons.check),
  entregado('Entregado', Icons.done_all),
  visto('Visto', Icons.done_all),
  noSeEnvio('No se envió', Icons.error_outline);

  const EstadoDeEnvio(this.texto, this.icono);
  final String texto;
  final IconData icono;
}

/// Hora y, si el mensaje es propio, su estado de envío.
class PieDeBurbuja extends StatelessWidget {
  const PieDeBurbuja({super.key, required this.hora, this.estado});

  final String hora;
  final EstadoDeEnvio? estado;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estilo = Theme.of(context).textTheme.bodySmall;
    final e = estado;
    final color = switch (e) {
      EstadoDeEnvio.noSeEnvio => t.errTexto,
      EstadoDeEnvio.visto => t.infoTexto,
      _ => t.text3,
    };
    // Wrap y no Row: con letra x2 la hora y el estado no entran en una línea.
    return Wrap(
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        Text(hora, style: estilo?.copyWith(color: t.text3)),
        if (e != null) ...[
          const SizedBox(width: Espacio.s1),
          Icon(e.icono, size: Espacio.s3 + Espacio.s1 / 2, color: color),
          const SizedBox(width: Espacio.s1 / 2),
          Text(e.texto, style: estilo?.copyWith(color: color)),
        ],
      ],
    );
  }
}
