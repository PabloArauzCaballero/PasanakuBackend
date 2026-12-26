import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import '../../dominio/cu09_baja_propia.dart';
import '../../proveedores/idempotencia.dart';
import 'textos_del_perfil.dart';
import 'textos_de_tramites.dart';

/// CU-09 — solicitar la baja. Confirmación explícita y sin ambigüedad: el botón de
/// peligro abre una hoja con un segundo toque, y explica que hace falta saldo en cero y sin
/// cupos activos. La condición exacta la decide el servidor (invariante 7); la app dice lo
/// que el servidor contesta: pedido recibido, rechazo con su motivo o «todavía no se puede».
///
/// Supuesto «a confirmar con Pablo» (dec6): condición de baja = sin saldo y sin cupos activos.
/// El puerto es un DOBLE del contrato (`PuertoDeBajaPropia`, regla 65): `identidad` no publica
/// CU-09 para el propio titular.
class PantallaDeBaja extends ConsumerStatefulWidget {
  const PantallaDeBaja({super.key});

  @override
  ConsumerState<PantallaDeBaja> createState() => _PantallaDeBajaState();
}

enum _Fase { inicial, enviando, fallo }

class _PantallaDeBajaState extends ConsumerState<PantallaDeBaja> {
  static const _formulario = 'baja-propia';
  var _fase = _Fase.inicial;
  ResultadoDeBaja? _resultado;

  Future<void> _enviar() async {
    // Sin doble envío: mientras hay un pedido en curso el botón no hace nada.
    if (_fase == _Fase.enviando) return;
    setState(() => _fase = _Fase.enviando);
    final idem = ref.read(idempotenciaProvider.notifier);
    try {
      final r = await ref
          .read(puertoDeBajaPropiaProvider)
          .solicitar(claveDeIdempotencia: idem.claveDe(_formulario));
      if (r is! BajaNoDisponible) idem.cerrar(_formulario);
      if (!mounted) return;
      setState(() {
        _resultado = r;
        _fase = _Fase.inicial;
      });
    } on Object {
      // La duda conserva la clave: reintentar no pide dos bajas.
      if (mounted) setState(() => _fase = _Fase.fallo);
    }
  }

  void _confirmar() {
    HojaDeConfirmacion.mostrar<void>(
      context,
      hoja: HojaDeConfirmacion(
        titulo: TextosPerfil.tituloBaja,
        detalle: const Alerta(
          titulo: TextosDeTramites.bajaConsecuencia,
          detalle: TextosDeTramites.bajaCondicion,
          tono: Tono.aviso,
        ),
        textoConfirmar: TextosPerfil.confirmarBaja,
        peligro: true,
        onConfirmar: () {
          Navigator.of(context).pop();
          _enviar();
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final r = _resultado;
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: TextosPerfil.tituloBaja,
        cuerpo: SafeArea(
          top: false,
          // Sin desplazamiento propio, la cabecera no se compactaría y el botón
          // quedaría bajo el pliegue en una pantalla chica.
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: r is BajaSolicitada
                ? _Recibido(alVolver: () => context.go('/identidad/perfil'))
                : Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const IntroDePantalla(
                        icono: IconosDeMarca.darDeBaja,
                        titulo: TextosDeTramites.bajaTitulo,
                        explicacion: TextosDeTramites.bajaExplicacion,
                        peligro: true,
                      ),
                      const Alerta(
                        titulo: TextosDeTramites.bajaConsecuencia,
                        detalle: TextosDeTramites.bajaCondicion,
                        tono: Tono.aviso,
                      ),
                      if (_aviso(r) case final a?) ...[
                        const SizedBox(height: Espacio.s3),
                        a,
                      ],
                      const SizedBox(height: Espacio.s5),
                      Boton(
                        texto: _fase == _Fase.fallo
                            ? TextosDeTramites.bajaReintentar
                            : TextosDeTramites.bajaBoton,
                        variante: BotonVariante.peligro,
                        expandido: true,
                        cargando: _fase == _Fase.enviando,
                        onPressed: _fase == _Fase.enviando
                            ? null
                            : (_fase == _Fase.fallo ? _enviar : _confirmar),
                      ),
                    ],
                  ),
          ),
        ),
      ),
    );
  }

  /// El motivo, justo arriba del botón y en palabras (no solo en color).
  Widget? _aviso(ResultadoDeBaja? r) {
    if (_fase == _Fase.fallo) {
      return const Alerta(
        titulo: TextosDeTramites.bajaFalloTitulo,
        detalle: TextosDeTramites.bajaFalloDetalle,
        tono: Tono.error,
      );
    }
    return switch (r) {
      BajaRechazada(motivo: MotivoDeNoBaja.saldoPendiente) => const Alerta(
        titulo: TextosDeTramites.bajaSaldoTitulo,
        detalle: TextosDeTramites.bajaSaldoDetalle,
        tono: Tono.error,
      ),
      BajaRechazada(motivo: MotivoDeNoBaja.cuposActivos) => const Alerta(
        titulo: TextosDeTramites.bajaCuposTitulo,
        detalle: TextosDeTramites.bajaCuposDetalle,
        tono: Tono.error,
      ),
      BajaNoDisponible() => const Alerta(
        titulo: TextosDeTramites.bajaNoDisponibleTitulo,
        detalle: TextosDeTramites.bajaNoDisponibleDetalle,
        tono: Tono.aviso,
      ),
      _ => null,
    };
  }
}

class _Recibido extends StatelessWidget {
  const _Recibido({required this.alVolver});
  final VoidCallback alVolver;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const EstadoDeTramite(
          icono: IconosDeMarca.verificada,
          tono: Tono.ok,
          titulo: TextosDeTramites.bajaListaTitulo,
          detalle: TextosDeTramites.bajaListaDetalle,
        ),
        const SizedBox(height: Espacio.s5),
        Boton(
          texto: TextosDeTramites.bajaVolver,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: alVolver,
        ),
      ],
    );
  }
}
