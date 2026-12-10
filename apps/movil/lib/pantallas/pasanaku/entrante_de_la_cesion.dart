import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_traspaso.dart';

/// Quien recibe el cupo en la tarjeta de cesión: avatar, nombre y su estado en palabras.
class EntranteDeLaCesion extends StatelessWidget {
  const EntranteDeLaCesion(this.quien, {super.key});
  final IntegranteDelGrupo quien;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombre = quien.nombre ?? TextosDelTraspaso.sinNombre;
    final firmo = quien.estado == IntegranteDelGrupoEstadoEnum.FIRMADO;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Avatar(nombre: nombre),
        const SizedBox(width: Espacio.s3),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(nombre, style: Tipo.titulo3.copyWith(color: t.text)),
              const SizedBox(height: Espacio.s2),
              Wrap(
                spacing: Espacio.s2,
                runSpacing: Espacio.s2,
                children: [
                  const ChipEstado(
                    texto: TextosDelTraspaso.integranteDelGrupo,
                    tono: Tono.ok,
                    icono: IconosDeMarca.verificada,
                  ),
                  ChipEstado(
                    texto: firmo
                        ? TextosDelTraspaso.firmoReglamento
                        : TextosDelTraspaso.faltaFirmar,
                    tono: firmo ? Tono.ok : Tono.aviso,
                  ),
                  if (quien.esOrganizador)
                    const ChipEstado(texto: TextosDelTraspaso.organiza),
                ],
              ),
            ],
          ),
        ),
      ],
    );
  }
}
