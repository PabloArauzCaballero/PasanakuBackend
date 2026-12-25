import 'dart:async';

import 'package:aportaya_diseno/atomos/campo_busqueda.dart';
import 'package:flutter/material.dart';

import 'dominio/filtros_de_la_tienda.dart';
import 'textos_de_filtros.dart';

/// El buscador de la tienda (CU-140): avisa el texto [esperaDelBuscador] después de la
/// última tecla, no en cada letra; «buscar» en el teclado lo avisa enseguida. Solo pinta y
/// avisa: no sabe del servidor.
class BuscadorDeLaTienda extends StatefulWidget {
  const BuscadorDeLaTienda({
    super.key,
    required this.inicial,
    required this.alBuscar,
  });

  final String inicial;
  final ValueChanged<String> alBuscar;

  @override
  State<BuscadorDeLaTienda> createState() => _BuscadorDeLaTiendaState();
}

class _BuscadorDeLaTiendaState extends State<BuscadorDeLaTienda> {
  late final _controlador = TextEditingController(text: widget.inicial);
  Timer? _espera;
  late String _ultimo = widget.inicial;

  @override
  void initState() {
    super.initState();
    _controlador.addListener(_alEscribir);
  }

  void _alEscribir() {
    if (_controlador.text == _ultimo) return; // mover el cursor no es escribir
    _ultimo = _controlador.text;
    _espera?.cancel();
    _espera = Timer(esperaDelBuscador, () => widget.alBuscar(_ultimo));
  }

  void _ya(String texto) {
    _espera?.cancel();
    widget.alBuscar(texto);
  }

  @override
  void dispose() {
    _espera?.cancel();
    _controlador
      ..removeListener(_alEscribir)
      ..dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => CampoBusqueda(
    key: const ValueKey('tienda-buscar'),
    controlador: _controlador,
    etiqueta: TextosDeFiltros.buscar,
    onSubmitted: _ya,
  );
}
