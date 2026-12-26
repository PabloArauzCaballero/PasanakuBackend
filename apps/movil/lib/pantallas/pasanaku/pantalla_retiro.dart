import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import 'aporte/dominio/proveedores_de_obligaciones.dart';
import '../../dominio/errores.dart';
import '../../dominio/errores_del_retiro_del_grupo.dart';
import 'como_quedarias.dart';
import 'dominio/cu65_solicitar_retiro.dart';
import 'dominio/previa_de_retiro.dart';
import 'impedimento_para_salir.dart';
import 'retiro_pedido.dart';
import 'textos.dart';
import 'textos_de_tramites_del_grupo.dart';

/// CU-65 · solicitar el retiro. La posición se muestra ANTES de confirmar y con el
/// texto exacto que llega — nunca se recalcula del lado del cliente.
class PantallaRetiro extends ConsumerStatefulWidget {
  const PantallaRetiro({
    super.key,
    required this.grupoId,
    required this.participanteId,
  });
  final String grupoId;
  final String participanteId;

  @override
  ConsumerState<PantallaRetiro> createState() => _PantallaRetiroState();
}

class _PantallaRetiroState extends ConsumerState<PantallaRetiro> {
  final _motivo = TextEditingController();

  /// La cuenta que la persona vio y confirmó: es la que se le repite cuando el retiro queda pedido.
  PreviaDeRetiro? _confirmada;

  @override
  void dispose() {
    _motivo.dispose();
    super.dispose();
  }

  /// Vuelve al formulario, con el motivo que ya escribió, si el servidor ya no ve deuda.
  void _volverAPedirlo() {
    ref.invalidate(obligacionesAbiertasProvider(widget.participanteId));
    ref.invalidate(previaDeRetiroProvider(widget.grupoId));
    ref.invalidate(solicitarRetiroProvider);
  }

  /// Retirarse no se deshace: la hoja repite la consecuencia antes de enviar.
  void _confirmar(PreviaDeRetiro previa) => HojaDeConfirmacion.mostrar<void>(
    context,
    hoja: HojaDeConfirmacion(
      titulo: TextosDeTramitesDelGrupo.retiroConfirmarTitulo,
      detalle: Alerta(
        titulo: switch (ComoQuedarias.importeDe(previa)) {
          null => TextosDeTramitesDelGrupo.siTeRetirasAhora,
          final i => TextosDeTramitesDelGrupo.teDevolvemos(
            i,
            exacto: previa.momento == PreviaDeRetiroMomentoEnum.AL_INSTANTE,
          ),
        },
        detalle:
            '${ComoQuedarias.detalleDe(previa)}\n${TextosDeTramitesDelGrupo.retiroConsecuencia}',
        tono: Tono.aviso,
      ),
      textoConfirmar: TextosDeTramitesDelGrupo.retiroConfirmarBoton,
      peligro: true,
      onConfirmar: () {
        Navigator.of(context).pop();
        _confirmada = previa;
        ref
            .read(solicitarRetiroProvider.notifier)
            .enviar(
              grupoId: widget.grupoId,
              participanteId: widget.participanteId,
              motivo: _motivo.text.trim(),
              loQueVio: previa,
            );
      },
    ),
  );

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(solicitarRetiroProvider);
    final resultado = estado.value;
    final previa = ref.watch(previaDeRetiroProvider(widget.grupoId));
    // La cuenta que confirmó ya no vale: se pide la de ahora, para que la vea y decida otra vez.
    ref.listen(solicitarRetiroProvider, (_, ahora) {
      if (ahora.error case ErrorDeApi(codigo: laCuentaCambio)) {
        ref.invalidate(previaDeRetiroProvider(widget.grupoId));
      }
    });
    final impedimento =
        Impedimento.delRechazo(estado.error) ??
        Impedimento.delRechazo(previa.error);
    final motivoCorto = _motivo.text.trim().length < 10;
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      // La acción, anclada abajo como en pedir cupo: dentro del cuerpo, para que
      // suba con el teclado mientras se escribe.
      body: PantallaConCabecera(
        titulo: TextosPasanaku.tituloRetiro,
        // El pie (`BarraDeAccion`) respeta el área segura de abajo por su cuenta.
        cuerpo: SafeArea(
          top: false,
          bottom: resultado != null,
          child: resultado != null
              ? RetiroPedido(
                  posicion: resultado.posicion.name,
                  loQueVio: _confirmada!,
                )
              : impedimento != null
              ? CuerpoConPie(
                  relleno: const EdgeInsets.all(Espacio.s4),
                  cuerpo: [
                    ImpedimentoParaSalir(
                      impedimento: impedimento,
                      grupoId: widget.grupoId,
                      participanteId: widget.participanteId,
                    ),
                  ],
                  pie: BarraDeAccion(
                    hijo: Boton(
                      texto: impedimento.porCuotaVencida
                          ? TextosDeTramitesDelGrupo.yaLaPague
                          : TextosDeTramitesDelGrupo.yaLoComplete,
                      expandido: true,
                      cargando: previa.isLoading,
                      onPressed: _volverAPedirlo,
                    ),
                  ),
                )
              // UX-M-14: con texto > 1,3× el pie entra al desplazamiento. Antes el
              // formulario no se desplazaba y al 200 % se salía de la pantalla.
              : CuerpoConPie(
                  relleno: const EdgeInsets.all(Espacio.s4),
                  cuerpo: [
                    const IntroDePantalla(
                      icono: IconosDeMarca.sale,
                      titulo: TextosDeTramitesDelGrupo.retiroTitulo,
                      explicacion: TextosDeTramitesDelGrupo.retiroExplicacion,
                      peligro: true,
                    ),
                    ComoQuedarias(grupoId: widget.grupoId),
                    const SizedBox(height: Espacio.s4),
                    Tarjeta(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Campo(
                            etiqueta: TextosPasanaku.motivoRetiro,
                            controlador: _motivo,
                            lineas: 3,
                            onChanged: (_) => setState(() {}),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: Espacio.s4),
                    if (estado.hasError)
                      EstadoError(
                        titulo: TextosDeTramitesDelGrupo.noSePidio,
                        error: estado.error!,
                        reintentar: () =>
                            ref.invalidate(solicitarRetiroProvider),
                      ),
                  ],
                  pie: BarraDeAccion(
                    hijo: Boton(
                      texto: TextosPasanaku.pedirRetiro,
                      variante: BotonVariante.peligro,
                      expandido: true,
                      cargando: estado.isLoading,
                      motivoDeBloqueo: !previa.hasValue
                          ? TextosDeTramitesDelGrupo.primeroLaCuenta
                          : motivoCorto
                          ? TextosDeTramitesDelGrupo.motivoCorto
                          : null,
                      onPressed: motivoCorto || !previa.hasValue
                          ? null
                          : () => _confirmar(previa.requireValue),
                    ),
                  ),
                ),
        ),
      ),
    );
  }
}
