import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../tokens/tokens.dart';
import 'decoracion_de_campo.dart';

/// Los estados de un campo: normal, foco, error, éxito, deshabilitado. El error va
/// **en el campo**, diciendo cómo corregir, y se anuncia.
class Campo extends StatelessWidget {
  const Campo({
    super.key,
    required this.etiqueta,
    this.controlador,
    this.valorInicial,
    this.ayuda,
    this.ejemplo,
    this.error,
    this.exito = false,
    this.habilitado = true,
    this.tipoDeTeclado,
    this.oculto = false,
    this.prefijo,
    this.icono,
    this.sufijo,
    this.lineas = 1,
    this.formateadores,
    this.onChanged,
    this.onSubmitted,
    this.autofocus = false,
    this.soloLectura = false,
    this.onTap,
    this.foco,
    this.autocorreccion = true,
    this.capitalizacion = TextCapitalization.sentences,
    this.accionDeTeclado = TextInputAction.done,
    this.etiquetaSemantica,
    this.sugerenciasDeAutocompletado = const [],
    this.alturaMinimaEtiqueta,
    this.lineasDeAyuda = 2,
    this.lineasDeError = 3,
  });

  final String etiqueta;
  final TextEditingController? controlador;
  final String? valorInicial;
  final String? ayuda;
  final String? ejemplo;

  /// El texto de error, en voz de marca: «Revisá el número, le falta un dígito».
  final String? error;
  final bool exito;
  final bool habilitado;
  final TextInputType? tipoDeTeclado;
  final bool oculto;

  /// Un addon fijo antes del valor: `Bs` en un campo de monto.
  final String? prefijo;
  final IconData? icono;
  final Widget? sufijo;
  final int lineas;
  final List<TextInputFormatter>? formateadores;
  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onSubmitted;
  final bool autofocus;

  /// El valor no se escribe: se elige. Un campo de fecha se ve como cualquier otro
  /// —misma caja, mismo borde, mismo error— pero abre un calendario en vez del
  /// teclado. Deshabilitarlo lo pintaria de gris, que es mentir: el campo funciona.
  final bool soloLectura;
  final VoidCallback? onTap;

  /// Para que el formulario pueda llevar el foco al primer campo con error.
  final FocusNode? foco;
  final bool autocorreccion;
  final TextCapitalization capitalizacion;
  final TextInputAction accionDeTeclado;

  /// El nombre que oye el lector cuando difiere de la etiqueta visible. Sin él, el
  /// nombre es la [etiqueta]: nunca el [ejemplo].
  final String? etiquetaSemantica;

  String? get _nombreAccesible {
    final propio = etiquetaSemantica?.trim();
    if (propio != null && propio.isNotEmpty) return propio;
    return etiqueta.trim().isEmpty ? null : etiqueta;
  }

  final Iterable<String> sugerenciasDeAutocompletado;
  final double? alturaMinimaEtiqueta;
  final int lineasDeAyuda;
  final int lineasDeError;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final nombre = _nombreAccesible;
    // El ejemplo se oye como pista, no como nombre. Con error, la pista es el error
    // (la pone el decorador): decir cómo corregir manda sobre el ejemplo.
    final pista = (error != null || ejemplo == null || ejemplo!.isEmpty)
        ? null
        : ejemplo;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        // Una etiqueta vacía significa que quien compone ya la puso afuera —el bloque
        // `Pregunta` de un formulario, por ejemplo—. Sin esto, el `Text` vacío deja
        // igual su renglón y abre un hueco entre la pregunta y su campo.
        // La etiqueta visible no se lee aparte: el nombre va en el propio campo, y
        // leerla dos veces —texto suelto y campo— es ruido para el lector.
        if (etiqueta.isNotEmpty) ...[
          ExcludeSemantics(
            child: alturaMinimaEtiqueta == null
                ? Text(
                    etiqueta,
                    style: texto.labelLarge?.copyWith(color: t.text2),
                  )
                : ConstrainedBox(
                    constraints: BoxConstraints(
                      minHeight: alturaMinimaEtiqueta!,
                    ),
                    child: Align(
                      alignment: Alignment.bottomLeft,
                      child: Text(
                        etiqueta,
                        style: texto.labelLarge?.copyWith(color: t.text2),
                      ),
                    ),
                  ),
          ),
          const SizedBox(height: Espacio.s1),
        ],
        // Sin `container` ni `textField`: estas propiedades se funden en el nodo que
        // ya crea el `TextField`. Con `textField: true` acá había dos nodos de campo,
        // uno sin nombre (UX-M-06). El error lo agrega el decorador como pista
        // (`errorText` → hint), así el lector lo anuncia con el campo (R3-11).
        Semantics(
          label: nombre,
          hint: pista,
          child: TextField(
            controller: controlador,
            focusNode: foco,
            readOnly: soloLectura,
            onTap: onTap,
            enabled: habilitado,
            obscureText: oculto,
            keyboardType: tipoDeTeclado,
            autocorrect: autocorreccion,
            textCapitalization: capitalizacion,
            textInputAction: accionDeTeclado,
            autofillHints: sugerenciasDeAutocompletado,
            maxLines: oculto ? 1 : lineas,
            inputFormatters: formateadores,
            onChanged: onChanged,
            onSubmitted: onSubmitted,
            autofocus: autofocus,
            style: texto.bodyLarge?.copyWith(color: t.text),
            decoration: DecoracionDeCampo.de(
              context,
              ayuda: ayuda,
              lineasDeAyuda: lineasDeAyuda,
              lineasDeError: lineasDeError,
              ejemplo: ejemplo,
              lineasDeEjemplo: oculto ? 1 : lineas,
              error: error,
              exito: exito,
              habilitado: habilitado,
              icono: icono,
              prefijo: prefijo,
              sufijo: sufijo,
            ),
          ),
        ),
      ],
    );
  }
}
