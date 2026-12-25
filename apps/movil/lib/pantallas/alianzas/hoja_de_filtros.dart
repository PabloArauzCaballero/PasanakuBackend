import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/moleculas/chips_de_filtro.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/filtros_de_la_tienda.dart';
import 'mostrar_hoja.dart';
import 'opciones_de_filtros.dart';
import 'textos_de_filtros.dart';

/// La hoja «Filtrar y ordenar» (CU-140): precio, entrega, calificación y orden. Trabaja sobre
/// una copia y devuelve los filtros nuevos solo al tocar «Ver resultados»; cancelar no cambia
/// nada. Un precio mal escrito o un mínimo mayor que el máximo se marca en su campo y no se
/// manda (el servidor respondería AP-CU140-02). Sube con el teclado.
class HojaDeFiltros extends StatefulWidget {
  const HojaDeFiltros({
    super.key,
    required this.actuales,
    this.soloPrecio = false,
  });
  final FiltrosDeLaTienda actuales;

  /// El atajo «Precio»: la misma hoja sin lo demás, que queda como estaba.
  final bool soloPrecio;

  static Future<FiltrosDeLaTienda?> mostrar(
    BuildContext context,
    FiltrosDeLaTienda actuales, {
    bool soloPrecio = false,
  }) => mostrarHojaDeLaTienda<FiltrosDeLaTienda>(
    context,
    HojaDeFiltros(actuales: actuales, soloPrecio: soloPrecio),
  );

  @override
  State<HojaDeFiltros> createState() => _HojaDeFiltrosState();
}

String _paraEscribir(String? precio) =>
    precio == null ? '' : precio.replaceAll('.', ',');

class _HojaDeFiltrosState extends State<HojaDeFiltros> {
  late final _min = TextEditingController(
    text: _paraEscribir(widget.actuales.precioMin),
  );
  late final _max = TextEditingController(
    text: _paraEscribir(widget.actuales.precioMax),
  );
  late int? _entrega = widget.actuales.entregaMaxDias;
  late int? _estrellas = widget.actuales.calificacionMin;
  late OrdenDeLaTienda _orden = widget.actuales.orden;
  String? _errorMin;
  String? _errorMax;

  @override
  void dispose() {
    _min.dispose();
    _max.dispose();
    super.dispose();
  }

  void _aplicar() {
    final min = precioDelContrato(_min.text);
    final max = precioDelContrato(_max.text);
    final malMin = _min.text.trim().isNotEmpty && min == null;
    final malMax = _max.text.trim().isNotEmpty && max == null;
    final rango = malMin || malMax ? null : problemaDelRango(min, max);
    setState(() {
      _errorMin = malMin ? _porQueNoEs(_min.text) : rango;
      _errorMax = malMax ? _porQueNoEs(_max.text) : null;
    });
    if (_errorMin != null || _errorMax != null) return;
    Navigator.of(context).pop(
      widget.actuales.con(
        precioMin: () => min,
        precioMax: () => max,
        entregaMaxDias: () => _entrega,
        calificacionMin: () => _estrellas,
        orden: _orden,
      ),
    );
  }

  static String _porQueNoEs(String escrito) => precioPasaDelTope(escrito)
      ? TextosDeFiltros.precioMuyAlto
      : TextosDeFiltros.precioMalo;

  Widget _titulo(String texto) => Padding(
    padding: const EdgeInsets.only(top: Espacio.s4, bottom: Espacio.s2),
    child: Semantics(
      header: true,
      child: Text(
        texto,
        style: Tipo.campoEtiqueta.copyWith(color: Tokens.of(context).text),
      ),
    ),
  );

  Widget _precio(
    String etiqueta,
    TextEditingController c,
    String? error,
    Key key,
  ) => Campo(
    key: key,
    etiqueta: etiqueta,
    controlador: c,
    prefijo: 'Bs',
    ejemplo: TextosDeFiltros.precioEjemplo,
    error: error,
    tipoDeTeclado: const TextInputType.numberWithOptions(decimal: true),
    accionDeTeclado: TextInputAction.next,
  );

  @override
  Widget build(BuildContext context) {
    final teclado = MediaQuery.viewInsetsOf(context).bottom;
    return Padding(
      padding: EdgeInsets.only(bottom: teclado),
      child: SingleChildScrollView(
        child: HojaDeConfirmacion(
          titulo: widget.soloPrecio
              ? TextosDeFiltros.precio
              : TextosDeFiltros.tituloHoja,
          textoConfirmar: TextosDeFiltros.aplicar,
          onConfirmar: _aplicar,
          detalle: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (!widget.soloPrecio) _titulo(TextosDeFiltros.precio),
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: _precio(
                      TextosDeFiltros.precioMin,
                      _min,
                      _errorMin,
                      const ValueKey('filtro-precio-min'),
                    ),
                  ),
                  const SizedBox(width: Espacio.s3),
                  Expanded(
                    child: _precio(
                      TextosDeFiltros.precioMax,
                      _max,
                      _errorMax,
                      const ValueKey('filtro-precio-max'),
                    ),
                  ),
                ],
              ),
              if (!widget.soloPrecio) ...[
                _titulo(TextosDeFiltros.entrega),
                ChipsDeFiltro<int?>(
                  opciones: OpcionesDeFiltros.entrega(),
                  valor: _entrega,
                  onChanged: (v) => setState(() => _entrega = v),
                ),
                _titulo(TextosDeFiltros.calificacion),
                ChipsDeFiltro<int?>(
                  opciones: OpcionesDeFiltros.calificacion(),
                  valor: _estrellas,
                  onChanged: (v) => setState(() => _estrellas = v),
                ),
                _titulo(TextosDeFiltros.orden),
                ChipsDeFiltro<OrdenDeLaTienda>(
                  opciones: OpcionesDeFiltros.orden(
                    conZona: widget.actuales.zona != null,
                  ),
                  valor: _orden,
                  onChanged: (v) => setState(() => _orden = v),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
