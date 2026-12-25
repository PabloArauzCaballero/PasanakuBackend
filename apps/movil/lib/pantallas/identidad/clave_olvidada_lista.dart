import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:flutter/material.dart';

import 'textos_de_clave_olvidada.dart';

/// Paso 3: qué cambió, y qué queda en pausa y hasta cuándo.
class PasoLista extends StatelessWidget {
  const PasoLista({super.key, required this.retirosDesde});
  final DateTime? retirosDesde;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Semantics(
        liveRegion: true,
        child: const IntroDePantalla(
          icono: IconosDeMarca.listo,
          titulo: TextosDeClaveOlvidada.listaTitulo,
          explicacion: TextosDeClaveOlvidada.listaExplicacion,
        ),
      ),
      if (retirosDesde case final desde?)
        Alerta(
          tono: Tono.info,
          titulo: TextosDeClaveOlvidada.esperaTitulo,
          detalle: TextosDeClaveOlvidada.esperaDetalle(
            Fecha.formatear(desde.toIso8601String()),
          ),
        ),
    ],
  );
}
