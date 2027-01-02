import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_enlace_del_grupo.dart';

/// Lo que el organizador puede hacer con un pedido. Si el ingreso lo resuelve el equipo
/// (admisión humana obligatoria) no acepta ni rechaza: recomienda, y una sola vez.
class DecisionDeSolicitud extends StatelessWidget {
  const DecisionDeSolicitud({
    super.key,
    required this.nombre,
    required this.loResuelveElEquipo,
    required this.propuesta,
    required this.propuestaEsTuya,
    required this.decidiendo,
    required this.alDecidir,
  });

  final String nombre;
  final bool loResuelveElEquipo;

  /// ACEPTAR o RECHAZAR si hay una recomendación enviada. Solo cuenta cuando decide el equipo.
  final String? propuesta;

  /// Si la recomendación la envió quien mira; la de otra persona no se atribuye a nadie.
  final bool propuestaEsTuya;
  final bool? decidiendo;
  final void Function(bool aceptar) alDecidir;

  @override
  Widget build(BuildContext context) {
    final estiloDeNota = Tipo.cuerpoChico.copyWith(
      color: Tokens.of(context).text2,
    );
    final equipo = loResuelveElEquipo;
    if (propuesta case final enviada? when equipo) {
      return Padding(
        padding: const EdgeInsets.only(top: Espacio.s3),
        child: Text(
          propuestaEsTuya
              ? TextosEnlaceDelGrupo.yaRecomendaste(
                  aceptar: enviada == 'ACEPTAR',
                )
              : TextosEnlaceDelGrupo.yaHayRecomendacion,
          style: estiloDeNota,
        ),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (equipo) ...[
          const SizedBox(height: Espacio.s3),
          Text(TextosEnlaceDelGrupo.decideElEquipo, style: estiloDeNota),
        ],
        const SizedBox(height: Espacio.s3),
        Row(
          children: [
            Expanded(
              child: _Decision(
                etiqueta: equipo
                    ? TextosEnlaceDelGrupo.noRecomendarA(nombre)
                    : TextosEnlaceDelGrupo.rechazarA(nombre),
                boton: Boton(
                  texto: equipo
                      ? TextosEnlaceDelGrupo.recomendarRechazar
                      : TextosEnlaceDelGrupo.rechazar,
                  variante: BotonVariante.secundario,
                  cargando: decidiendo == false,
                  onPressed: decidiendo == null ? () => alDecidir(false) : null,
                ),
              ),
            ),
            const SizedBox(width: Espacio.s2),
            Expanded(
              child: _Decision(
                etiqueta: equipo
                    ? TextosEnlaceDelGrupo.recomendarA(nombre)
                    : TextosEnlaceDelGrupo.aceptarA(nombre),
                boton: Boton(
                  texto: equipo
                      ? TextosEnlaceDelGrupo.recomendarAceptar
                      : TextosEnlaceDelGrupo.aceptar,
                  variante: BotonVariante.primario,
                  cargando: decidiendo == true,
                  onPressed: decidiendo == null ? () => alDecidir(true) : null,
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

/// Un solo botón para el lector de pantalla, con el nombre de la persona: lo que se ve sigue
/// siendo el texto corto.
class _Decision extends StatelessWidget {
  const _Decision({required this.etiqueta, required this.boton});
  final String etiqueta;
  final Boton boton;

  @override
  Widget build(BuildContext context) => Semantics(
    label: etiqueta,
    button: true,
    enabled: boton.onPressed != null,
    onTap: boton.onPressed,
    excludeSemantics: true,
    child: boton,
  );
}
