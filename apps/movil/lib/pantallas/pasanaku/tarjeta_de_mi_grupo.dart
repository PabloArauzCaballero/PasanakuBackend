import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/heroe_de_texto.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'abrir_mi_grupo.dart';
import 'dominio/mis_grupos.dart';
import 'textos.dart';
import 'textos_detalle_del_grupo.dart';

/// Un grupo como tarjeta de billetera (ADR-053): arriba quién es y cómo está, abajo la plata
/// que pide por período como cifra protagonista. Antes era una fila con una «G», el nombre y
/// un chip: no decía cuánto ni invitaba a entrar.
///
/// Solo con lo que el servidor manda (`GrupoMio`): sin turno ni avance inventados.
class TarjetaDeMiGrupo extends ConsumerWidget {
  const TarjetaDeMiGrupo({super.key, required this.grupo});
  final GrupoMio grupo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final nombre = grupo.nombre ?? TextosPasanaku.grupoSinNombre;
    final (etiqueta, tono) = estadoDeGrupo(grupo.estado);
    final monto = grupo.montoAporte;
    return Tarjeta(
      relleno: false,
      etiqueta: 'Grupo $nombre, $etiqueta',
      onTap: () => abrirMiGrupo(context, ref, grupo, nombre: nombre),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Avatar(nombre: nombre, tinte: tinteDe(grupo.grupoId)),
                const SizedBox(width: Espacio.s3),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // Hero compartido: el nombre viaja al título del detalle (H5.S2.M3).
                      HeroeDeTexto(
                        etiqueta: etiquetaDeHeroeDelGrupo(grupo.grupoId),
                        texto: nombre,
                        estilo: Tipo.titulo3.copyWith(color: t.text),
                        maxLineas: 2,
                      ),
                      const SizedBox(height: Espacio.s1),
                      DatoConIcono(
                        icono: grupo.esOrganizador
                            ? IconosDeMarca.bandera
                            : IconosDeMarca.persona,
                        texto: grupo.esOrganizador
                            ? TextosPasanaku.organizasEsteGrupo
                            : TextosPasanaku.participasEnEsteGrupo,
                      ),
                      const SizedBox(height: Espacio.s2),
                      ChipEstado(texto: etiqueta, tono: tono),
                    ],
                  ),
                ),
              ],
            ),
          ),
          // La franja de abajo: la cifra del grupo y la flecha de entrar.
          DecoratedBox(
            decoration: BoxDecoration(
              color: t.surface2,
              borderRadius: const BorderRadius.vertical(
                bottom: Radius.circular(Radios.lg),
              ),
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: Espacio.s4,
                vertical: Espacio.s3,
              ),
              child: Row(
                children: [
                  if (monto != null) ...[
                    const IconoEnDisco(icono: IconosDeMarca.periodo),
                    const SizedBox(width: Espacio.s3),
                  ],
                  Expanded(
                    child: monto == null
                        ? Text(
                            TextosPasanaku.verEstadoDelGrupo,
                            style: Tipo.cuerpo.copyWith(color: t.text2),
                          )
                        : Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                TextosPasanaku.etiquetaAportePorPeriodo,
                                style: Tipo.cuerpoChico.copyWith(
                                  color: t.text2,
                                ),
                              ),
                              Monto(
                                monto: monto,
                                moneda: grupo.moneda ?? 'BOB',
                                etiqueta:
                                    TextosPasanaku.etiquetaAportePorPeriodo,
                                estilo: Tipo.cifra.copyWith(color: t.text),
                              ),
                            ],
                          ),
                  ),
                  Icon(IconosDeMarca.seguir, color: t.text2),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// El estado de MI participación en el grupo (`Participacion.estado`, catálogo
/// `ck_participante_estado`). UX-M-20: cada código tiene su texto; uno que no está en el
/// catálogo NO se pinta crudo ni se disfraza de «En proceso»: se dice que no está
/// disponible.
(String, Tono) estadoDeGrupo(String estado) => switch (estado) {
  'ACTIVO' => ('Activo', Tono.ok),
  'ACEPTADO_PENDIENTE_FIRMA' => ('Falta firmar', Tono.aviso),
  'EN_MORA' => ('Con deuda', Tono.aviso),
  'SUSPENDIDO' => ('Suspendido', Tono.aviso),
  'INVITADO' => ('Invitación sin responder', Tono.info),
  'POSTULANTE' => ('Pediste entrar', Tono.info),
  'RETIRADO' => ('Te retiraste', Tono.info),
  'EXPULSADO' => ('Ya no participás', Tono.aviso),
  'REEMPLAZADO' => ('Tu cupo pasó a otra persona', Tono.info),
  _ => (TextosDetalleDelGrupo.estadoNoDisponible, Tono.info),
};
