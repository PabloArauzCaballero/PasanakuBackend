import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/cara_del_carril.dart';
import 'foto_pendiente_kyc.dart';
import 'texto_completar_kyc.dart';
import 'textos_de_nivel_completo.dart';

/// La prueba de vida nueva que pide el nivel completo, una fila por foto que falta.
class FotosDelPedido extends StatelessWidget {
  const FotosDelPedido({
    super.key,
    required this.faltan,
    required this.subiendo,
    required this.onCapturar,
  });

  final List<CaraDelCarril> faltan;
  final Set<CaraDelCarril> subiendo;
  final ValueChanged<CaraDelCarril> onCapturar;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const Text(TextosDeNivelCompleto.faltanFotos, style: Tipo.titulo3),
      const SizedBox(height: Espacio.s3),
      Tarjeta(
        child: Column(
          children: [
            for (final cara in faltan)
              FotoPendienteKyc(
                titulo: switch (cara) {
                  CaraDelCarril.perfilIzquierdo =>
                    TextoCompletarKyc.perfilIzquierdo,
                  CaraDelCarril.perfilDerecho =>
                    TextoCompletarKyc.perfilDerecho,
                  _ => TextosDeNivelCompleto.selfie,
                },
                consejo: switch (cara) {
                  CaraDelCarril.perfilIzquierdo =>
                    TextoCompletarKyc.consejoIzquierdo,
                  CaraDelCarril.perfilDerecho =>
                    TextoCompletarKyc.consejoDerecho,
                  _ => TextosDeNivelCompleto.consejoSelfie,
                },
                cargando: subiendo.contains(cara),
                onPressed: () => onCapturar(cara),
              ),
          ],
        ),
      ),
    ],
  );
}
