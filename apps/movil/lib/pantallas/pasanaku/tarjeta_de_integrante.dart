import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/colores_de_turno.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'avatar_del_integrante.dart';
import 'etapa_del_integrante.dart';
import 'pantalla_detalle_miembro.dart';
import 'textos_detalle_del_grupo.dart';

/// Un cupo del grupo como tarjeta (2026-10-20): quién lo ocupa, si firmó y su turno.
/// Un cupo libre se ve libre, no se esconde: así se entiende cuánto falta.
/// Tocarla abre el perfil del integrante a pantalla completa: su teléfono y su
/// reputación real, que el servidor muestra solo a quien comparte el grupo.
/// Debajo del nombre, su etapa (H1.S4.M2): solo la etapa, nunca el puntaje.
class TarjetaDeIntegrante extends StatelessWidget {
  const TarjetaDeIntegrante({
    super.key,
    required this.integrante,
    this.grupoId,
    this.nombreGrupo,
    this.ordenDeEtapa,
  });

  final IntegranteDelGrupo integrante;
  final String? grupoId;
  final String? nombreGrupo;

  /// El orden de `integrante.etapa` en el catálogo; nulo si no se conoce.
  final int? ordenDeEtapa;

  String get _nombre => integrante.nombre ?? TextosDetalleDelGrupo.sinNombre;

  String get _estado => switch (integrante.estado) {
    IntegranteDelGrupoEstadoEnum.FIRMADO => TextosDetalleDelGrupo.firmo,
    IntegranteDelGrupoEstadoEnum.PENDIENTE_FIRMA =>
      TextosDetalleDelGrupo.faltaFirmar,
    _ => TextosDetalleDelGrupo.libre,
  };

  bool get _libre => integrante.estado == IntegranteDelGrupoEstadoEnum.LIBRE;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final turno = integrante.turno;
    final etapa = integrante.etapa;
    // El turno (o el estado) a la derecha; con texto grande va debajo del nombre
    // (UX-M-14): al lado le dejaba al nombre un tercio de la tarjeta («Inte…»).
    final apilado = esTextoGrande(context);
    final Widget? marca = turno != null
        ? ExcludeSemantics(child: _Turno(numero: turno))
        : (!_libre
              ? ExcludeSemantics(
                  child: ChipEstado(
                    texto: _estado,
                    tono:
                        integrante.estado ==
                            IntegranteDelGrupoEstadoEnum.FIRMADO
                        ? Tono.ok
                        : Tono.aviso,
                  ),
                )
              : null);
    return Tarjeta(
      etiqueta: _libre
          ? '${TextosDetalleDelGrupo.cupo(integrante.numero)}, ${TextosDetalleDelGrupo.cupoLibre}'
          : TextosDetalleDelGrupo.etiquetaDeTarjeta(_nombre, _estado, turno),
      onTap: _libre ? null : () => _abrirPerfil(context),
      child: Row(
        children: [
          if (_libre)
            CircleAvatar(
              radius: (Espacio.s7 - Espacio.s2) / 2,
              backgroundColor: t.border,
              child: Icon(IconosDeMarca.agregarPersona, color: t.text3),
            )
          else
            // R3-21: nombre, estado y turno ya van en la etiqueta de la tarjeta; sin
            // esto el lector anunciaba el nombre tres veces.
            ExcludeSemantics(
              child: AvatarDelIntegrante(
                nombre: _nombre,
                soyYo: integrante.soyYo,
              ),
            ),
          const SizedBox(width: Espacio.s3),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                ExcludeSemantics(
                  excluding: !_libre,
                  child: Text(
                    _libre ? TextosDetalleDelGrupo.cupoLibre : _nombre,
                    style: Tipo.titulo3.copyWith(
                      color: _libre ? t.text3 : t.text,
                    ),
                    maxLines: apilado ? 2 : 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                Text(
                  [
                    TextosDetalleDelGrupo.cupo(integrante.numero),
                    if (integrante.esOrganizador)
                      TextosDetalleDelGrupo.organiza,
                    if (integrante.soyYo) TextosDetalleDelGrupo.vos,
                  ].join(' · '),
                  style: Tipo.cuerpoChico.copyWith(color: t.text3),
                ),
                if (!_libre && etapa != null) ...[
                  const SizedBox(height: Espacio.s1),
                  EtapaDelIntegranteEnTarjeta(
                    etapa: etapa,
                    orden: ordenDeEtapa,
                  ),
                ],
                if (apilado && marca != null) ...[
                  const SizedBox(height: Espacio.s1),
                  marca,
                ],
              ],
            ),
          ),
          if (!apilado && marca != null) marca,
        ],
      ),
    );
  }

  void _abrirPerfil(BuildContext context) {
    final cupoId = integrante.cupoId ?? integrante.numero.toString();
    final gid = grupoId ?? '';
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => PantallaDetalleMiembro(
          grupoId: gid,
          cupoId: cupoId,
          nombre: _nombre,
          numero: integrante.numero,
          turno: integrante.turno,
          esOrganizador: integrante.esOrganizador,
          soyYo: integrante.soyYo,
          estado: integrante.estado.name,
          nombreGrupo: nombreGrupo,
          usuarioId: integrante.usuarioId,
        ),
      ),
    );
  }
}

/// El turno sobre una superficie neutra con el texto del tema (UX-M-07): el color de
/// esa posición queda como punto de acento. Así el número se lee ≥4,5:1 en los diez
/// colores y en los dos temas.
class _Turno extends StatelessWidget {
  const _Turno({required this.numero});
  final int numero;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Container(
      key: ValueKey('turno-$numero'),
      padding: const EdgeInsets.symmetric(
        horizontal: Espacio.s3,
        vertical: Espacio.s1,
      ),
      decoration: BoxDecoration(
        color: t.surface2,
        border: Border.all(color: t.border, width: Borde.fino),
        borderRadius: BorderRadius.circular(Radios.lg),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: Espacio.s2,
            height: Espacio.s2,
            decoration: BoxDecoration(
              color: ColoresDeTurno.de(numero - 1),
              shape: BoxShape.circle,
            ),
          ),
          const SizedBox(width: Espacio.s1),
          Text(
            TextosDetalleDelGrupo.turno(numero),
            style: Tipo.etiqueta.copyWith(color: t.text),
          ),
        ],
      ),
    );
  }
}
