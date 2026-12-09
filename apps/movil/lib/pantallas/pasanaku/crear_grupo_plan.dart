import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/moleculas/campo_de_fecha.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_textos.dart';

/// Lo que el contrato admite (`EntradaGrupo` en `grupos.yaml`): cupos 3–40, día 1–28.
const cuposMinimos = 3, cuposMaximos = 40, diaDeCobroMaximo = 28;

/// Los valores sugeridos: se ven elegidos desde el principio y se pueden cambiar.
const cuposSugeridos = 10, diaDeCobroSugerido = 5;

/// Una semana después de hoy, sin hora: es una fecha de calendario.
DateTime inicioSugerido([DateTime? hoy]) {
  final h = hoy ?? DateTime.now();
  return DateTime(h.year, h.month, h.day + 7);
}

/// Las tres preguntas del plan del grupo: cuántas personas, qué día se cobra y cuándo
/// empieza. Antes la app las mandaba en silencio (10, el 5, hoy + 7) — auditoría UX-M-03.
class PlanDelGrupo extends StatelessWidget {
  const PlanDelGrupo({
    super.key,
    required this.cupos,
    required this.diaCobro,
    required this.inicio,
    required this.onCupos,
    required this.onDiaCobro,
    required this.onInicio,
    required this.hoy,
    this.errorCupos,
  });

  final int cupos;
  final int diaCobro;
  final DateTime? inicio;
  final ValueChanged<int> onCupos;
  final ValueChanged<int> onDiaCobro;
  final ValueChanged<DateTime?> onInicio;
  final String? errorCupos;

  /// El día de hoy según el reloj de la sesión (`relojDeSesionProvider`), no el del
  /// sistema: con `DateTime.now()` acá la fecha sugerida y el rango del calendario
  /// cambiaban según el día en que se mirara (R3-33).
  final DateTime hoy;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CampoDeSeleccion<int>(
          etiqueta: TextosCrearGrupo.cuposEtiqueta,
          valor: cupos,
          ayuda: TextosCrearGrupo.cuposAyuda,
          error: errorCupos,
          tecladoDeBusqueda: TextInputType.number,
          opciones: [
            for (var n = cuposMinimos; n <= cuposMaximos; n++)
              (valor: n, texto: TextosCrearGrupo.cuposOpcion(n), detalle: null),
          ],
          onElegida: onCupos,
        ),
        const SizedBox(height: Espacio.s5),
        CampoDeSeleccion<int>(
          etiqueta: TextosCrearGrupo.diaEtiqueta,
          valor: diaCobro,
          ayuda: TextosCrearGrupo.diaAyuda,
          tecladoDeBusqueda: TextInputType.number,
          opciones: [
            for (var n = 1; n <= diaDeCobroMaximo; n++)
              (valor: n, texto: TextosCrearGrupo.diaOpcion(n), detalle: null),
          ],
          onElegida: onDiaCobro,
        ),
        const SizedBox(height: Espacio.s5),
        CampoDeFecha(
          etiqueta: TextosCrearGrupo.inicioEtiqueta,
          valor: inicio,
          primera: DateTime(hoy.year, hoy.month, hoy.day),
          ultima: DateTime(hoy.year + 1, hoy.month, hoy.day),
          inicial: inicioSugerido(hoy),
          ayuda: TextosCrearGrupo.inicioAyuda,
          icono: IconosDeMarca.fecha,
          onElegida: onInicio,
        ),
      ],
    );
  }
}
