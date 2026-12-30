/// Los rechazos de `grupos.yaml` que no tenían texto (condición 208): qué pasó y qué puede hacer
/// la persona. Aparte de `errores.dart` por tamaño.
///
/// `AP-CU68-03`, `AP-CU69-15`, `AP-CU69-17` y `AP-CU69-18` los puede leer quien entra o quien
/// organiza: no dicen de quién se habla ni cuánto le falta (regla 90.2.8).
const Map<String, String> erroresDeGrupos = {
  'AP-CU20-09':
      'Por ahora no se abren ni se inician más grupos. Si ya tenés uno armado, '
      'conserva su lugar. Probá más adelante.',
  'AP-CU20-10':
      'No pudimos comprobar tu verificación ahora. El grupo no se creó: probá de nuevo en un rato.',
  'AP-CU20-11':
      'El tope del recargo es mayor que cero y de hasta 100. Corregilo o dejalo vacío.',

  // CU-63 · votaciones del grupo.
  'AP-CU63-01':
      'No encontramos ese grupo entre los tuyos. Volvé a la lista de tus grupos y entrá de nuevo.',
  'AP-CU63-02':
      'Ya hay una votación abierta sobre esto. Esperá a que termine para pedir otra.',
  'AP-CU63-03': 'Ya votaste en esta votación. El voto no se cambia.',
  'AP-CU63-04':
      'La votación ya terminó, así que tu voto no se guardó. Volvé a entrar para ver cómo quedó.',
  'AP-CU63-06':
      'Para pedir la votación hay que elegir el cupo y a una persona del grupo. Elegilos y probá de nuevo.',
  'AP-CU63-09':
      'Todavía no se puede pasar un cupo a otra persona. Tu lugar en el grupo sigue igual.',
  'AP-CU64-08':
      'Todavía no se puede pasar un cupo a otra persona. Tu lugar en el grupo sigue igual.',
  'AP-CU64-07':
      'No pudimos comprobar la identidad de quien entra. El cupo sigue siendo tuyo: '
      'probá de nuevo en unos minutos.',

  // CU-65 · salir de un grupo: `errores_del_retiro_del_grupo.dart`.

  // CU-68 · pedir un lugar y decidir quién entra.
  'AP-CU68-01':
      'Tenés una restricción vigente y por ahora no podés entrar a grupos. Entrá a tu grupo, en «Estado de tu aporte», para ver qué falta para levantarla.',
  'AP-CU68-02':
      'Para entrar hace falta un nivel de verificación más alto. Subilo desde tu perfil y pedí el lugar de nuevo.',
  'AP-CU68-03':
      'Este grupo pide una etapa de confianza más alta. La etapa sube al aportar a tiempo.',
  'AP-CU68-04': 'Ya no quedan cupos libres en este grupo. Probá con otro.',
  'AP-CU68-05':
      'Este grupo no puede recibir a más personas por ahora. Probá con otro o más adelante.',
  'AP-CU68-06':
      'Ya hay un pedido tuyo para este grupo. Fijate cómo va antes de mandar otro.',
  'AP-CU68-07': 'Esa propuesta venció. Pedí un lugar de nuevo.',
  'AP-CU68-08':
      'Esa solicitud ya no está. Actualizá la lista para ver las que quedan.',
  'AP-CU68-09':
      'Esa solicitud ya se resolvió. Actualizá la lista para ver las que quedan.',
  'AP-CU68-10': 'Para rechazar una solicitud hay que contar por qué.',
  'AP-CU68-15':
      'En este grupo el ingreso lo resuelve AportaYa y no se puede aceptar desde acá. '
      'Si necesitás saber cómo va, escribinos desde Ayuda.',
  'AP-CU68-16':
      'A este grupo se entra con una invitación. Pedísela a alguien del grupo.',
  'AP-CU68-17':
      'Participás en este grupo, así que esa solicitud la tiene que resolver otra persona.',

  // CU-69 · invitar, entrar y ver el grupo.
  'AP-CU68-21':
      'No pudimos comprobar si podés entrar ahora. No es un rechazo: probá de nuevo en un rato.',
  'AP-CU69-06':
      'Esta invitación ya se envió con otros datos. Volvé atrás y empezá una nueva.',
  'AP-CU69-12':
      'El grupo todavía se está abriendo. Probá de nuevo en unos segundos.',
  'AP-CU69-14': 'Solo los integrantes pueden ver este grupo.',
  'AP-CU69-15':
      'Se llegó al máximo de grupos que se pueden tener a la vez. Cuando termine uno, va a haber lugar para otro.',
  'AP-CU69-17': 'Este grupo ya se inició: ya no entra nadie más.',
  'AP-CU69-18':
      'El aporte o el tamaño de este grupo pide una etapa de confianza más alta. '
      'Probá con un grupo más chico o de menor aporte.',
  // El tope es por persona y cuenta las últimas 24 horas (`max_emisiones_por_dia`, identidad).
  'AP-CU69-08':
      'Llegaste al límite de invitaciones por número en 24 horas. Esta no se creó: probá más tarde.',
  'AP-CU69-20':
      'No pudimos crear la invitación y no se envió nada. Esperá un minuto y volvé a intentar.',
};
