import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';

/// Los tipos de destino que se pueden elegir.
const tiposDeDestino = {
  EntradaTransferenciaDestinoTipoEnum.ALIAS: 'Alias',
  EntradaTransferenciaDestinoTipoEnum.GRUPO: 'Grupo',
};

/// H6.S1.M4 · a quién le llega la plata, con avatar (iniciales de lo que se escribió) y la
/// clase de destino dicha con palabras. No resuelve nada contra el servidor: el avatar es
/// de lo que la persona tecleó, y el servidor decide si el destino existe al confirmar.
class ContactoDeTransferencia extends StatelessWidget {
  const ContactoDeTransferencia({
    super.key,
    required this.destino,
    required this.tipo,
  });
  final String destino;
  final EntradaTransferenciaDestinoTipoEnum tipo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombre = destino.trim();
    final etiqueta = tipo == EntradaTransferenciaDestinoTipoEnum.GRUPO
        ? TextosBilletera.contactoGrupo
        : TextosBilletera.contactoAlias;
    return Semantics(
      container: true,
      liveRegion: true,
      label: nombre.isEmpty
          ? TextosBilletera.contactoVacio
          : '$etiqueta $nombre',
      child: ExcludeSemantics(
        child: Row(
          children: [
            Avatar(nombre: nombre.isEmpty ? '?' : nombre),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    nombre.isEmpty ? TextosBilletera.contactoVacio : nombre,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Tipo.cuerpo.copyWith(
                      color: nombre.isEmpty ? t.text3 : t.text,
                    ),
                  ),
                  Text(
                    etiqueta,
                    style: Tipo.cuerpoChico.copyWith(color: t.text3),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
