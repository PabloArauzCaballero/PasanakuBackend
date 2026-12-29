import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/errores.dart';
import 'dominio/cu69_anular_invitacion.dart';
import 'dominio/cu69_invitaciones_pendientes.dart';
import 'dominio/memoria_de_la_sesion.dart';
import 'textos_invitacion.dart';

/// «Anular la invitación» hecha a un número (312): pide confirmación, avisa y llama a [alAnular].
/// Sin [invitacionId] se busca entre las hechas en esta sesión, y si no está no se muestra.
class AnularInvitacion extends ConsumerStatefulWidget {
  const AnularInvitacion({
    super.key,
    required this.grupoId,
    required this.telefono,
    required this.alAnular,
    this.explicacion,
    this.invitacionId,
  });

  final String grupoId;
  final String telefono;
  final VoidCallback alAnular;

  /// Por qué conviene anularla, arriba del botón.
  final String? explicacion;

  /// La invitación a anular cuando viene de la lista del servidor.
  final String? invitacionId;

  @override
  ConsumerState<AnularInvitacion> createState() => _AnularInvitacionState();
}

class _AnularInvitacionState extends ConsumerState<AnularInvitacion> {
  bool _anulando = false;
  String? _error;

  Future<void> _anular(String invitacionId) async {
    if (_anulando) return;
    setState(() {
      _anulando = true;
      _error = null;
    });
    try {
      await anularInvitacion(
        ref,
        grupoId: widget.grupoId,
        invitacionId: invitacionId,
      );
      if (!mounted) return;
      ref.invalidate(invitacionesPendientesProvider(widget.grupoId));
      mostrarSnackbar(context, TextosInvitacion.anulada);
      widget.alAnular();
    } on Object catch (e) {
      if (mounted) setState(() => _error = _texto(e));
    } finally {
      if (mounted) setState(() => _anulando = false);
    }
  }

  Future<void> _confirmar(String invitacionId) =>
      HojaDeConfirmacion.mostrar<void>(
        context,
        hoja: HojaDeConfirmacion(
          titulo: TextosInvitacion.anular,
          detalle: Alerta(
            titulo: TextosInvitacion.anularConfirmar(widget.telefono),
            tono: Tono.aviso,
          ),
          textoConfirmar: TextosInvitacion.anularSi,
          peligro: true,
          onConfirmar: () {
            Navigator.of(context).pop();
            _anular(invitacionId);
          },
        ),
      );

  @override
  Widget build(BuildContext context) {
    final hecha = ref.watch(
      invitacionesHechasProvider.select(
        (h) => h[(grupoId: widget.grupoId, telefono: widget.telefono)],
      ),
    );
    final id = widget.invitacionId ?? hecha;
    if (id == null) return const SizedBox.shrink();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SizedBox(height: Espacio.s2),
        if (widget.explicacion case final explicacion?)
          Text(
            explicacion,
            textAlign: TextAlign.center,
            style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
          ),
        if (_error case final error?) ...[
          Alerta(titulo: error, tono: Tono.error),
          const SizedBox(height: Espacio.s2),
        ],
        Boton(
          texto: TextosInvitacion.anular,
          variante: BotonVariante.enlace,
          expandido: true,
          cargando: _anulando,
          onPressed: _anulando ? null : () => _confirmar(id),
        ),
      ],
    );
  }
}

/// `AP-CU69-05` y `-07` tienen un texto pensado para quien recibe o crea la invitación.
String _texto(Object error) => switch (error) {
  ErrorDeApi(codigo: 'AP-CU69-05') => TextosInvitacion.noSePudoAnular,
  ErrorDeApi(codigo: 'AP-CU69-07') => TextosInvitacion.soloQuienAdministraAnula,
  ErrorPresentable(:final mensaje) => mensaje,
  _ => TextosInvitacion.noSePudoAnular,
};
