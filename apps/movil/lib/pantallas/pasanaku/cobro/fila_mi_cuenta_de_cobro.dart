import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../identidad/fila_de_accion_de_perfil.dart';
import 'pantalla_mi_cuenta_de_cobro.dart';
import 'textos_del_cobro.dart';

/// CORR-A H2 · la entrada a «Mi cuenta de cobro» desde el perfil. Vive con el cobro (y no en
/// identidad) para que el perfil solo la monte: la fila no lee la cuenta, así abrir el perfil
/// no deja un rastro de lectura de datos bancarios (regla 90.2.7) sin que nadie los mire.
class FilaMiCuentaDeCobro extends StatelessWidget {
  const FilaMiCuentaDeCobro({super.key});

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const TituloDeSeccion(titulo: TextosDelCobro.seccionDelPerfil),
      GrupoDeFilas(
        filas: [
          FilaDeAccionDePerfil(
            claveSemantica: const ValueKey('perfil-fila-cuenta-de-cobro'),
            icono: IconosDeMarca.entregaDelFondo,
            texto: TextosDelCobro.tituloMiCuenta,
            pista: TextosDelCobro.pistaMiCuenta,
            onPressed: () => context.push(rutaMiCuentaDeCobro),
          ),
        ],
      ),
    ],
  );
}
