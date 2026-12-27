/// Los rechazos de transferir (CU-12) que en otra operación dicen otra cosa, o que solo pasan acá.
/// Códigos y significado: `nucleo-financiero.yaml`. «No pudimos comprobar» no es «no existe»: en el
/// primer caso conviene repetir; en el segundo, revisar el nombre.
library;

const _noSeMovio = 'No se movió nada.';

const Map<String, String> erroresDeTransferir = {
  'AP-CU12-01': 'No te alcanza el saldo para esta transferencia. $_noSeMovio',
  'AP-CU12-02':
      'No encontramos a esa persona en tus grupos. Revisá cómo escribiste su nombre. $_noSeMovio',
  'AP-CU12-03':
      'Una de las dos cuentas no puede mover plata ahora. $_noSeMovio',
  'AP-CU12-06':
      'La transferencia cambió mientras la confirmabas. Empezá de nuevo.',
  'AP-CU12-11': 'El importe cambió. Volvé a empezar la transferencia.',
  'AP-CU12-15': 'Falta confirmar la transferencia con tu segundo factor.',
  'AP-CU12-16':
      'El código ya no vale para esta transferencia. $_noSeMovio Pedí uno nuevo.',
  'AP-CU12-19':
      'No pudimos comprobar a quién le va a llegar. $_noSeMovio Probá de nuevo en unos minutos.',
  'AP-CU12-20':
      'Hay más de una persona con ese nombre en tus grupos. $_noSeMovio Escribí su nombre completo.',
  'AP-CU12-21': 'Ese nombre es el tuyo. Elegí a otra persona.',
  'AP-CU12-22': 'El importe tiene que ser mayor que cero.',
  'AP-CU12-23':
      'Tu cuota se paga desde el grupo, no con una transferencia. $_noSeMovio',
  'AP-CU12-24':
      'A un grupo no se le transfiere: pagá tu cuota desde el grupo. $_noSeMovio',
  'AP-VAL-01':
      'Hay algo escrito que no se puede mandar. Revisá el nombre y el concepto.',
};
