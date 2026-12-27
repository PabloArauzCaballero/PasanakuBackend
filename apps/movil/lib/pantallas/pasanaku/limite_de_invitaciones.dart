import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_invitacion.dart';

/// `AP-CU69-08`: quien invita llegó a su tope de invitaciones por número. Repetir el pedido da lo
/// mismo, así que no se ofrece reintentar: la salida es el enlace del grupo, que no tiene ese tope.
/// Va dentro del formulario, que conserva lo escrito, y al aparecer se lleva entero a la vista.
class LimiteDeInvitaciones extends StatefulWidget {
  const LimiteDeInvitaciones({super.key, required this.grupoId});

  final String grupoId;

  @override
  State<LimiteDeInvitaciones> createState() => _LimiteDeInvitacionesState();
}

class _LimiteDeInvitacionesState extends State<LimiteDeInvitaciones> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      // Sin animación: vale igual con movimiento reducido.
      if (mounted) Scrollable.ensureVisible(context, alignment: 1);
    });
  }

  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Alerta(
          titulo: TextosInvitacion.limiteTitulo,
          detalle: TextosInvitacion.limiteDetalle,
          tono: Tono.aviso,
        ),
        const SizedBox(height: Espacio.s3),
        Boton(
          texto: TextosInvitacion.limiteConEnlace,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () =>
              context.push('/pasanaku/grupos/${widget.grupoId}/invitar'),
        ),
      ],
    ),
  );
}
