import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/lectura_de_la_tienda.dart';
import 'foto_de_la_oferta.dart';
import 'textos_del_socio.dart';

/// La cabecera de la página del socio: logo (o sus iniciales si no hay o no carga), nombre,
/// que es un negocio verificado, su categoría, cómo lo calificaron, sus ventas y su descripción. Solo lo que el contrato da (respuesta mínima:
/// nunca documento ni contacto).
class CabeceraDelSocio extends ConsumerWidget {
  const CabeceraDelSocio({super.key, required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final p = perfil;
    final logo = direccionDeImagen(p.logoUrl);
    final categoria = p.categoriaPrincipal;
    final avatar = Avatar(
      nombre: p.nombre,
      tinte: tinteDe(p.socioId),
      tamano: Espacio.s7 + Espacio.s4,
      imagen: logo == null ? null : ref.watch(imagenDeLaTiendaProvider)(logo),
    );
    final datos = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Semantics(
          header: true,
          child: Text(p.nombre, style: Tipo.titulo2.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s1),
        const DatoConIcono(
          icono: IconosDeMarca.custodia,
          texto: TextosDelSocio.verificado,
          fuerte: true,
        ),
        if (categoria != null)
          DatoConIcono(
            icono: iconoDeCategoria(categoria.codigo),
            tinte: tinteDeCategoria(categoria.codigo),
            texto: categoria.nombre,
          ),
        Estrellas(
          promedio: p.calificacion.promedio,
          cantidad: p.calificacion.cantidad,
          compacta: true,
        ),
        if (p.ventasConfirmadas > 0)
          DatoConIcono(
            icono: IconosDeMarca.inventario,
            texto: TextosDelSocio.ventasHechas(p.ventasConfirmadas),
          ),
      ],
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (esTextoGrande(context)) ...[
          avatar,
          const SizedBox(height: Espacio.s2),
          datos,
        ] else
          Row(
            children: [
              avatar,
              const SizedBox(width: Espacio.s3),
              Expanded(child: datos),
            ],
          ),
        if (p.descripcion case final texto? when texto.trim().isNotEmpty) ...[
          const SizedBox(height: Espacio.s3),
          Text(texto, style: Tipo.cuerpo.copyWith(color: t.text2)),
        ],
      ],
    );
  }
}
