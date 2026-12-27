import type { ExplicacionDeModulo } from './tipos'

/** CU-185 · Enlaces cortos con QR. */
export const moduloEnlacesExplicacion: ExplicacionDeModulo = {
  modulo: 'Enlaces y QR',
  prefijos: ['/enlaces'],
  sistemas:
    'Módulo `enlaces` del servicio publicidad (ADR-088). Cada enlace es un código al azar que redirige con 302 sin caché al destino vigente. Un dominio fuera de `ENLACES_DOMINIOS_PERMITIDOS` exige la aprobación de otra persona (`ENLACES_APROBAR`, R-ENL-03).',
  negocio:
    'Direcciones cortas y códigos QR para carteles, volantes y mensajes. Se imprimen una sola vez y después se puede corregir a dónde llevan.',
  vistas: {
    '/enlaces': {
      sistemas: 'Lista por cursor de `GET /enlaces`, con filtro por situación y por destinos que esperan aprobación. Crear exige `ENLACES_GESTIONAR`.',
      negocio: 'Todos los enlaces que compartimos, cuáles funcionan hoy y cuáles esperan que alguien los revise.',
    },
    '/enlaces/[enlaceId]': {
      sistemas: 'Ficha de un enlace: destino vigente, propuesta pendiente, QR para imprimir e historial que no se edita. Los cambios mandan la versión vista y reciben 409 si otra persona lo cambió antes.',
      negocio: 'Acá se baja el QR, se cambia a dónde lleva, se pausa si algo salió mal y se ve quién hizo cada cambio.',
    },
    '/enlaces/paginas': {
      sistemas: 'Lista por cursor de `GET /paginas-de-enlaces` (CU-186), con filtro de las que esperan aprobación.',
      negocio: 'Las páginas con varios botones que compartimos en una sola dirección.',
    },
    '/enlaces/paginas/[paginaId]': {
      sistemas: 'Borrador, publicación con versiones inmutables, aprobación por otra persona y aperturas por día (CU-186, CU-187, ADR-089).',
      negocio: 'Acá se arma la página, se ve cómo queda, se publica y se vuelve a una versión anterior.',
    },
  },
}
