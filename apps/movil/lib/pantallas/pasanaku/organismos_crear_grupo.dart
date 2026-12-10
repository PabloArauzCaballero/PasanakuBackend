import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_pasos.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/item_pasanaku.dart';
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
        final paso = controles.paso;
        final ultimo = paso == TextosCrearGrupo.pasos.length - 1;
        // UX-M-14: con texto > 1,3× el pie (rechazo + acción) entra al desplazamiento.
        return CuerpoConPie(
          relleno: const EdgeInsets.fromLTRB(
            Espacio.s4,
            Espacio.s3,
            Espacio.s4,
            Espacio.s5,
          ),
          cuerpo: [
            BarraDePasos(
              total: TextosCrearGrupo.pasos.length,
              actual: paso + 1,
              nombre: TextosCrearGrupo.pasos[paso],
            ),
            const SizedBox(height: Espacio.s4),
            // Qué se arma acá y qué pasa después, antes de la primera pregunta.
            if (paso == 0)
              const IntroDePantalla(
                icono: IconosDeMarca.grupos,
                titulo: TextosDeConversion.crearTitulo,
                explicacion: TextosDeConversion.crearExplicacion,
              ),
            // Vista previa: así se va a ver el grupo en «Mis grupos» (rueda de tantos turnos
            // como cupos). Solo refleja lo que se escribe; no calcula nada.
            ItemPasanaku(
              nombre: controles.nombre.text.trim().isEmpty
                  ? TextosDeConversion.vistaPreviaSinNombre
                  : controles.nombre.text.trim(),
              rol: TextosDeConversion.vistaPreviaRol,
              avance: 0,
              estado: TextosDeConversion.vistaPreviaEstado,
              tono: Tono.info,
              turnos: controles.cupos,
            ),
            const SizedBox(height: Espacio.s5),
            if (paso == 0) ...[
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
                  // El ListView desmonta lo que sale de vista; al volver de otro paso, también.
                  valorInicial: controles.monto?.replaceFirst('.', ','),
                  onChanged: (v) => setState(() => controles.monto = v),
                ),
              ),
            ] else if (paso == 1) ...[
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
                  onElegir: (v) => setState(() => controles.periodicidad = v),
                ),
              ),
              const SizedBox(height: Espacio.s5),
              PlanDelGrupo(
                cupos: controles.cupos,
                diaCobro: controles.diaCobro,
                inicio: controles.fechaDeInicio,
                hoy: controles.hoy,
                errorCupos: enCampo.cupos,
                onCupos: (v) => setState(() => controles.cupos = v),
                onDiaCobro: (v) => setState(() => controles.diaCobro = v),
                onInicio: (v) => setState(() => controles.fechaDeInicio = v),
              ),
            ] else ...[
              // El aporte como protagonista: es lo que la persona se está comprometiendo a
              // pagar cada periodo. Sale del contrato tal cual, sin pasar por un `double`.
              // `resumen` es nulo si el importe no se puede formatear: no se dibuja a medias.
              if (resumen != null && controles.monto != null) ...[
                Text(
                  TextosCrearGrupo.aportePorPeriodo,
                  style: Tipo.cuerpoChico.copyWith(
                    color: Tokens.of(context).text2,
                  ),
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
                  detalle: resumen,
                ),
                const SizedBox(height: Espacio.s5),
              ],
              const SelectorDeEtapaMinima(),
            ],
          ],
          pie: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              // Carril H3: el rechazo se dice arriba de la acción, siempre visible.
              if (rechazo != null)
                RechazoAlCrear(
                  error: rechazo,
                  enElFormulario: senalaUnCampo(rechazo),
                ),
              BarraDeAccion(
                hijo: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (!ultimo)
                      Boton(
                        texto: TextosCrearGrupo.continuar,
                        variante: BotonVariante.primario,
                        expandido: true,
                        // Un botón apagado dice por qué (pasanaku-diseno §4).
                        motivoDeBloqueo:
                            paso == 0 && !controles.nombreYMontoListos
                            ? TextosCrearGrupo.continuarBloqueado
                            : null,
                        onPressed: paso == 0 && !controles.nombreYMontoListos
                            ? null
                            : () => controles.paso = paso + 1,
                      )
                    else
                      Boton(
                        texto: TextosPasanaku.crearGrupoBoton,
                        variante: BotonVariante.primario,
                        expandido: true,
                        cargando: estado.isLoading,
                        motivoDeBloqueo: controles.completo
                            ? null
                            : TextosDeConversion.crearBloqueado,
                        onPressed: controles.completo ? onEnviar : null,
                      ),
                    if (paso > 0) ...[
                      const SizedBox(height: Espacio.s2),
                      Boton(
                        texto: TextosCrearGrupo.atras,
                        variante: BotonVariante.fantasma,
                        expandido: true,
                        onPressed: estado.isLoading
                            ? null
                            : () => controles.paso = paso - 1,
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}
