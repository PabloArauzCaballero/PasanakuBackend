import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/girador.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_la_tienda.dart';

/// El final de una lista de la tienda. Al aparecer pide la página siguiente; mientras llega lo
/// dice. Si falla no se pierde lo cargado: explica y ofrece reintentar, y no insiste solo.
/// Va dentro de una lista perezosa: aparece recién cuando la persona llega hasta acá.
class PieDelCatalogo extends StatefulWidget {
  const PieDelCatalogo({
    super.key,
    required this.cargarMas,
    this.cargando = TextosDeLaTienda.cargandoMas,
    this.textoDeFallo = TextosDeLaTienda.cargarMasFallo,
  });

  /// Devuelve `false` si no pudo traer la página siguiente.
  final Future<bool> Function() cargarMas;

  /// Lo que dice mientras carga y si falla (la tienda y «Mis compras»).
  final String cargando;
  final String textoDeFallo;

  @override
  State<PieDelCatalogo> createState() => _PieDelCatalogoState();
}

class _PieDelCatalogoState extends State<PieDelCatalogo> {
  bool _fallo = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _pedir());
  }

  Future<void> _pedir() async {
    if (!mounted) return;
    if (_fallo) setState(() => _fallo = false);
    final bien = await widget.cargarMas();
    if (mounted && !bien) setState(() => _fallo = true);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
      child: _fallo
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  widget.textoDeFallo,
                  textAlign: TextAlign.center,
                  style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
                ),
                const SizedBox(height: Espacio.s2),
                Boton(
                  key: const ValueKey('tienda-ver-mas'),
                  texto: TextosDeLaTienda.probarDeNuevo,
                  variante: BotonVariante.secundario,
                  onPressed: _pedir,
                ),
              ],
            )
          : Center(child: Girador(etiqueta: widget.cargando)),
    );
  }
}
