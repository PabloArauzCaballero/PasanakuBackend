import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../tokens/tokens.dart';
import 'campo_monto.dart';
import '../moviles/teclado_numerico.dart';
import 'chip_elegible.dart';

/// El importe como **protagonista de la pantalla** (ADR-053): una cifra grande y centrada que
/// se escribe en el lugar, como en las apps bancarias, con montos sugeridos debajo.
///
/// Mismo contrato que [CampoMonto]: devuelve la cadena del contrato (`1240.00`), nunca un
/// `double`, o `null` si lo escrito no es un importe. Tiene nombre accesible ([etiqueta]) y la
/// etiqueta también se ve, encima de la cifra: el «0,00» de fondo no es una etiqueta.
class CampoMontoGrande extends StatefulWidget {
  const CampoMontoGrande({
    super.key,
    required this.etiqueta,
    required this.onChanged,
    this.moneda = 'BOB',
    this.ayuda,
    this.error,
    this.sugeridos = const [],
    this.tecladoPropio = false,
    this.accion = 'Vas a enviar',
  });

  final String etiqueta;
  final ValueChanged<String?> onChanged;
  final String moneda;
  final String? ayuda;
  final String? error;

  /// Atajos de importe, en enteros («50», «100»). Rellenan el campo; no cambian nada más.
  final List<int> sugeridos;

  /// H6.S1: con `true` se escribe con el [TecladoNumerico] de la marca, que queda debajo.
  final bool tecladoPropio;

  /// Lo que la persona está por hacer, delante del importe escrito: «Vas a cargar Bs 50,00».
  final String accion;

  @override
  State<CampoMontoGrande> createState() => _CampoMontoGrandeState();
}

class _CampoMontoGrandeState extends State<CampoMontoGrande> {
  final _controlador = TextEditingController();

  @override
  void dispose() {
    _controlador.dispose();
    super.dispose();
  }

  void _teclear(String tecla) {
    final actual = _controlador.text;
    if (tecla == ',' && actual.contains(',')) return;
    // Sin ceros a la izquierda: «0» y luego «5» es «5», no «05».
    final base = actual == '0' && tecla != ',' ? '' : actual;
    _escribir(base.isEmpty && tecla == ',' ? '0,' : '$base$tecla');
  }

  void _borrar() {
    final actual = _controlador.text;
    if (actual.isEmpty) return;
    _escribir(actual.substring(0, actual.length - 1));
  }

  void _escribir(String valor) {
    _controlador.text = valor;
    _controlador.selection = TextSelection.collapsed(offset: valor.length);
    widget.onChanged(CampoMonto.aCadenaDelContrato(valor));
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final simbolo = widget.moneda == 'BOB' ? 'Bs' : widget.moneda;
    final cifra = Tipo.cifraGrande.copyWith(color: t.text);
    // F1.S4.M1: se muestra al vuelo lo que se va a enviar, o el error de formato.
    final lectura = CampoMonto.lecturaDe(
      _controlador.text,
      widget.moneda,
      accion: widget.accion,
    );
    final error = widget.error ?? lectura.error;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          widget.etiqueta,
          textAlign: TextAlign.center,
          style: Tipo.cuerpo.copyWith(color: t.text2),
        ),
        const SizedBox(height: Espacio.s2),
        Semantics(
          label: widget.etiqueta,
          textField: true,
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              ExcludeSemantics(
                child: Text(simbolo, style: cifra.copyWith(color: t.text3)),
              ),
              const SizedBox(width: Espacio.s2),
              Flexible(
                child: IntrinsicWidth(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(
                      minWidth: Espacio.s7 + Espacio.s6,
                    ),
                    child: TextField(
                      controller: _controlador,
                      textAlign: TextAlign.center,
                      style: cifra,
                      cursorColor: t.brandTexto,
                      readOnly: widget.tecladoPropio,
                      showCursor: !widget.tecladoPropio,
                      keyboardType: widget.tecladoPropio
                          ? TextInputType.none
                          : const TextInputType.numberWithOptions(
                              decimal: true,
                            ),
                      inputFormatters: [
                        FilteringTextInputFormatter.allow(RegExp(r'[0-9.,]')),
                      ],
                      onChanged: (v) {
                        widget.onChanged(CampoMonto.aCadenaDelContrato(v));
                        setState(() {});
                      },
                      decoration: InputDecoration(
                        isDense: true,
                        filled: false,
                        border: InputBorder.none,
                        enabledBorder: InputBorder.none,
                        focusedBorder: InputBorder.none,
                        errorBorder: InputBorder.none,
                        hintText: '0,00',
                        hintStyle: cifra.copyWith(color: t.text3),
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        // La línea que dice «acá se escribe»: sin ella la cifra parece un título.
        Center(
          child: SizedBox(
            width: Espacio.s7 * 3,
            child: Divider(
              height: Espacio.s3,
              thickness: error == null ? Borde.fino : Borde.foco - Borde.fino,
              color: error == null ? t.border : t.err,
            ),
          ),
        ),
        const SizedBox(height: Espacio.s1),
        Text(
          error ??
              lectura.ayuda ??
              widget.ayuda ??
              'Con coma para los centavos: 1.240,50',
          textAlign: TextAlign.center,
          style: Tipo.cuerpoChico.copyWith(
            color: error == null ? t.text3 : t.errTexto,
          ),
        ),
        if (widget.sugeridos.isNotEmpty) ...[
          const SizedBox(height: Espacio.s4),
          Wrap(
            alignment: WrapAlignment.center,
            spacing: Espacio.s2,
            runSpacing: Espacio.s2,
            children: [
              for (final monto in widget.sugeridos)
                ChipElegible(
                  texto: '$simbolo $monto',
                  seleccionado:
                      CampoMonto.aCadenaDelContrato(_controlador.text) ==
                      '$monto.00',
                  onTap: () => _escribir('$monto'),
                ),
            ],
          ),
        ],
        if (widget.tecladoPropio) ...[
          const SizedBox(height: Espacio.s4),
          TecladoNumerico(onTecla: _teclear, onBorrar: _borrar),
        ],
      ],
    );
  }
}
