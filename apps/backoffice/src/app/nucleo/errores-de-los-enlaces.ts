/** Los códigos de los enlaces cortos, sus páginas y sus aperturas (CU-185 a CU-187). Los junta `errores.ts`. */
export const ERRORES_DE_LOS_ENLACES: Readonly<Record<string, string>> = {
  // CU-185 · enlaces cortos. Los de un campo (01, 05 y 07) los reparte además `rutas/enlaces/dominio/cu185-enlaces.ts`.
  'AP-CU185-01': 'Ese destino no se puede usar. Tiene que ser una dirección https de un sitio público.',
  'AP-CU185-02': 'Otra persona cambió este enlace mientras lo tenías abierto. Volvé a cargarlo y revisá antes de guardar; lo que escribiste sigue acá.',
  'AP-CU185-03': 'Este destino lo pediste vos: lo tiene que decidir otra persona.',
  'AP-CU185-04': 'Ese destino ya se decidió o se cambió por otro. Volvé a cargar el enlace.',
  'AP-CU185-05': 'Contá por qué. Queda en el historial.',
  'AP-CU185-06': 'Este enlace todavía no tiene un destino aprobado: no hay nada que pausar ni reanudar.',
  'AP-CU185-07': 'El vencimiento tiene que ser una fecha futura.',
  'AP-CU185-08': 'No pudimos seguir la lista desde donde estaba. Volvé a la primera página.',
  'AP-CU185-09': 'No encontramos ese enlace. Buscalo en la lista.',
  // CU-186 y CU-187 · páginas de enlaces y aperturas.
  'AP-CU186-01': 'Hay un bloque que no se puede usar. Revisá el que quedó marcado.',
  'AP-CU186-02': 'Otra persona cambió esta página mientras la tenías abierta. Volvé a cargarla y revisá antes de guardar; lo que escribiste sigue acá.',
  'AP-CU186-03': 'Esta publicación la pediste vos: la tiene que decidir otra persona.',
  'AP-CU186-04': 'Esa versión ya se decidió o se cambió por otra. Volvé a cargar la página.',
  'AP-CU186-05': 'Contá por qué. Queda en el historial.',
  'AP-CU186-06': 'No hay nada nuevo para publicar: la página está vacía o igual a la publicada.',
  'AP-CU186-09': 'No encontramos esa página. Buscala en la lista.',
  'AP-CU187-01': 'Ese rango de fechas no sirve: como máximo un año, y el comienzo antes del final.',
}
