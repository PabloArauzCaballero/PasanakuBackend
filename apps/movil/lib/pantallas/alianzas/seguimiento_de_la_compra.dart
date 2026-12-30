import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../conversaciones/boton_escribir_al_socio.dart';
import 'aviso_del_reclamo.dart';
import 'dominio/compra.dart';
import 'fila_de_mi_compra.dart';
import 'hoja_de_cancelar.dart';
import 'pasos_de_la_compra.dart';
import 'retomar_la_compra.dart';
import 'rutas_de_la_tienda.dart';
import 'sucursales_de_retiro.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';
import 'textos_de_retiro.dart';

/// El cuerpo del seguimiento: qué se compró, los pasos, lo que hace falta en el mostrador y las
/// acciones secundarias que valen en este estado. La principal va fija abajo
/// (`AccionDeMiCompra`). Solo pinta y avisa.
class SeguimientoDeLaCompra extends StatelessWidget {
  const SeguimientoDeLaCompra({super.key, required this.compra});
  final Compra compra;

  static String _dia(DateTime d) =>
      Fecha.formatear(d.toUtc().toIso8601String(), conHora: false);

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = compra;
    final b = c.base;
    final sucursal = c.sucursal;
    final vence = c.venceEn;
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    const aire = SizedBox(height: Espacio.s4);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        FilaDeMiCompra(
          compra: c,
          etiqueta: TextosDeMisCompras.verOferta,
          alTocar: () => context.push(rutaDeLaPublicacion(b.publicacionId)),
        ),
        Text(TextosDeMisCompras.compradaEl(_dia(b.creadaEn)), style: chico),
        aire,
        AvisoDelReclamo(compra: c),
        switch (c.estado) {
          MiCompraEstadoEnum.RECHAZADA => const Alerta(
            titulo: TextosDeMisCompras.rechazadaDetalle,
          ),
          MiCompraEstadoEnum.LIBERADA => const Alerta(
            titulo: TextosDeMisCompras.liberadaDetalle,
            tono: Tono.ok,
          ),
          _ => PasosDeLaCompra(compra: c),
        },
        if (c.estado == MiCompraEstadoEnum.PENDIENTE_RETENCION)
          RetomarLaCompra(publicacionId: b.publicacionId),
        if (sucursal != null && c.apartada) ...[
          Semantics(
            header: true,
            child: Text(
              TextosDeRetiro.titulo,
              style: Tipo.titulo3.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s2),
          SucursalesDeRetiro(sucursales: [sucursal], elegida: null),
          aire,
        ],
        if (vence != null && c.cancelable) ...[
          Text(TextosDeMisCompras.vuelve(_dia(vence)), style: chico),
          aire,
        ],
        BotonEscribirAlSocio(
          key: const ValueKey('compra-mensaje'),
          socioId: b.socio.socioId,
          producto: (
            publicacionId: b.publicacionId,
            titulo: b.titulo,
            precio: b.monto.monto,
            moneda: b.monto.moneda.value,
            foto: b.imagenUrl,
          ),
          primerMensaje: TextosDeLaTienda.mensajePorCompra(b.titulo),
          variante: BotonVariante.secundario,
        ),
        if (c.cancelable) ...[
          const SizedBox(height: Espacio.s2),
          Boton(
            key: const ValueKey('compra-cancelar'),
            texto: TextosDeMisCompras.cancelar,
            variante: BotonVariante.enlace,
            onPressed: () => HojaDeCancelar.mostrar(context, c),
          ),
        ],
      ],
    );
  }
}
