import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/pregunta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_plan.dart';
import 'crear_grupo_resumen.dart';
import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_textos.dart';
import 'grilla_de_opciones.dart';
import 'opciones_de_grupo.dart';
import 'pantalla_crear_grupo.dart';
import 'selector_de_etapa_minima.dart';
import 'textos.dart';
import 'tope_del_recargo.dart';

/// Los tres pasos del asistente «Crear grupo» (H6.S2.M3). Cada uno devuelve su contenido; la
/// barra de pasos, la vista previa y la acción las pone `FormularioCrearGrupo`.
/// [alCambiar] reconstruye el formulario cuando se escribe o se elige algo.

/// Paso 1 · nombre del grupo, aporte y tope opcional del recargo por atraso.
List<Widget> pasoNombreYAporte(
  PantallaCrearGrupoControles controles,
  ErroresDeCampo enCampo,
  VoidCallback alCambiar,
) {
  void cambiar(void Function() f) {
    f();
    alCambiar();
  }

  return [
    Pregunta(
      etiqueta: TextosPasanaku.nombreDelGrupo,
      control: Campo(
        etiqueta: '',
        controlador: controles.nombre,
        error: enCampo.nombre,
        onChanged: (_) => alCambiar(),
      ),
    ),
    const SizedBox(height: Espacio.s5),
    Pregunta(
      etiqueta: TextosPasanaku.montoAporte,
      ayuda: ayudaDelFondo(controles.monto, controles.cupos),
      control: CampoMonto(
        etiqueta: '',
        error: enCampo.monto,
        // El ListView desmonta lo que sale de vista; al volver de otro paso, también.
        valorInicial: controles.monto?.replaceFirst('.', ','),
        onChanged: (v) => cambiar(() => controles.monto = v),
      ),
    ),
    const SizedBox(height: Espacio.s5),
    CampoTopeDelRecargo(
      controlador: controles.tope,
      errorDelServidor: enCampo.tope,
      onChanged: alCambiar,
    ),
  ];
}

/// Paso 2 · periodicidad y plan (cupos, día de cobro, inicio).
List<Widget> pasoPlan(
  PantallaCrearGrupoControles controles,
  ErroresDeCampo enCampo,
  VoidCallback alCambiar,
) {
  void cambiar(void Function() f) {
    f();
    alCambiar();
  }

  return [
    Pregunta(
      etiqueta: TextosPasanaku.periodicidad,
      control: GrillaDeOpciones(
        opciones: [
          for (final e in periodicidades.entries)
            (clave: e.key, titulo: e.value.nombre, detalle: e.value.alAno),
        ],
        elegida: controles.periodicidad,
        onElegir: (v) => cambiar(() => controles.periodicidad = v),
      ),
    ),
    const SizedBox(height: Espacio.s5),
    PlanDelGrupo(
      cupos: controles.cupos,
      diaCobro: controles.diaCobro,
      inicio: controles.fechaDeInicio,
      hoy: controles.hoy,
      errorCupos: enCampo.cupos,
      onCupos: (v) => cambiar(() => controles.cupos = v),
      onDiaCobro: (v) => cambiar(() => controles.diaCobro = v),
      onInicio: (v) => cambiar(() => controles.fechaDeInicio = v),
    ),
  ];
}

/// Paso 3 · revisar: el aporte protagonista, el resumen y la etapa mínima.
List<Widget> pasoRevision(
  BuildContext context,
  PantallaCrearGrupoControles controles,
  String? resumen,
) {
  return [
    // El aporte como protagonista: es lo que la persona se está comprometiendo a
    // pagar cada periodo. Sale del contrato tal cual, sin pasar por un `double`.
    // `resumen` es nulo si el importe no se puede formatear: no se dibuja a medias.
    if (resumen != null && controles.monto != null) ...[
      Text(
        TextosCrearGrupo.aportePorPeriodo,
        style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
      ),
      Monto(
        monto: controles.monto!,
        moneda: 'BOB',
        etiqueta: TextosCrearGrupo.aportePorPeriodo,
        estilo: Tipo.titulo1.copyWith(color: Tokens.of(context).text),
      ),
      const SizedBox(height: Espacio.s5),
    ],
    if (resumen != null) ...[
      Alerta(
        titulo: TextosCrearGrupo.resumenTitulo,
        detalle:
            '$resumen\n${resumenDelTope(leerTope(controles.tope.text).monto)}',
      ),
      const SizedBox(height: Espacio.s5),
    ],
    const SelectorDeEtapaMinima(),
  ];
}
