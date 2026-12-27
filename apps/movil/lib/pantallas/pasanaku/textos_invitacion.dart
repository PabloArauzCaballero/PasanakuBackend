/// Textos de la invitación a un grupo (CU-69): quien invita, quien recibe el enlace y
/// el escaneo del QR. Salen de `textos.dart` solo para que ningún archivo pase de 200
/// líneas; la disciplina es la misma (cero literales sueltos en las pantallas).
library;

class TextosInvitacion {
  // Invitar (CU-69)
  static const tituloInvitar = 'Invitar a un contacto';
  static const accionInvitar = 'Invitar a alguien a mi grupo';
  static const accionCrearGrupo = 'Organizar un grupo nuevo';
  static const accionUnirseAGrupo = 'Unirse a un grupo';
  // Con tope 0 no hay «ya organizás 0»: la cuenta todavía no puede (UX-M-12). El
  // servidor no dice por qué, así que se orienta a la verificación sin inventar la causa.
  static String organizarAlTope(int tope) => tope == 0
      ? sinOrganizarTodavia
      : 'Ya organizás ${_grupos(tope)}, el máximo. Cuando uno termine vas a poder organizar otro.';
  static String participarAlTope(int tope) => tope == 0
      ? sinParticiparTodavia
      : 'Ya participás en ${_grupos(tope)}, el máximo. Cuando uno termine vas a poder unirte a otro.';
  static String _grupos(int n) => n == 1 ? '1 grupo' : '$n grupos';
  static const sinOrganizarTodavia =
      'Todavía no podés organizar grupos con tu cuenta. Revisá en qué va tu verificación.';
  static const sinParticiparTodavia =
      'Todavía no podés unirte a grupos con tu cuenta. Revisá en qué va tu verificación.';
  static const revisarMiVerificacion = 'Revisar mi verificación';
  static const telefonoInvitado = 'Celular de la persona';
  static const nombreSugerido = 'Cómo la conocés (opcional)';
  static const canalInvitacion = 'Por dónde se la vas a mandar';
  static const enviarInvitacion = 'Crear la invitación';
  static const noSeCreo = 'No se creó la invitación';
  static const limiteTitulo = 'Llegaste al límite por ahora';
  static const limiteDetalle =
      'Hay un máximo de invitaciones por número cada 24 horas y esta no se creó. Lo que escribiste '
      'sigue acá: probá más tarde o invitá con el enlace del grupo.';
  static const limiteConEnlace = 'Usar el enlace del grupo';
  static const invitacionCreadaTitulo = 'Invitación creada';
  // AportaYa no manda SMS ni WhatsApp por su cuenta: el enlace sale del teléfono de
  // quien invita (2026-10-18). Decir «le va a llegar» prometía un envío que no existe.
  static String invitacionCreadaPara(String telefono) =>
      'Mandale el enlace a $telefono. Solo esa persona puede usarlo para unirse.';
  static const enviarPorWhatsApp = 'Enviar por WhatsApp';
  static const enviarPorSms = 'Enviar por SMS';
  static const compartirConOtraApp = 'Compartir con otra app';
  static const noSePudoAbrir =
      'No pudimos abrir esa app. Copiá el enlace y pegalo en el chat que quieras.';
  static String invitacionVence(String cuando) => 'Vence el $cuando.';
  static const qrEtiqueta = 'Código QR de la invitación';
  static const mostrarElQr =
      'Si está con vos, mostrale este QR: lo lee desde «Escanear QR».';
  static const enlaceDeInvitacion = 'Enlace de la invitación';
  static const copiarEnlace = 'Copiar enlace';
  static const copiado = 'Copiado';
  static const enlaceCopiado =
      'Enlace copiado. Pegalo donde se lo quieras mandar.';
  static const invitarAOtra = 'Invitar a otra persona';
  // Anular la invitación que se hizo a un número (CU-69).
  static const anular = 'Anular la invitación';
  static const anularParaMandarOtra =
      'Si no querés esperar, anulala y mandá otra.';
  static const anularSi = 'Sí, anular';
  static String anularConfirmar(String telefono) =>
      'El enlace que le mandaste a $telefono deja de servir. Después podés invitar de nuevo a ese número.';
  static const anulada = 'Listo, esa invitación ya no sirve.';
  static const noSePudoAnular =
      'No pudimos anular la invitación. Si ya la usaron o venció, no hace falta; si no, probá de nuevo.';
  static const soloQuienAdministraAnula =
      'Solo quien administra el grupo puede anular sus invitaciones.';
  static const aUnNumero = 'Invitar a un número';

