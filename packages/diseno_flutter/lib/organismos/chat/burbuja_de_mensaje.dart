import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';
import 'pie_de_burbuja.dart';
import 'reacciones_de_burbuja.dart';

export 'pie_de_burbuja.dart';
export 'reacciones_de_burbuja.dart';

/// Qué queda de un mensaje que ya no tiene contenido.
enum ContenidoRetirado {
  eliminado('Mensaje eliminado'),
  retirado('Mensaje retirado por moderación');

  const ContenidoRetirado(this.texto);
  final String texto;
}

/// Una burbuja del hilo. Tonta: recibe el texto y, si hay, un [contenido] ya armado
/// (foto, audio, ubicación). Mantener apretado abre las acciones (reaccionar,
/// borrar, denunciar); si no se envió, el pie ofrece reintentar.
class BurbujaDeMensaje extends StatelessWidget {
  const BurbujaDeMensaje({
    super.key,
    required this.esMia,
    required this.hora,
    this.texto,
    this.descripcion,
    this.contenido,
    this.retirado,
    this.estado,
    this.reacciones = const [],
    this.onAcciones,
    this.onReintentar,
    this.motivoDelFallo,
    this.onEditar,
    this.etiquetaDeEditar = 'Editar',
  });

  final bool esMia;
  final String hora;
  final String? texto;

  /// Qué es el [contenido] en palabras («Audio de 0:42», «Foto», «Ubicación»):
  /// el lector de pantalla lo dice en la etiqueta de la burbuja.
  final String? descripcion;
  final Widget? contenido;
  final ContenidoRetirado? retirado;
  final EstadoDeEnvio? estado;
  final List<ReaccionVisible> reacciones;
  final VoidCallback? onAcciones;
  final VoidCallback? onReintentar;

  /// Por qué no se envió, en palabras de la persona (nunca el error crudo).
  final String? motivoDelFallo;

  /// Saca el envío fallido y devuelve lo escrito al campo para corregirlo.
  final VoidCallback? onEditar;

  /// «Editar» para un texto; «Descartar» para un adjunto, que no tiene qué editar.
  final String etiquetaDeEditar;

  String get _etiqueta => [
    esMia ? 'Vos' : 'Socio',
    if (retirado == null) ...[?descripcion, ?texto] else retirado!.texto,
    hora,
    if (estado != null) estado!.texto,
    ?motivoDelFallo,
  ].where((p) => p.isNotEmpty).join('. ');

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final r = retirado;
    // 78 % en el teléfono, con tope en tablet y escritorio (no una línea de 1000 dp).
    final proporcional = MediaQuery.sizeOf(context).width * 0.78;
    const tope = Espacio.s7 * 10;
    final ancho = proporcional < tope ? proporcional : tope;
    return Align(
      // Direccional: en RTL (árabe, hebreo) las mías quedan a la izquierda.
      alignment: esMia
          ? AlignmentDirectional.centerEnd
          : AlignmentDirectional.centerStart,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: ancho),
        child: Column(
          crossAxisAlignment: esMia
              ? CrossAxisAlignment.end
              : CrossAxisAlignment.start,
          children: [
            Semantics(
              container: true,
              label: _etiqueta,
              onLongPressHint: onAcciones == null ? null : 'ver acciones',
              child: GestureDetector(
                onLongPress: onAcciones,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: r != null
                        ? Colors.transparent
                        : (esMia ? t.brandBg : t.surface2),
                    border: r != null ? Border.all(color: t.border) : null,
                    borderRadius: BorderRadiusDirectional.only(
                      topStart: const Radius.circular(Radios.lg),
                      topEnd: const Radius.circular(Radios.lg),
                      bottomStart: Radius.circular(
                        esMia ? Radios.lg : Radios.sm,
                      ),
                      bottomEnd: Radius.circular(esMia ? Radios.sm : Radios.lg),
                    ),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(Espacio.s3),
                    // Solo el texto y el pie quedan fuera del árbol (ya están en la
                    // etiqueta); el contenido (audio, mapa) se alcanza con el lector.
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        if (r != null)
                          ExcludeSemantics(
                            child: Text(
                              r.texto,
                              style: texto.bodyMedium?.copyWith(
                                color: t.text3,
                                fontStyle: FontStyle.italic,
                              ),
                            ),
                          )
                        else ...[
                          if (contenido != null)
                            Semantics(container: true, child: contenido),
                          if (contenido != null && this.texto != null)
                            const SizedBox(height: Espacio.s2),
                          if (this.texto != null)
                            ExcludeSemantics(
                              child: Text(
                                this.texto!,
                                style: texto.bodyLarge?.copyWith(color: t.text),
                              ),
                            ),
                        ],
                        const SizedBox(height: Espacio.s1),
                        ExcludeSemantics(
                          child: PieDeBurbuja(hora: hora, estado: estado),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            if (reacciones.isNotEmpty && r == null)
              Padding(
                padding: const EdgeInsets.only(top: Espacio.s1),
                child: ReaccionesDeBurbuja(reacciones: reacciones),
              ),
            if (estado == EstadoDeEnvio.noSeEnvio) ..._falla(t, texto),
          ],
        ),
      ),
    );
  }

  /// El motivo y las salidas de un envío fallido: «Reintentar» solo si repetirlo
  /// puede salir bien, «Editar» siempre (lo escrito no se pierde, regla 95.3.3).
  List<Widget> _falla(Tokens t, TextTheme texto) => [
    if (motivoDelFallo != null)
      Padding(
        padding: const EdgeInsets.only(top: Espacio.s1),
        child: Text(
          motivoDelFallo!,
          style: texto.bodySmall?.copyWith(color: t.errTexto),
        ),
      ),
    Wrap(
      children: [
        for (final (etiqueta, accion) in [
          ('Reintentar', onReintentar),
          (etiquetaDeEditar, onEditar),
        ])
          if (accion != null)
            TextButton(
              onPressed: accion,
              style: TextButton.styleFrom(
                minimumSize: const Size(Espacio.s7, Espacio.s7),
              ),
              child: Text(etiqueta),
            ),
      ],
    ),
  ];
}
