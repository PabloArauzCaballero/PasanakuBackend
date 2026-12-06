import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_la_tienda.dart';

/// «Ver más ofertas» al pie de la lista. Si la página siguiente falla, lo dice acá abajo y
/// deja todo lo ya cargado a la vista (no reemplaza la lista por un error).
class PieDelCatalogo extends StatefulWidget {
  const PieDelCatalogo({
    super.key,
    required this.cargarMas,
    this.texto = TextosDeLaTienda.cargarMas,
    this.textoDeFallo = TextosDeLaTienda.cargarMasFallo,
  });

  /// Devuelve `false` si no pudo traer la página siguiente.
  final Future<bool> Function() cargarMas;

  /// Lo que dice el botón y lo que dice si falla (la tienda y «Mis compras»).
  final String texto;
  final String textoDeFallo;

  @override
  State<PieDelCatalogo> createState() => _PieDelCatalogoState();
}

class _PieDelCatalogoState extends State<PieDelCatalogo> {
  bool _cargando = false;
  bool _fallo = false;

  Future<void> _tocar() async {
    setState(() {
      _cargando = true;
      _fallo = false;
    });
    final bien = await widget.cargarMas();
    if (!mounted) return;
    setState(() {
      _cargando = false;
      _fallo = !bien;
    });
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (_fallo) ...[
          Text(
            widget.textoDeFallo,
            textAlign: TextAlign.center,
            style: Tipo.cuerpoChico.copyWith(color: t.errTexto),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        Boton(
          key: const ValueKey('tienda-ver-mas'),
          texto: widget.texto,
          variante: BotonVariante.secundario,
          cargando: _cargando,
          expandido: true,
          onPressed: _tocar,
        ),
      ],
    );
  }
}
