import 'package:aportaya_diseno/atomos/marca.dart';
import 'package:aportaya_diseno/atomos/palabra_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'corte.dart';
import 'destinos_de_escritorio.dart';
import 'entrada_del_menu.dart';

/// El menú lateral de la web en escritorio (H7): **fijo y siempre expandido**, cada
/// pantalla con su ícono, por secciones; si no entra en el alto, se desplaza. Arriba, el
/// logo, que vuelve a la billetera (no hay entrada «Inicio»).
///
/// Para el lector de pantalla es un contenedor «Menú principal» con sus entradas como
/// botones; con Tab se recorre en orden, antes que el contenido (`EscritorioDeLaApp`).
class MenuLateral extends StatelessWidget {
  const MenuLateral({
    super.key,
    required this.ubicacion,
    required this.alElegir,
    this.focoDelLogo,
  });

  /// La ruta actual, para encender su entrada.
  final String ubicacion;

  /// Navega a la ruta elegida.
  final ValueChanged<String> alElegir;

  /// El foco del logo: el primer Tab va acá si nada tiene el foco.
  final FocusNode? focoDelLogo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final activa = destinoActivo(ubicacion);
    return Semantics(
      container: true,
      explicitChildNodes: true,
      label: 'Menú principal',
      child: Container(
        width: anchoDelMenuLateral,
        decoration: BoxDecoration(
          color: t.surface,
          border: Border(
            right: BorderSide(color: t.border, width: Borde.fino),
          ),
        ),
        child: SafeArea(
          right: false,
          child: FocusTraversalGroup(
            child: ListView(
              padding: const EdgeInsets.all(Espacio.s4),
              children: [
                _Logo(alTocar: () => alElegir(rutaDeCasa), foco: focoDelLogo),
                const SizedBox(height: Espacio.s5),
                for (final s in seccionesDelMenu) ...[
                  Padding(
                    padding: const EdgeInsets.only(
                      left: Espacio.s3,
                      bottom: Espacio.s2,
                    ),
                    child: Semantics(
                      header: true,
                      child: Text(
                        s.titulo,
                        style: Tipo.etiqueta.copyWith(color: t.text3),
                      ),
                    ),
                  ),
                  for (final d in s.destinos)
                    Padding(
                      padding: const EdgeInsets.only(bottom: Espacio.s1),
                      child: EntradaDelMenu(
                        texto: d.texto,
                        icono: d.icono,
                        activa: d.ruta == activa,
                        alElegir: () => alElegir(d.ruta),
                      ),
                    ),
                  const SizedBox(height: Espacio.s4),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// El isotipo y la palabra en fila, como el logo horizontal: en una columna de 264 el
/// logotipo apilado ocupa medio menú. Es un botón que vuelve a la billetera, también para
/// el lector de pantalla (R-D-02: la acción va en la semántica, no solo en el `InkWell`).
class _Logo extends StatelessWidget {
  const _Logo({required this.alTocar, this.foco});
  final VoidCallback alTocar;
  final FocusNode? foco;

  /// El ancho de «AportaYa» junto al isotipo de 32: entra en el menú con aire.
  static const _anchoDeLaPalabra = 120.0;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    label: 'AportaYa, volver a la billetera',
    onTap: alTocar,
    excludeSemantics: true,
    child: InkWell(
      onTap: alTocar,
      focusNode: foco,
      borderRadius: BorderRadius.circular(Radios.md),
      child: const Padding(
        padding: EdgeInsets.all(Espacio.s2),
        child: Row(
          children: [
            Marca(tamano: Espacio.s6),
            SizedBox(width: Espacio.s2),
            PalabraDeMarca(ancho: _anchoDeLaPalabra),
          ],
        ),
      ),
    ),
  );
}
