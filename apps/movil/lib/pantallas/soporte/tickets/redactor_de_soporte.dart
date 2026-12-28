import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/girador.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../identidad/dominio/camara_identidad.dart' show camaraProvider;
import 'fallo_de_soporte.dart';
import 'textos_de_tickets.dart';

/// Escribir en el ticket: texto, foto o los dos, uno por vez. Si no sale, lo escrito y la
/// foto quedan puestos y se dice por qué (95.3.3); tocar enviar reintenta lo mismo.
class RedactorDeSoporte extends ConsumerStatefulWidget {
  const RedactorDeSoporte({
    super.key,
    required this.enviar,
    this.conFoto = true,
  });

  /// Falso con la cuenta suspendida: el servidor no acepta fotos ahí.
  final bool conFoto;
  final Future<void> Function(String? texto, String? rutaDeFoto) enviar;

  @override
  ConsumerState<RedactorDeSoporte> createState() => _Estado();
}

class _Estado extends ConsumerState<RedactorDeSoporte> {
  final _texto = TextEditingController();
  String? _foto;
  bool _enviando = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _texto.addListener(() => setState(() {}));
  }

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  bool get _hayAlgo => _foto != null || _texto.text.trim().isNotEmpty;

  Future<void> _adjuntar() async {
    final String? ruta;
    try {
      ruta = await ref.read(camaraProvider).elegirDeLasFotos();
    } on Object {
      if (mounted) setState(() => _error = TextosDeTickets.fotosNoDisponibles);
      return;
    }
    if (ruta != null && mounted) {
      setState(() {
        _foto = ruta;
        _error = null;
      });
    }
  }

  Future<void> _enviar() async {
    if (_enviando || !_hayAlgo) return;
    setState(() {
      _enviando = true;
      _error = null;
    });
    final texto = _texto.text.trim();
    try {
      await widget.enviar(texto.isEmpty ? null : texto, _foto);
      if (!mounted) return;
      _texto.clear();
      _foto = null;
    } on Object catch (e) {
      // Cualquier fallo se dice: sin esto el girador se apaga y parece enviado.
      _error = FalloDeSoporte.de(e).mensaje;
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.surface,
        border: Border(top: BorderSide(color: t.border)),
      ),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.all(Espacio.s2),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (_error case final e?)
                Padding(
                  padding: const EdgeInsets.all(Espacio.s2),
                  child: Semantics(
                    liveRegion: true,
                    child: Text(
                      e,
                      style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
                    ),
                  ),
                ),
              if (_foto != null)
                Row(
                  children: [
                    const SizedBox(width: Espacio.s2),
                    Icon(IconosDeMarca.galeria, color: t.brandTexto),
                    const SizedBox(width: Espacio.s2),
                    Expanded(
                      child: Text(
                        TextosDeTickets.fotoLista,
                        style: Tipo.cuerpoChico.copyWith(color: t.text),
                      ),
                    ),
                    BotonIcono(
                      icono: IconosDeMarca.cerrar,
                      etiqueta: TextosDeTickets.quitarFoto,
                      onPressed: _enviando
                          ? null
                          : () => setState(() => _foto = null),
                    ),
                  ],
                ),
              Row(
                children: [
                  if (widget.conFoto)
                    BotonIcono(
                      icono: IconosDeMarca.galeria,
                      etiqueta: TextosDeTickets.adjuntar,
                      onPressed: _enviando ? null : _adjuntar,
                    ),
                  const SizedBox(width: Espacio.s2),
                  Expanded(
                    child: TextField(
                      controller: _texto,
                      readOnly: _enviando,
                      minLines: 1,
                      maxLines: 5,
                      maxLength: 4000,
                      buildCounter: _sinContador,
                      textCapitalization: TextCapitalization.sentences,
                      decoration: const InputDecoration(
                        labelText: TextosDeTickets.escribir,
                        floatingLabelBehavior: FloatingLabelBehavior.never,
                      ),
                    ),
                  ),
                  const SizedBox(width: Espacio.s2),
                  if (_enviando)
                    Semantics(
                      label: TextosDeTickets.enviando,
                      liveRegion: true,
                      child: const SizedBox.square(
                        dimension: Tactil.minimo,
                        child: Center(child: Girador()),
                      ),
                    )
                  else
                    BotonIcono(
                      icono: IconosDeMarca.enviar,
                      etiqueta: TextosDeTickets.enviar,
                      onPressed: _hayAlgo ? _enviar : null,
                    ),
                ],
              ),
            ],
          ),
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
