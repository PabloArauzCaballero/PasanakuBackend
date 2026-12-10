import 'package:flutter/material.dart';

import '../atomos/avatar.dart';
import '../atomos/chip_estado.dart';
import '../atomos/progreso.dart';
import '../atomos/rueda.dart';
import '../atomos/tono.dart';
import '../moleculas/tarjeta.dart';
import '../tokens/tokens.dart';

/// La tarjeta de un grupo: su rueda (o el avatar si no se conocen los turnos), nombre,
/// rol en ese grupo, avance del ciclo, las personas apiladas y el estado.
///
/// Con `turnos` + `cobrados` la persona reconoce su rueda antes de leer el nombre; con
/// `miembros` ve quiénes están. Ambos son opcionales: sin ellos, es la fila de siempre.
/// Ancho útil de la tarjeta por debajo del cual el estado baja debajo del rol.
const double _anchoParaEstadoAlLado = 320;

class ItemPasanaku extends StatelessWidget {
  const ItemPasanaku({
    super.key,
    required this.nombre,
    required this.rol,
    required this.avance,
    required this.estado,
    this.onTap,
    this.tono = Tono.ok,
    this.turnos,
    this.cobrados = 0,
    this.miTurno,
    this.miembros = const [],
  });
  final String nombre;

  /// «Organizás este grupo» / «Organiza Rosa A.» — el rol es del vínculo, no de la persona (D-13).
  final String rol;
  final double avance;
  final String estado;
  final Tono tono;
  final VoidCallback? onTap;

  /// Cuántos turnos tiene la rueda; `null` = sin rueda, con avatar.
  final int? turnos;
  final int cobrados;

  /// El turno propio (base 0) en la rueda.
  final int? miTurno;

  /// Nombres de las personas del grupo, para apilar sus avatares.
  final List<String> miembros;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    return Tarjeta(
      onTap: onTap,
      etiqueta: 'Grupo $nombre, $estado',
      // Con poco ancho el estado baja debajo del rol: al lado le quitaba la mitad del ancho al
      // texto y «Participás en este grupo» se partía por la mitad de la palabra (visto en 360 dp,
      // recorrido web dec5). Con ancho de sobra sigue al lado, como siempre.
      child: LayoutBuilder(
        builder: (context, caja) {
          final estadoAbajo = caja.maxWidth < _anchoParaEstadoAlLado;
          final chip = ChipEstado(texto: estado, tono: tono);
          return Row(
            children: [
              if (turnos != null)
                Rueda(
                  turnos: turnos!,
                  cobrados: cobrados,
                  miTurno: miTurno,
                  diametro: Espacio.s7,
                )
              else
                Avatar(nombre: nombre),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      nombre,
                      style: texto.titleMedium?.copyWith(color: t.text),
                    ),
                    Text(rol, style: texto.bodySmall?.copyWith(color: t.text3)),
                    if (estadoAbajo) ...[
                      const SizedBox(height: Espacio.s2),
                      chip,
                    ],
                    const SizedBox(height: Espacio.s2),
                    Progreso(valor: avance, etiqueta: 'Avance del ciclo'),
                    if (miembros.isNotEmpty) ...[
                      const SizedBox(height: Espacio.s2),
                      AvataresApilados(nombres: miembros, tamano: Espacio.s5),
                    ],
                  ],
                ),
              ),
              if (!estadoAbajo) ...[
                const SizedBox(width: Espacio.s3),
                Flexible(child: chip),
              ],
            ],
          );
        },
      ),
    );
  }
}
