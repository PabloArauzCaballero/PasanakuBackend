import 'dart:async';

import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_clave_olvidada.dart';

/// «Pedir otro código», apagado hasta que el servidor vaya a mandar uno de verdad: pedirlo antes
/// respondería bien y no mandaría nada. Dice cuánto falta; a los lectores de pantalla se lo dice
/// una vez, no cada segundo.
class ReenvioConEspera extends StatefulWidget {
  const ReenvioConEspera({
    super.key,
    required this.desde,
    required this.habilitado,
    required this.onReenviar,
    this.texto = TextosDeClaveOlvidada.reenviar,
  });

  final DateTime? desde;
  final bool habilitado;
  final VoidCallback onReenviar;
  final String texto;

  @override
  State<ReenvioConEspera> createState() => _ReenvioConEsperaState();
}

class _ReenvioConEsperaState extends State<ReenvioConEspera> {
  Timer? _reloj;

  Duration get _resto =>
      widget.desde?.difference(DateTime.now()) ?? Duration.zero;

  @override
  void initState() {
    super.initState();
    _arrancar();
  }

  @override
  void didUpdateWidget(ReenvioConEspera anterior) {
    super.didUpdateWidget(anterior);
    if (anterior.desde != widget.desde) _arrancar();
  }

  void _arrancar() {
    _reloj?.cancel();
    if (_resto <= Duration.zero) return;
    _reloj = Timer.periodic(const Duration(seconds: 1), (t) {
      if (_resto <= Duration.zero) t.cancel();
      setState(() {});
    });
  }

  @override
  void dispose() {
    _reloj?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final resto = _resto;
    if (resto <= Duration.zero) {
      return Align(
        alignment: Alignment.centerLeft,
        child: TextButton(
          onPressed: widget.habilitado ? widget.onReenviar : null,
          child: Text(widget.texto),
        ),
      );
    }
    final quieto = MediaQuery.disableAnimationsOf(context);
    final cuanto = quieto
        ? (resto.inSeconds < 60
              ? 'menos de 1 min'
              : '${(resto.inSeconds + 59) ~/ 60} min')
        : CuentaRegresiva.reloj(resto + const Duration(seconds: 1));
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
      child: Text(
        '${TextosDeClaveOlvidada.reenviarEn} $cuanto',
        semanticsLabel:
            '${TextosDeClaveOlvidada.reenviarEn} '
            '${(resto.inSeconds + 59) ~/ 60} min',
        style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
      ),
    );
  }
}
