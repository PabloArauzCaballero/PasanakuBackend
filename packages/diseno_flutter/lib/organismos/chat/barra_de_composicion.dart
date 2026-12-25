import 'package:flutter/material.dart';

import '../../atomos/iconos_de_marca.dart';

import '../../atomos/boton_icono.dart';
import '../../tokens/tokens.dart';
import 'boton_de_microfono.dart';
import 'grabacion_en_curso.dart';

export 'grabacion_en_curso.dart';

/// La barra de abajo del hilo: adjuntar, escribir y enviar; sin texto, el botón es
/// el micrófono: **mantener** graba, **soltar** envía y **deslizar a la izquierda**
/// cancela. Tonta: el texto vive en [controlador] (de quien la usa, así un error no
/// lo borra) y la grabación la maneja la pantalla con [grabando]/[duracion].
class BarraDeComposicion extends StatefulWidget {
  const BarraDeComposicion({
    super.key,
    required this.controlador,
    required this.onEnviar,
    required this.onAdjuntar,
    required this.onEmpezarGrabacion,
    required this.onTerminarGrabacion,
    required this.onCancelarGrabacion,
    this.grabando = false,
    this.duracion = '',
    this.habilitada = true,
    this.umbralDeCancelar = Espacio.s7 * 2,
  });

  final TextEditingController controlador;
  final VoidCallback onEnviar;
  final VoidCallback onAdjuntar;
  final VoidCallback onEmpezarGrabacion;
  final VoidCallback onTerminarGrabacion;
  final VoidCallback onCancelarGrabacion;
  final bool grabando;
  final String duracion;

  /// `false` cuando la conversación está bloqueada.
  final bool habilitada;
  final double umbralDeCancelar;

  @override
  State<BarraDeComposicion> createState() => _Estado();
}

class _Estado extends State<BarraDeComposicion> {
  bool _cancelando = false;

  @override
  void initState() {
    super.initState();
    widget.controlador.addListener(_alEscribir);
  }

  @override
  void dispose() {
    widget.controlador.removeListener(_alEscribir);
    super.dispose();
  }

  void _alEscribir() => setState(() {});

  void _mover(LongPressMoveUpdateDetails d) {
    final cancelando = d.offsetFromOrigin.dx < -widget.umbralDeCancelar;
    if (cancelando != _cancelando) setState(() => _cancelando = cancelando);
  }

  void _soltar(LongPressEndDetails _) {
    if (_cancelando) {
      widget.onCancelarGrabacion();
    } else {
      widget.onTerminarGrabacion();
    }
    setState(() => _cancelando = false);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final w = widget;
    final hayTexto = w.controlador.text.trim().isNotEmpty;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.surface,
        border: Border(top: BorderSide(color: t.border)),
      ),
      child: Padding(
        padding: const EdgeInsets.all(Espacio.s2),
        child: Row(
          children: [
            if (w.grabando)
              Expanded(
                child: GrabacionEnCurso(
                  duracion: w.duracion,
                  cancelando: _cancelando,
                  onCancelar: w.onCancelarGrabacion,
                ),
              )
            else ...[
              BotonIcono(
                icono: IconosDeMarca.agregar,
                etiqueta: 'Adjuntar foto, cámara o ubicación',
                onPressed: w.habilitada ? w.onAdjuntar : null,
              ),
              const SizedBox(width: Espacio.s2),
              Expanded(
                child: TextField(
                  controller: w.controlador,
                  enabled: w.habilitada,
                  minLines: 1,
                  maxLines: 5,
                  maxLength: 4000,
                  buildCounter: _sinContador,
                  textCapitalization: TextCapitalization.sentences,
                  decoration: const InputDecoration(
                    labelText: 'Mensaje',
                    floatingLabelBehavior: FloatingLabelBehavior.never,
                  ),
                ),
              ),
            ],
            const SizedBox(width: Espacio.s2),
            if (hayTexto && !w.grabando)
              BotonIcono(
                icono: IconosDeMarca.mandar,
                etiqueta: 'Enviar mensaje',
                onPressed: w.habilitada ? w.onEnviar : null,
                principal: true,
              )
            else
              // La clave mantiene vivo el detector cuando la barra pasa a «grabando»:
              // sin ella el gesto se corta y «soltar para enviar» nunca llega.
              GestureDetector(
                key: const ValueKey('microfono'),
                onLongPressStart: w.habilitada && !w.grabando
                    ? (_) => w.onEmpezarGrabacion()
                    : null,
                onLongPressMoveUpdate: _mover,
                onLongPressEnd: _soltar,
                child: BotonDeMicrofono(
                  icono: w.grabando
                      ? IconosDeMarca.mandar
                      : IconosDeMarca.microfono,
                  etiqueta: w.grabando
                      ? 'Enviar audio'
                      : 'Grabar audio: mantené apretado, o tocá para empezar',
                  onPressed: !w.habilitada
                      ? null
                      : (w.grabando
                            ? w.onTerminarGrabacion
                            : w.onEmpezarGrabacion),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

Widget? _sinContador(
  BuildContext context, {
  required int currentLength,
  required bool isFocused,
  required int? maxLength,
}) => null;
