/// Voz de marca de la bandeja. Nada de literales sueltos en los widgets.
library;

class TextosNotificaciones {
  static const titulo = 'Notificaciones';
  // El vacío dice qué es esta lista, sin afirmar «estás al día» (la bandeja no sabe si
  // hay algo pendiente en otro lado) ni prometer que va a mostrar «todo».
  static const tituloVacio = 'Todavía no tenés avisos';
  static const sinAvisos = 'Esta lista junta los avisos sobre tu cuenta.';

  static const cargando = 'Cargando tus avisos';
  static const tituloVacioPublicidad = 'Sin avisos comerciales';
  static const sinPublicidad =
      'Acá quedan las novedades y ofertas que aceptaste recibir. Lo cambiás en tu perfil.';

  static const deCuenta = 'Mi cuenta';
  static const publicidad = 'Publicidad';
  static String pestana(String nombre, int sinLeer) =>
      sinLeer == 0 ? nombre : '$nombre ($sinLeer)';

  static const marcarTodos = 'Marcar todos como leídos';
  static const noSePudoMarcar =
      'No pudimos marcarlos. Siguen sin leer; probá de nuevo.';
  static const cargandoMas = 'Cargando avisos más viejos';
  static const masFallo = 'No pudimos traer los avisos más viejos.';

  static const hoy = 'Hoy';
  static const ayer = 'Ayer';
  static String sinLeer(int n) => n == 1 ? '1 sin leer' : '$n sin leer';

  static const ahora = 'ahora';
  static String haceMinutos(int n) => 'hace $n min';
  static String haceHoras(int n) => 'hace $n h';
}
