import 'package:aportaya_diseno/atomos/progreso.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';

import 'dominio/racha_y_avance.dart';
import 'textos_de_racha.dart';

class TarjetaDeAvanceDelGrupo extends StatelessWidget {
  const TarjetaDeAvanceDelGrupo({super.key, required this.avance});
  final AvanceDelGrupo avance;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            header: true,
            child: Text(
              TextosDeRacha.seccionAvance,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosDeRacha.pagaron(avance.pagaron, avance.total),
            style: Tipo.cifraGrande.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s3),
          Progreso(
            valor: avance.fraccion,
            etiqueta: TextosDeRacha.etiquetaProgreso,
          ),
          const SizedBox(height: Espacio.s3),
          Text(
            avance.completo
                ? TextosDeRacha.completo
                : TextosDeRacha.falta(avance.total - avance.pagaron),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (!avance.completo) ...[
            const SizedBox(height: Espacio.s3),
            if (avance.faltanVisible && avance.faltan.isNotEmpty) ...[
              Text(
                TextosDeRacha.faltanTitulo,
                style: Tipo.cuerpoChico.copyWith(
                  color: t.text,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: Espacio.s1),
              for (final alias in avance.faltan)
                Padding(
                  padding: const EdgeInsets.only(bottom: Espacio.s1),
                  child: Text(
                    alias,
                    style: Tipo.cuerpoChico.copyWith(color: t.text),
                  ),
                ),
            ] else if (!avance.faltanVisible)
              Text(
                TextosDeRacha.faltanOculto,
                style: Tipo.cuerpoChico.copyWith(color: t.text3),
              ),
          ],
        ],
      ),
    );
  }
}

class FilaDeInsignia extends StatelessWidget {
  const FilaDeInsignia({super.key, required this.insignia});
  final InsigniaDeLaPersona insignia;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estado = insignia.conseguida
        ? TextosDeRacha.conseguida
        : TextosDeRacha.pendiente;
    return Semantics(
      container: true,
      label: '${insignia.nombre}. $estado. ${insignia.descripcion}',
      child: ExcludeSemantics(
        child: Tarjeta(
          nivel: NivelDeTarjeta.plana,
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(
                insignia.conseguida
                    ? IconosDeMarca.verificada
                    : IconosDeMarca.candado,
                color: insignia.conseguida ? t.accentTexto : t.text3,
              ),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      insignia.nombre,
                      style: Tipo.cuerpo.copyWith(
                        color: t.text,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    Text(
                      insignia.descripcion,
                      style: Tipo.cuerpoChico.copyWith(color: t.text2),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: Espacio.s2),
              Text(
                estado,
                style: Tipo.cuerpoChico.copyWith(
                  color: insignia.conseguida ? t.accentTexto : t.text3,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