  static const pendientesTitulo = 'Invitaciones sin usar';
  static const pendientesVacio =
      'No tenés invitaciones sin usar. Las que mandes por número aparecen acá para anularlas.';
  static const pendientesCargando = 'Cargando tus invitaciones';
  // Unirse por enlace (CU-69, lado de quien recibe)
  static const tituloUnirse = 'Invitación al grupo';
  static const verificandoInvitacion = 'Verificando tu invitación…';
  static const ingresaParaVerGrupo =
      'Ingresá con el teléfono que recibió la invitación para ver el grupo.';
  static const ingresar = 'Ingresar';
  static const crearCuenta = 'Crear cuenta';
  static const reglamentoDelGrupo = 'Reglamento del grupo';
  static const aceptoReglamento = 'Leí y acepto este reglamento';
  static const unirmeAlGrupo = 'Unirme al grupo';
  static const yaFormasParte = 'Ya formás parte del grupo.';
  static const verMisGrupos = 'Ver mis grupos';
  // El servidor contesta lo mismo si venció, se usó, se anuló o es de otro número: se dicen
  // las cuatro y no se cuenta de quién es (regla 90.2.8).
  static const noCorrespondeTitulo = 'No podés usar esta invitación';
  static const noCorrespondeDetalle =
      'Puede que haya vencido, que ya se haya usado, que la hayan anulado o que sea para otro '
      'número. Pedile una nueva a quien te la mandó.';
  static const reintentar = 'Reintentar';
  static const enviandoInvitacion = 'Enviando la invitación…';

  // El escáner: invitación a un grupo o cobro de un negocio
  static const tituloEscanear = 'Escanear QR';
  static const tituloEscanearPagar = 'Pagar con QR';
  static const escanearAyuda =
      'Apuntá al QR de un negocio para pagarle, o al de una invitación para entrar a un grupo.';
  static const escanearAyudaPagar =
      'Apuntá al QR de cobro del negocio. Antes de pagar vas a ver a quién y cuánto.';
  static const escanearAbriendo = 'Abriendo la cámara…';
  static const escanearPista = 'Centrá el QR dentro del marco';
  static const sinCamaraTitulo = '¿No podés escanear?';
  static const escanearRechazo =
      'Ese QR no es de AportaYa. Pedí el de cobro del negocio o el de la invitación.';
  static const qrDeOtraRed =
      'Ese QR es de un banco o de otra red y todavía no se puede pagar desde acá. Pedile al negocio su QR de AportaYa.';
  static const camaraDenegadaTitulo = 'No podemos usar la cámara';
  static const camaraDenegadaDetalle =
      'Le negaste el permiso a AportaYa. Habilitalo desde los ajustes del teléfono, o pegá el enlace o el código acá abajo.';
  static const camaraNoDisponibleDetalle =
      'Este dispositivo no puede escanear. Pegá el enlace o el código acá abajo.';
  static const camaraOtroDetalle =
      'La cámara no arrancó. Volvé a intentar o pegá el enlace o el código acá abajo.';
  static const abrirAjustes = 'Abrir ajustes';
  static const pegarEnlaceEtiqueta = 'Enlace o código del QR';
  static const usarEnlace = 'Continuar';
  static const enlaceInvalido =
      'Eso no es un enlace ni un código de AportaYa. Revisalo y probá de nuevo.';
}
