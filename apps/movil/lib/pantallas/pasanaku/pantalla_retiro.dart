import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import 'dominio/cu65_solicitar_retiro.dart';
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
  bool _aceptaPlan = false;

  @override
  void dispose() {
    _motivo.dispose();
    super.dispose();
  }

  String _textoPosicion(String posicion) => switch (posicion) {
    'ACREEDORA' => TextosPasanaku.posicionAcreedora,
    'DEUDORA' => TextosPasanaku.posicionDeudora,
    _ => TextosPasanaku.posicionNeutra,
  };

  /// Retirarse no se deshace: la hoja repite la consecuencia antes de enviar.
  void _confirmar() => HojaDeConfirmacion.mostrar<void>(
    context,
    hoja: HojaDeConfirmacion(
      titulo: TextosDeTramitesDelGrupo.retiroConfirmarTitulo,
      detalle: const Alerta(
        titulo: TextosDeTramitesDelGrupo.retiroTitulo,
        detalle: TextosDeTramitesDelGrupo.retiroExplicacion,
        tono: Tono.aviso,
      ),
      textoConfirmar: TextosDeTramitesDelGrupo.retiroConfirmarBoton,
      peligro: true,
      onConfirmar: () {
        Navigator.of(context).pop();
        ref
            .read(solicitarRetiroProvider.notifier)
            .enviar(
              grupoId: widget.grupoId,
              participanteId: widget.participanteId,
              motivo: _motivo.text.trim(),
              aceptaPlanDePago: _aceptaPlan,
            );
      },
    ),
  );

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(solicitarRetiroProvider);
    final resultado = estado.value;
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
              ? Padding(
                  padding: const EdgeInsets.all(Espacio.s4),
                  child: EstadoDeTramite(
                    icono: resultado.posicion.name == 'DEUDORA'
                        ? IconosDeMarca.estadoAviso
                        : IconosDeMarca.verificada,
                    tono: resultado.posicion.name == 'DEUDORA'
                        ? Tono.aviso
                        : Tono.ok,
                    titulo: TextosDeTramitesDelGrupo.posicionDeRetiro(
                      resultado.posicion.name,
                    ),
                    detalle: _textoPosicion(resultado.posicion.name),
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
                          const SizedBox(height: Espacio.s3),
                          Casilla(
                            etiqueta: TextosPasanaku.aceptoPlanDePago,
                            valor: _aceptaPlan,
                            onChanged: (v) => setState(() => _aceptaPlan = v),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: Espacio.s4),
                    if (estado.hasError)
                      EstadoError(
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
                      motivoDeBloqueo: motivoCorto
                          ? TextosDeTramitesDelGrupo.motivoCorto
                          : null,
                      onPressed: motivoCorto ? null : _confirmar,
                    ),
                  ),
                ),
        ),
      ),
    );
  }
}
