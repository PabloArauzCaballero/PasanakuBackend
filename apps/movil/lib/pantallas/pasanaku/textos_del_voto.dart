import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';

/// Los textos de votar en una votación del grupo (CU-63).
abstract final class TextosDelVoto {
  static const votar = 'Votar';
  static const titulo = '¿Qué votás?';
  static const confirmar = 'Confirmar mi voto';
  static const despuesNoSeCancela = 'Si votás, ya no la podés cancelar';
  static const despuesNoSeCancelaDetalle =
      'Vos pediste esta votación. Se puede cancelar solo mientras nadie votó.';
  static const yaVotaste =
      'Ya votaste. Falta que termine la votación del grupo.';

  static const Map<EntradaVotoVotoEnum, (String, String)> opciones = {
    EntradaVotoVotoEnum.A_FAVOR: ('A favor', 'Querés que se haga.'),
    EntradaVotoVotoEnum.EN_CONTRA: ('En contra', 'No querés que se haga.'),
    EntradaVotoVotoEnum.ABSTENCION: (
      'Me abstengo',
      'Participás sin elegir ninguna de las dos.',
    ),
  };
}
