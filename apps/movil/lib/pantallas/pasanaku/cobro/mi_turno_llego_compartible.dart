import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/tarjeta_mi_turno_llego.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/compartir.dart';
import '../../../proveedores/imagen_del_qr.dart';
import '../compartir_invitacion.dart' show tarjetaComoPng;
import 'textos_del_cobro.dart';

/// **«Mi turno llegó»** con la opción de compartirla (H7.S2.M3). La tarjeta es de una
/// persona y de su plata, así que **no se comparte sola**: compartir es una acción que la
/// persona elige, abre una hoja con la vista previa de lo que se va a mandar y **el importe
/// sale oculto por defecto** (lo que va a un chat grupal no tiene por qué llevar la cifra;
/// quien quiere mostrarlo, lo enciende).
///
/// Quien la monta ya decidió que la entrega está acreditada (regla 91.3); acá no se
/// calcula nada: el neto es el del servidor.
class MiTurnoLlegoCompartible extends StatelessWidget {
  const MiTurnoLlegoCompartible({
    super.key,
    required this.monto,
    required this.moneda,
    this.grupo,
    this.turno,
  });

  final String monto;
  final String moneda;
  final String? grupo;
  final int? turno;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      TarjetaMiTurnoLlego(
        monto: monto,
        moneda: moneda,
        grupo: grupo,
        turno: turno,
      ),
      const SizedBox(height: Espacio.s2),
      Boton(
        key: const ValueKey('compartir-mi-turno'),
        texto: TextosDelCobro.compartirTarjeta,
        icono: IconosDeMarca.compartir,
        variante: BotonVariante.fantasma,
        expandido: true,
        onPressed: () => showModalBottomSheet<void>(
          context: context,
          isScrollControlled: true,
          showDragHandle: true,
          useSafeArea: true,
          builder: (_) => _HojaDeCompartir(
            monto: monto,
            moneda: moneda,
            grupo: grupo,
            turno: turno,
          ),
        ),
      ),
    ],
  );
}

class _HojaDeCompartir extends ConsumerStatefulWidget {
  const _HojaDeCompartir({
    required this.monto,
    required this.moneda,
    this.grupo,
    this.turno,
  });

  final String monto;
  final String moneda;
  final String? grupo;
  final int? turno;

  @override
  ConsumerState<_HojaDeCompartir> createState() => _HojaDeCompartirState();
}

class _HojaDeCompartirState extends ConsumerState<_HojaDeCompartir> {
  final _tarjeta = GlobalKey();
  bool _mostrarImporte = false;
  bool _compartiendo = false;

  Future<void> _compartir() async {
    if (_compartiendo) return;
    setState(() => _compartiendo = true);
    String? aviso;
    try {
      final png = await tarjetaComoPng(_tarjeta);
      if (png == null) {
        aviso = TextosDelCobro.noSePudoArmarLaTarjeta;
      } else {
        final ruta = await ref.read(imagenDeLaTarjetaProvider)(png);
        final abrio = await ref
            .read(compartirProvider)
            .imagen(ruta: ruta, texto: TextosDelCobro.mensajeDeLaTarjeta);
        if (!abrio) aviso = TextosDelCobro.noSePudoCompartir;
      }
    } on Object {
      aviso = TextosDelCobro.noSePudoArmarLaTarjeta;
    }
    if (!mounted) return;
    setState(() => _compartiendo = false);
    if (aviso != null) mostrarSnackbar(context, aviso);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return SingleChildScrollView(
      padding: EdgeInsets.fromLTRB(
        Espacio.s4,
        0,
        Espacio.s4,
        Espacio.s4 + MediaQuery.viewInsetsOf(context).bottom,
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            header: true,
            child: Text(
              TextosDelCobro.compartirTitulo,
              style: Tipo.titulo2.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosDelCobro.compartirExplicacion,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s4),
          // Lo que se ve acá es exactamente lo que se manda.
          RepaintBoundary(
            key: _tarjeta,
            child: TarjetaMiTurnoLlego(
              monto: widget.monto,
              moneda: widget.moneda,
              grupo: widget.grupo,
              turno: widget.turno,
              ocultarImporte: !_mostrarImporte,
            ),
          ),
          const SizedBox(height: Espacio.s4),
          Interruptor(
            key: const ValueKey('mostrar-importe'),
            etiqueta: TextosDelCobro.mostrarImporte,
            detalle: TextosDelCobro.mostrarImporteDetalle,
            valor: _mostrarImporte,
            onChanged: _compartiendo
                ? null
                : (v) => setState(() => _mostrarImporte = v),
          ),
          const SizedBox(height: Espacio.s3),
          Boton(
            key: const ValueKey('confirmar-compartir-mi-turno'),
            texto: TextosDelCobro.compartir,
            icono: IconosDeMarca.compartir,
            variante: BotonVariante.primario,
            expandido: true,
            cargando: _compartiendo,
            onPressed: _compartiendo ? null : _compartir,
          ),
        ],
      ),
    );
  }
}
