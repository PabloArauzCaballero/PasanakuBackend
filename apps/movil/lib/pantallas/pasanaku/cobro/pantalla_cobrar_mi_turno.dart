import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/motivo_vacio.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import 'dominio/errores_del_cobro.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'seccion_de_cuenta.dart';
import 'tarjeta_de_entrega.dart';
import 'textos_del_cobro.dart';

/// «Cobrar mi turno» (M-01): dónde cobro y cuánto me llega, con cada descuento. La
/// autorización y el depósito los hace el portal; acá la persona solo ve el estado.
class PantallaCobrarMiTurno extends ConsumerWidget {
  const PantallaCobrarMiTurno({super.key, required this.grupoId, this.nombre});
  final String grupoId;
  final String? nombre;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final cobro = ref.watch(miCobroProvider(grupoId));
    void reintentar() => ref.invalidate(miCobroProvider(grupoId));
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelCobro.titulo,
        cuerpo: SafeArea(
          top: false,
          child: ListaConRefrescoDeMarca(
            alRefrescar: () async {
              ref.invalidate(miCobroProvider(grupoId));
              await ref
                  .read(miCobroProvider(grupoId).future)
                  .then((_) {}, onError: (Object _) {});
            },

            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              switch (cobro.error) {
                // Sin la lectura no se sabe si ya hay cuenta: ni «no tenés» ni el
                // formulario, que reiniciaría la espera de seguridad (R3-05).
                LecturaDelCobroNoDisponible() => SinLecturaDelCobro(
                  reintentar: reintentar,
                  cargando: cobro.isLoading,
                ),
                // Rechazo de regla: reintentar no lo cambia (R3-12).
                final RechazoDelCobro r => EstadoVacio(
                  titulo: TextosDelCobro.soloIntegrantesTitulo,
                  mensaje: r.mensaje,
                  motivo: MotivoVacio.porPermiso,
                ),
                _ => EstadoDePantalla<MiCobro>(
                  valor: cobro,
                  etiquetaDeCarga: TextosDelCobro.cargando,
                  mensajeVacio: TextosDelCobro.sinTurno,
                  reintentar: reintentar,
                  exito: (c) => VistaDelCobro(
                    cobro: c,
                    nombre: nombre,
                    ahora: ref.watch(relojDeSesionProvider)(),
                  ),
                ),
              },
            ],
          ),
        ),
      ),
    );
  }
}

/// Lo que se pinta con el cobro ya leído. Separado de la pantalla para probarlo y
/// capturarlo sin red.
class VistaDelCobro extends StatelessWidget {
  const VistaDelCobro({
    super.key,
    required this.cobro,
    required this.ahora,
    this.nombre,
  });
  final MiCobro cobro;
  final DateTime ahora;
  final String? nombre;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final turno = cobro.turnoNumero;
    final sinTurno = cobro.sinTurno;
    final entrega = cobro.entrega;
    final grupo = nombre;
    final enProceso = cobro.turnoEnProceso(ahora);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (grupo != null && grupo.isNotEmpty)
          Text(grupo, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
        const SizedBox(height: Espacio.s2),
        Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(
            texto: sinTurno
                ? TextosDelCobro.sinTurnoTitulo
                : (turno == null
                      ? TextosDelCobro.turnoAsignado
                      : TextosDelCobro.tuTurno(turno)),
            tono: sinTurno ? Tono.neutro : Tono.marca,
          ),
        ),
        const SizedBox(height: Espacio.s5),
        Text(
          TextosDelCobro.tuCuenta,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s3),
        SeccionDeCuenta(
          cuenta: cobro.cuenta,
          permitirCambio: entrega?.envioRechazado ?? false,
          noAceptada: (entrega?.envioRechazado ?? false)
              ? cobro.cuenta?.cuentaId
              : null,
        ),
        const SizedBox(height: Espacio.s6),
        Text(
          TextosDelCobro.tuEntrega,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s3),
        if (enProceso) ...[
          Alerta(
            titulo: TextosDelCobro.enProcesoTitulo,
            detalle: cobro.cuenta?.lista(ahora) ?? false
                ? TextosDelCobro.enProcesoDetalle
                : TextosDelCobro.enProcesoFaltaCuenta,
            tono: Tono.info,
          ),
          if (entrega != null) const SizedBox(height: Espacio.s3),
        ],
        if (entrega != null)
          TarjetaDeEntrega(
            entrega: entrega,
            nombreDelGrupo: grupo,
            turno: turno,
            enProceso: enProceso,
            atrasada: entrega.atrasada(ahora),
          )
        else if (!enProceso)
          Text(
            sinTurno
                ? TextosDelCobro.sinTurno
                : TextosDelCobro.sinEntrega(turno),
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
      ],
    );
  }
}

/// La lectura `GET /entregas/mi-cobro` no está en el servidor (`AP-VAL-05`): se dice eso,
/// sin inventar turno, entrega ni «no tenés cuenta», y se ofrece volver a leer.
class SinLecturaDelCobro extends StatelessWidget {
  const SinLecturaDelCobro({
    super.key,
    required this.reintentar,
    this.cargando = false,
  });
  final VoidCallback reintentar;
  final bool cargando;

  @override
  Widget build(BuildContext context) {
    return Alerta(
      titulo: TextosDelCobro.lecturaNoDisponible,
      detalle: TextosDelCobro.lecturaNoDisponibleDetalle,
      tono: Tono.info,
      accion: Boton(
        texto: TextosDelCobro.reintentar,
        icono: IconosDeMarca.reintentar,
        variante: BotonVariante.secundario,
        cargando: cargando,
        onPressed: cargando ? null : reintentar,
      ),
    );
  }
}
