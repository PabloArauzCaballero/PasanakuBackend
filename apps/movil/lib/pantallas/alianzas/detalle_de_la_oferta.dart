import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'compra_protegida.dart';
import 'dominio/oferta.dart';
import 'dominio/sucursal.dart';
import 'rutas_de_la_tienda.dart';
import 'sucursales_de_retiro.dart';
import 'tarjeta_del_vendedor.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_retiro.dart';

/// Lo que se lee de una oferta debajo de sus fotos, en el orden en que se decide: precio y qué
/// es, dónde se retira, quién vende, qué pasa con la plata y la descripción.
class DetalleDeLaOferta extends ConsumerWidget {
  const DetalleDeLaOferta({super.key, required this.oferta});
  final Oferta oferta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final o = oferta;
    final p = o.base;
    final calificacion = p.calificacion;
    final hasta = p.vigenteHasta;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Monto(
          monto: o.precio,
          moneda: o.moneda,
          etiqueta: TextosDeLaTienda.precio,
          estilo: Tipo.tituloPantalla.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s1),
        Semantics(
          header: true,
          child: Text(o.titulo, style: Tipo.titulo3.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s1),
        if (calificacion != null && calificacion.cantidad > 0)
          Estrellas(
            promedio: calificacion.promedio,
            cantidad: calificacion.cantidad,
            compacta: true,
          ),
        if (o.cercania case final c?)
          DatoConIcono(
            icono: IconosDeMarca.ubicacion,
            texto: TextosDeLaTienda.cerca(c.km, c.ciudad),
          ),
        DatoConIcono(
          icono: IconosDeMarca.envio,
          texto: TextosDeLaTienda.entrega(p.entregaEstimadaDias),
        ),
        if (hasta != null)
          DatoConIcono(
            icono: IconosDeMarca.vencimiento,
            texto: TextosDeLaTienda.hasta(
              Fecha.formatear(hasta.toUtc().toIso8601String(), conHora: false),
            ),
          ),
        const SizedBox(height: Espacio.s4),
        TarjetaDelVendedor(
          nombre: o.socioNombre,
          socioId: o.socioId,
          logoUrl: p.aliado.logoUrl,
          alTocar: () => context.push(rutaDelSocio(o.socioId)),
        ),
        if (p.descripcion case final texto? when texto.trim().isNotEmpty) ...[
          const _Titulo(TextosDeLaTienda.descripcion),
          Text(texto, style: Tipo.cuerpo.copyWith(color: t.text)),
        ],
        const _Titulo(TextosDeRetiro.titulo),
        SucursalesDelComercio(
          socioId: o.socioId,
          elegida: ref.watch(sucursalElegidaProvider(o.id)),
          alElegir: (s) =>
              ref.read(sucursalElegidaProvider(o.id).notifier).elegir(s.id),
        ),
        const SizedBox(height: Espacio.s4),
        const CompraProtegida(),
      ],
    );
  }
}

class _Titulo extends StatelessWidget {
  const _Titulo(this.texto);
  final String texto;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: Espacio.s5, bottom: Espacio.s2),
    child: Semantics(
      header: true,
      child: Text(
        texto,
        style: Tipo.titulo3.copyWith(color: Tokens.of(context).text),
      ),
    ),
  );
}
