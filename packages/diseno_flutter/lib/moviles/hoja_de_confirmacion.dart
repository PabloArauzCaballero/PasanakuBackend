import 'package:flutter/material.dart';

import '../atomos/boton.dart';
import '../atomos/boton_tamano.dart';
import '../atomos/boton_variante.dart';
import '../atomos/desvanecido_inferior.dart';
import '../atomos/texto_grande.dart';
import '../tokens/tokens.dart';
import 'mostrar_hoja_de_marca.dart';

/// Panel inferior con asa y esquinas `Radios.xl`. Para confirmar una operación de
/// dinero: dice **qué** y **por cuánto**, y el botón de confirmar es el único naranja.
///
/// Se arrastra hacia abajo para cerrar (la agarradera lo anuncia), el contenido rebota
/// como banda elástica cuando no entra en pantalla (letra grande, peor caso) y el fondo
/// queda atenuado con la barrera del modal; tocar fuera cierra, salvo que la operación
/// esté en curso.
class HojaDeConfirmacion extends StatelessWidget {
  const HojaDeConfirmacion({
    super.key,
    required this.titulo,
    required this.detalle,
    required this.textoConfirmar,
    required this.onConfirmar,
    this.onCancelar,
    this.textoCancelar = 'Cancelar',
    this.cargando = false,
    this.peligro = false,
  });
  final String titulo;
  final Widget detalle;
  final String textoConfirmar;
  final VoidCallback? onConfirmar;
  final VoidCallback? onCancelar;

  /// El de la salida. Se cambia cuando «Cancelar» confunde (la hoja que cancela una compra).
  final String textoCancelar;
  final bool cargando;
  final bool peligro;

  /// Alto máximo de la hoja como fracción de la pantalla: el resto queda atenuado.
  static const double alturaMaxima = 0.9;

  /// Desde este alto libre entran el título, un renglón de detalle y las acciones fijas.
  static const double altoParaFijar = Tactil.minimo * 9;

  static Future<T?> mostrar<T>(
    BuildContext context, {
    required Widget hoja,
    bool cerrable = true,
  }) => mostrarHojaDeMarca<T>(
    context,
    useSafeArea: true,
    enableDrag: cerrable,
    isDismissible: cerrable,
    backgroundColor: Colors.transparent,
    builder: (_) => hoja,
  );

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    // Lo que queda a la vista: el teclado abierto no cuenta.
    final alto =
        MediaQuery.sizeOf(context).height -
        MediaQuery.viewInsetsOf(context).bottom;
    // La acción queda fija abajo aunque el detalle no entre, como en `CuerpoConPie`: con letra
    // grande, o si el teclado deja una rendija, pasa al final del desplazamiento.
    final accionesFijas = !esTextoGrande(context) && alto >= altoParaFijar;
    final acciones = [
      Boton(
        texto: textoConfirmar,
        variante: peligro ? BotonVariante.peligro : BotonVariante.primario,
        onPressed: onConfirmar,
        cargando: cargando,
        expandido: true,
        tamano: BotonTamano.lg,
      ),
      const SizedBox(height: Espacio.s2),
      Boton(
        texto: textoCancelar,
        variante: BotonVariante.enlace,
        onPressed: cargando
            ? null
            : (onCancelar ?? () => Navigator.of(context).maybePop()),
        expandido: true,
      ),
    ];
    // Con la operación en curso, atrás y tocar fuera no cierran la hoja aunque quien la
    // abrió no haya pasado `cerrable: false` (el estado de carga cambia después de abrirla).
    return PopScope(
      canPop: !cargando,
      child: Container(
        padding: const EdgeInsets.fromLTRB(
          Espacio.s5,
          Espacio.s3,
          Espacio.s5,
          Espacio.s5,
        ),
        decoration: BoxDecoration(
          color: t.surface,
          borderRadius: const BorderRadius.vertical(
            top: Radius.circular(Radios.xl),
          ),
          boxShadow: Elevacion.superpuesta(t),
        ),
        child: SafeArea(
          top: false,
          child: ConstrainedBox(
            constraints: BoxConstraints(maxHeight: alto * alturaMaxima),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Center(
                  child: Semantics(
                    label: 'Agarradera: deslizá hacia abajo para cerrar',
                    child: Container(
                      width: Espacio.s7,
                      height: Espacio.s1,
                      decoration: BoxDecoration(
                        color: t.border,
                        borderRadius: BorderRadius.circular(Radios.pill),
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: Espacio.s4),
                Semantics(
                  header: true,
                  child: Text(
                    titulo,
                    style: texto.titleLarge?.copyWith(
                      fontFamily: Fuente.display,
                      color: t.text,
                    ),
                  ),
                ),
                const SizedBox(height: Espacio.s3),
                // La agarradera y el título quedan fuera del desplazamiento: ahí se
                // arrastra para cerrar. Lo de abajo rebota si no entra en pantalla.
                Flexible(
                  child: accionesFijas
                      // El borde desvanecido dice «hay más abajo» sobre el botón fijo; con
                      // el detalle entero a la vista no está.
                      ? DesvanecidoSiHayMas(
                          alto: Espacio.s5,
                          aire: Espacio.s5,
                          child: SingleChildScrollView(
                            physics: const BouncingScrollPhysics(),
                            padding: const EdgeInsets.only(bottom: Espacio.s5),
                            child: detalle,
                          ),
                        )
                      : SingleChildScrollView(
                          physics: const BouncingScrollPhysics(),
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              detalle,
                              const SizedBox(height: Espacio.s5),
                              ...acciones,
                            ],
                          ),
                        ),
                ),
                if (accionesFijas) ...acciones,
              ],
            ),
          ),
        ),
      ),
    );
  }
}
