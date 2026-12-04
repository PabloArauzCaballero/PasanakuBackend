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
/// Es un `nav` para el lector de pantalla y recorre sus entradas con Tab en orden.
class MenuLateral extends StatelessWidget {
  const MenuLateral({
    super.key,
    required this.ubicacion,
    required this.alElegir,
  });

  /// La ruta actual, para encender su entrada.
  final String ubicacion;

  /// Navega a la ruta elegida.
  final ValueChanged<String> alElegir;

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
                _Logo(alTocar: () => alElegir(rutaDeCasa)),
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
/// logotipo apilado ocupa medio menú. Es un botón: vuelve a la billetera.
class _Logo extends StatelessWidget {
  const _Logo({required this.alTocar});
  final VoidCallback alTocar;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    label: 'AportaYa, volver a la billetera',
    child: ExcludeSemantics(
      child: InkWell(
        onTap: alTocar,
        borderRadius: BorderRadius.circular(Radios.md),
        child: const Padding(
          padding: EdgeInsets.all(Espacio.s2),
          child: Row(
            children: [
              Marca(tamano: Espacio.s6),
              SizedBox(width: Espacio.s2),
              PalabraDeMarca(ancho: Espacio.s7 * 2.5),
            ],
          ),
        ),
      ),
    ),
  );
}
