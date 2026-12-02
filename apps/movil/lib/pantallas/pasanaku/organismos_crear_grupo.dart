import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto.dart';
import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/pregunta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'crear_grupo_plan.dart';
import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_resumen.dart';
import 'crear_grupo_textos.dart';
import 'grilla_de_opciones.dart';
import 'grupo_creado.dart';
import 'opciones_de_grupo.dart';
import 'pantalla_crear_grupo.dart';
import 'rechazo_al_crear.dart';
import 'selector_de_etapa_minima.dart';
import 'textos_de_conversion.dart';
import 'textos.dart';

/// El formulario, como conversación: una pregunta por bloque, las opciones
/// excluyentes como tarjetas elegibles, y la acción anclada abajo para que no haya
/// que desplazarse hasta el final para descubrir que existe.
class FormularioCrearGrupo extends StatelessWidget {
  const FormularioCrearGrupo({
    super.key,
    required this.estado,
    required this.resultado,
    required this.onEnviar,
    required this.controles,
  });
  final AsyncValue<dynamic> estado;
  final dynamic resultado;
  final Future<void> Function() onEnviar;
  final PantallaCrearGrupoControles controles;

  @override
  Widget build(BuildContext context) {
    if (resultado != null) {
      return GrupoCreado(
        grupoId: '${resultado.grupoId}',
        fondoPorPeriodo: resultado.fondoPorPeriodo as String,
      );
    }
    return StatefulBuilder(
      builder: (context, setState) {
        final rechazo = estado.hasError && !estado.isLoading
            ? estado.error
            : null;
        final enCampo = erroresDeCampo(
          rechazo,
          monto: controles.monto,
          cupos: controles.cupos,
        );
        final resumen = resumenDelGrupo(
          cupos: controles.cupos,
          monto: controles.monto,
          periodicidad: controles.periodicidad,
          inicio: controles.fechaDeInicio,
        );
        return Column(
          children: [
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(
                  Espacio.s4,
                  Espacio.s3,
                  Espacio.s4,
                  Espacio.s5,
                ),
                children: [
                  // Qué se arma acá y qué pasa después, antes de la primera pregunta.
                  const IntroDePantalla(
                    icono: IconosDeMarca.grupos,
                    titulo: TextosDeConversion.crearTitulo,
                    explicacion: TextosDeConversion.crearExplicacion,
                  ),
                  Pregunta(
                    etiqueta: TextosPasanaku.nombreDelGrupo,
                    control: Campo(
                      etiqueta: '',
                      controlador: controles.nombre,
                      error: enCampo.nombre,
                      onChanged: (_) => setState(() {}),
                    ),
                  ),
                  const SizedBox(height: Espacio.s5),
                  Pregunta(
                    etiqueta: TextosPasanaku.montoAporte,
                    ayuda: ayudaDelFondo(controles.monto, controles.cupos),
                    control: CampoMonto(
                      etiqueta: '',
                      error: enCampo.monto,
                      // El ListView desmonta lo que sale de vista.
                      valorInicial: controles.monto?.replaceFirst('.', ','),
                      onChanged: (v) => setState(() => controles.monto = v),
                    ),
                  ),
                  const SizedBox(height: Espacio.s5),
                  Pregunta(
                    etiqueta: TextosPasanaku.periodicidad,
                    control: GrillaDeOpciones(
                      opciones: [
                        for (final e in periodicidades.entries)
                          (
                            clave: e.key,
                            titulo: e.value.nombre,
                            detalle: e.value.alAno,
                          ),
                      ],
                      elegida: controles.periodicidad,
                      onElegir: (v) =>
                          setState(() => controles.periodicidad = v),
                    ),
                  ),
                  const SizedBox(height: Espacio.s5),
                  PlanDelGrupo(
                    cupos: controles.cupos,
                    diaCobro: controles.diaCobro,
                    inicio: controles.fechaDeInicio,
                    errorCupos: enCampo.cupos,
                    onCupos: (v) => setState(() => controles.cupos = v),
                    onDiaCobro: (v) => setState(() => controles.diaCobro = v),
                    onInicio: (v) =>
                        setState(() => controles.fechaDeInicio = v),
                  ),
                  const SizedBox(height: Espacio.s5),
                  Pregunta(
                    etiqueta: TextosPasanaku.modalidadTurnos,
                    control: GrillaDeOpciones(
                      columnas: 1,
                      opciones: [
                        for (final e in modalidades.entries)
                          (
                            clave: e.key,
                            titulo: e.value.nombre,
                            detalle: e.value.detalle,
                          ),
                      ],
                      elegida: controles.modalidad,
                      onElegir: (v) => setState(() => controles.modalidad = v),
                    ),
                  ),
                  const SizedBox(height: Espacio.s5),
                  const SelectorDeEtapaMinima(),
                  const SizedBox(height: Espacio.s5),
                  Casilla(
                    etiqueta: TextosPasanaku.permitePermutas,
                    valor: controles.permitePermutas,
                    onChanged: (v) =>
                        setState(() => controles.permitePermutas = v),
                  ),
                  if (resumen != null) ...[
                    const SizedBox(height: Espacio.s5),
                    Alerta(
                      titulo: TextosCrearGrupo.resumenTitulo,
                      detalle: resumen,
                    ),
                  ],
                ],
              ),
            ),
            // Carril H3: el rechazo se dice arriba de la acción, siempre visible.
            if (rechazo != null)
              RechazoAlCrear(
                error: rechazo,
                enElFormulario: senalaUnCampo(rechazo),
              ),
            BarraDeAccion(
              hijo: Boton(
                texto: TextosPasanaku.crearGrupoBoton,
                variante: BotonVariante.primario,
                expandido: true,
                cargando: estado.isLoading,
                // Un botón apagado dice por qué (pasanaku-diseno §4).
                motivoDeBloqueo: controles.completo
                    ? null
                    : TextosDeConversion.crearBloqueado,
                onPressed: controles.completo ? onEnviar : null,
              ),
            ),
          ],
        );
      },
    );
  }
}
