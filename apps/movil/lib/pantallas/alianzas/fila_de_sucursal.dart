import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/sucursal.dart';
import 'textos_de_retiro.dart';

/// Una sucursal: nombre, dirección, a cuánto está y si atiende ahora (con palabras, no solo con
/// color). Con varias, se elige tocándola; la elegida lleva un tilde. Solo pinta y avisa.
class FilaDeSucursal extends StatelessWidget {
  const FilaDeSucursal({
    super.key,
    required this.sucursal,
    required this.ahora,
    this.elegida,
    this.alTocar,
    this.conHorario = true,
  });

  final SucursalDeRetiro sucursal;
  final DateTime ahora;

  /// `null` si no hay nada que elegir (una sola).
  final bool? elegida;
  final VoidCallback? alTocar;

  /// `false` donde hay que elegir rápido: queda si atiende ahora.
  final bool conHorario;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final s = sucursal;
    final marcada = elegida ?? false;
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    final horarios = TextosDeRetiro.horarios(s);
    return MergeSemantics(
      child: Semantics(
        button: alTocar != null,
        selected: elegida,
        inMutuallyExclusiveGroup: elegida == null ? null : true,
        child: InkWell(
          key: ValueKey('sucursal-${s.id}'),
          onTap: alTocar,
          borderRadius: BorderRadius.circular(Radios.md),
          child: Container(
            padding: EdgeInsets.symmetric(
              vertical: Espacio.s3,
              horizontal: elegida == null ? 0 : Espacio.s3,
            ),
            decoration: BoxDecoration(
              color: marcada ? t.brandBg : null,
              borderRadius: BorderRadius.circular(Radios.md),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(
                  // Un círculo vacío dice «se puede elegir»; un alfiler, no.
                  elegida == null
                      ? IconosDeMarca.ubicacion
                      : marcada
                      ? IconosDeMarca.listo
                      : IconosDeMarca.circulo,
                  size: Espacio.s5 - Espacio.s1,
                  color: marcada ? t.brandTexto : t.text2,
                ),
                const SizedBox(width: Espacio.s3),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        s.nombre,
                        style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                      ),
                      Text(TextosDeRetiro.direccion(s), style: chico),
                      if (TextosDeRetiro.ahora(s, ahora) case final a?)
                        Text(
                          a.texto,
                          style: chico.copyWith(
                            color: a.abierta ? t.okTexto : t.text2,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      if (conHorario)
                        for (final h in horarios) Text(h, style: chico),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
