import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu245_cobros_por_reclamar.dart';
import 'comprobante_de_pago.dart' show fechaYHora;
import 'textos_de_cobros.dart';

/// Un cobro y, mientras corre el plazo, el formulario para reclamarlo. Si falla el envío, lo
/// escrito se conserva.
class TarjetaDelCobroPorReclamar extends ConsumerStatefulWidget {
  const TarjetaDelCobroPorReclamar({super.key, required this.cobro});
  final CobroPorReclamar cobro;

  @override
  ConsumerState<TarjetaDelCobroPorReclamar> createState() => _Estado();
}

class _Estado extends ConsumerState<TarjetaDelCobroPorReclamar> {
  final _motivo = TextEditingController();
  bool _enviando = false;
  String? _corto;
  Object? _fallo;

  @override
  void dispose() {
    _motivo.dispose();
    super.dispose();
  }

  Future<void> _enviar() async {
    final texto = _motivo.text.trim();
    if (texto.length < largoMinimoDelMotivo ||
        texto.length > largoMaximoDelMotivo) {
      setState(() => _corto = TextosDeCobros.corto);
      return;
    }
    setState(() {
      _enviando = true;
      _corto = null;
      _fallo = null;
    });
    try {
      await ref.read(presentarReclamoProvider)(widget.cobro.reversoId, texto);
      ref.invalidate(cobrosPorReclamarProvider);
    } catch (e) {
      if (mounted) setState(() => _fallo = e);
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = widget.cobro;
    final estado = c.en(DateTime.now());
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Monto(
            monto: c.monto,
            moneda: c.moneda,
            etiqueta: c.delNegocio
                ? TextosDeCobros.porCobrarAlNegocio
                : TextosDeCobros.porCobrar,
            estilo: Tipo.titulo3.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s1),
          if (c.delNegocio)
            Text(
              TextosDeCobros.delNegocio,
              style: Tipo.cuerpoChico.copyWith(color: t.text),
            ),
          Text(
            TextosDeCobros.estado(estado, fechaYHora(c.fechaLimite)),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (estado == EstadoDelCobro.porReclamar) ...[
            const SizedBox(height: Espacio.s3),
            Campo(
              etiqueta: TextosDeCobros.motivo,
              ayuda: TextosDeCobros.ayuda,
              error: _corto,
              controlador: _motivo,
              habilitado: !_enviando,
              lineas: 3,
              accionDeTeclado: TextInputAction.newline,
            ),
            if (_fallo case final f?)
              EstadoError(
                error: f,
                titulo: TextosDeCobros.noSeEnvio,
                reintentar: _enviar,
              ),
            const SizedBox(height: Espacio.s2),
            Boton(
              texto: TextosDeCobros.reclamar,
              cargando: _enviando,
              onPressed: _enviar,
            ),
          ],
        ],
      ),
    );
  }
}
