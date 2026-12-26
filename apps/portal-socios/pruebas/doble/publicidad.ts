import type { AnaliticaDelSocio, ImportacionDeCatalogo, ListaDeCategorias, ListaDeFotos, ListaDeMisSocios, ListaDeSucursales, ListaDeUsuariosDelSocio, PaginaDeProductosDelSocio, PaginaDeResenas, PaginaDeSugerencias, PaginaDeVentasDelSocio, PerfilDelPortal, ProductoDelSocio } from 'clientes/angular/publicidad'
import type { Plano } from '../../src/app/nucleo/plano'
import { PERMISOS_DE } from './permisos'
import { PUB_1, PUB_2, PUB_3, SOCIO_A, SOCIO_B } from './comunes'

type P<T> = Plano<T>
const bob = (monto: string) => ({ monto, moneda: 'BOB' as const })
/**
 * El contrato declara `promedio` y `promedioEstrellas` como `string | null` (null sin reseñas); el cliente generado los
 * tipa solo opcionales. El doble manda `null`, como el servidor real: brecha del generador registrada en el REPORTE.
 */
const SIN_PROMEDIO = null as unknown as undefined

type Mio = P<ListaDeMisSocios>['items'][number]
const mio = (socioId: string, razonSocial: string, rol: 'ADMIN' | 'VENTAS' | 'ATENCION'): Mio => ({ socioId, razonSocial, estado: 'ACTIVO', rol, plantilla: rol, permisos: PERMISOS_DE[rol], todasLasSucursales: true, sucursales: [] })
const UNO = 'Tienda Sintética Uno'
export const misSocios = {
  uno: { items: [mio(SOCIO_A, UNO, 'ADMIN')] } satisfies P<ListaDeMisSocios>,
  dos: { items: [mio(SOCIO_A, UNO, 'ADMIN'), mio(SOCIO_B, 'Ferretería Sintética Dos', 'ATENCION')] } satisfies P<ListaDeMisSocios>,
  vacio: { items: [] } satisfies P<ListaDeMisSocios>,
}
export const conRol = (rol: 'ADMIN' | 'VENTAS' | 'ATENCION'): P<ListaDeMisSocios> => ({ items: [mio(SOCIO_A, UNO, rol)] })
/** Un acceso a medida: el rol que ven los sistemas viejos no dice lo que la persona puede. */
export const aMedida = (permisos: Mio['permisos'], sucursales: string[] = []): P<ListaDeMisSocios> => ({ items: [{ ...mio(SOCIO_A, UNO, 'ATENCION'), plantilla: 'A_MEDIDA', permisos, todasLasSucursales: sucursales.length === 0, sucursales }] })

const producto = (publicacionId: string, titulo: string, monto: string, estado: P<ProductoDelSocio>['estado'], estadoModeracion: P<ProductoDelSocio>['estadoModeracion'], extra: Partial<P<ProductoDelSocio>> = {}): P<ProductoDelSocio> => ({
  publicacionId, titulo, texto: 'Descripción sintética del producto.', imagenUrl: null, precio: bob(monto), stock: 12, stockReservado: 2, entregaEstimadaDias: 3, categoria: 'HOGAR', estado, estadoModeracion, motivoRechazo: null, vigenteHasta: null, creadaEn: '2026-11-20T14:00:00Z', ...extra,
})
export const productos = {
  ok: { items: [producto(PUB_1, 'Juego de ollas de acero', '450.00', 'PUBLICADA', 'APROBADA'), producto(PUB_2, 'Licuadora de 600 W', '389.90', 'BORRADOR', 'APROBADA'), producto(PUB_3, 'Set de cuchillos', '120.50', 'PAUSADA', 'RECHAZADA', { motivoRechazo: 'La foto no muestra el producto.' })], proximoCursor: null } satisfies P<PaginaDeProductosDelSocio>,
  vacio: { items: [], proximoCursor: null } satisfies P<PaginaDeProductosDelSocio>,
  get tituloLargo(): P<PaginaDeProductosDelSocio> { return { ...this.ok, items: this.ok.items.map((x) => ({ ...x, titulo: TITULO_SIN_ESPACIOS })) } },
}
export const productoCreado = producto(PUB_2, 'Licuadora de 600 W', '389.90', 'BORRADOR', 'EN_REVISION')

/** Nivel LÍMITE (R0-637 H3): un título válido según el contrato (`maxLength: 120`) y sin un solo espacio. */
export const TITULO_SIN_ESPACIOS = 'REF-' + '0123456789'.repeat(11) + 'ABCDEF'
export const ventas = {
  ok: { items: [
    { compraId: 'b1a2c3d4-0000-4000-8000-000000000001', publicacionId: PUB_1, titulo: 'Juego de ollas de acero', comprador: 'Cliente A.', monto: bob('450.00'), estado: 'RETENIDA', creadaEn: '2026-12-02T10:00:00Z', entregadaEn: null, venceEn: '2030-01-10T10:00:00Z', sucursal: 'Centro' },
    { compraId: 'b1a2c3d4-0000-4000-8000-000000000002', publicacionId: PUB_1, titulo: 'Juego de ollas de acero', comprador: 'Cliente B.', monto: bob('450.00'), estado: 'PAGADA', creadaEn: '2026-11-25T10:00:00Z', entregadaEn: '2026-11-27T16:30:00Z' },
    { compraId: 'b1a2c3d4-0000-4000-8000-000000000003', publicacionId: PUB_3, titulo: 'Set de cuchillos', comprador: 'Cliente C.', monto: bob('120.50'), estado: 'CANCELADA', creadaEn: '2026-11-21T10:00:00Z', entregadaEn: null },
    { compraId: 'b1a2c3d4-0000-4000-8000-000000000004', publicacionId: PUB_1, titulo: 'Juego de ollas de acero', comprador: 'Cliente D.', monto: bob('450.00'), estado: 'PAGADA', creadaEn: '2026-11-20T10:00:00Z', entregadaEn: '2026-11-21T16:30:00Z', pagoRevertidoEn: '2026-12-01T10:00:00Z' },
  ], proximoCursor: null } satisfies P<PaginaDeVentasDelSocio>,
  vacio: { items: [], proximoCursor: null } satisfies P<PaginaDeVentasDelSocio>,
  get tituloLargo(): P<PaginaDeVentasDelSocio> { return { ...this.ok, items: this.ok.items.map((v) => ({ ...v, titulo: TITULO_SIN_ESPACIOS })) } },
}

const dist = (a: number, b: number, c: number, d: number, e: number) => ({ '1': a, '2': b, '3': c, '4': d, '5': e })
export const analitica = {
  ok: {
    desde: '2026-09-06', hasta: '2026-12-05',
    calificacionSocio: { promedio: '4.3', cantidad: 64, distribucion: dist(3, 4, 6, 15, 36) },
    calificacionProductos: { promedio: '4.1', cantidad: 64, distribucion: dist(4, 5, 7, 18, 30) },
    sentimiento: { positivas: 41, neutras: 12, negativas: 7 },
    tendencia: [
      { semana: '2026-10-19', resenas: 6, promedio: '3.8', positivas: 3, negativas: 2 },
      { semana: '2026-10-26', resenas: 8, promedio: '4.0', positivas: 5, negativas: 1 },
      { semana: '2026-11-02', resenas: 9, promedio: '4.2', positivas: 6, negativas: 1 },
      { semana: '2026-11-09', resenas: 7, promedio: '4.4', positivas: 5, negativas: 1 },
      { semana: '2026-11-16', resenas: 11, promedio: '4.5', positivas: 9, negativas: 1 },
      { semana: '2026-11-23', resenas: 12, promedio: '4.6', positivas: 10, negativas: 1 },
    ],
    terminosFrecuentes: [
      { termino: 'entrega rápida', polaridad: 'POSITIVA', menciones: 18 }, { termino: 'buena calidad', polaridad: 'POSITIVA', menciones: 14 },
      { termino: 'bien embalado', polaridad: 'POSITIVA', menciones: 9 }, { termino: 'demora', polaridad: 'NEGATIVA', menciones: 5 }, { termino: 'caja dañada', polaridad: 'NEGATIVA', menciones: 3 },
    ],
    sugerencias: { recibidas: 9, sinLeer: 3, promedioEstrellas: '4.0' },
    ventasConfirmadas: 37,
  } satisfies P<AnaliticaDelSocio>,
  /** Nivel LÍMITE (R0-637 H1): una semana, siete semanas SIN reseñas (`promedio: null`) y dos semanas seguidas. */
  get conHuecos(): P<AnaliticaDelSocio> {
    const vacia = (semana: string) => ({ semana, resenas: 0, promedio: SIN_PROMEDIO, positivas: 0, negativas: 0 })
    return { ...this.ok, tendencia: [
      { semana: '2026-09-07', resenas: 1, promedio: '1.0', positivas: 0, negativas: 1 },
      ...['2026-09-14', '2026-09-21', '2026-09-28', '2026-10-05', '2026-10-12', '2026-10-19', '2026-10-26'].map(vacia),
      { semana: '2026-11-02', resenas: 3, promedio: '5.0', positivas: 3, negativas: 0 },
      { semana: '2026-11-09', resenas: 4, promedio: '4.9', positivas: 4, negativas: 0 },
    ] }
  },
  vacio: {
    desde: '2026-09-06', hasta: '2026-12-05',
    calificacionSocio: { promedio: SIN_PROMEDIO, cantidad: 0, distribucion: dist(0, 0, 0, 0, 0) },
    calificacionProductos: { promedio: SIN_PROMEDIO, cantidad: 0, distribucion: dist(0, 0, 0, 0, 0) },
    sentimiento: { positivas: 0, neutras: 0, negativas: 0 }, tendencia: [], terminosFrecuentes: [],
    sugerencias: { recibidas: 0, sinLeer: 0, promedioEstrellas: SIN_PROMEDIO }, ventasConfirmadas: 0,
  } satisfies P<AnaliticaDelSocio>,
}

/** `texto`, `respuestaSocio` y `respondidaEn` son `string | null` en el contrato; el cliente generado los tipa opcionales (misma brecha). */
const nulo = (v: string | null) => (v ?? SIN_PROMEDIO)
const resena = (n: number, autor: string, e: number, texto: string | null, respuesta: string | null = null) => ({
  resenaId: `c0ffee00-0000-4000-8000-00000000000${n}`, publicacionId: PUB_1, socioId: SOCIO_A, autor, estrellasProducto: e, estrellasSocio: e, texto: nulo(texto), textoFiltrado: false, estado: 'PUBLICADA' as const, respuestaSocio: nulo(respuesta), respondidaEn: nulo(respuesta ? '2026-12-01T12:00:00Z' : null), creadaEn: `2026-11-2${n}T09:00:00Z`,
})
export const resenas = {
  ok: { items: [resena(1, 'Cliente A.', 5, 'Llegó rápido y bien embalado.'), resena(2, 'Cliente B.', 2, 'La caja llegó dañada.'), resena(3, 'Cliente C.', 4, null, 'Gracias por tu compra.')], resumen: analitica.ok.calificacionSocio, proximoCursor: null } satisfies P<PaginaDeResenas>,
  vacio: { items: [], resumen: analitica.vacio.calificacionSocio, proximoCursor: null } satisfies P<PaginaDeResenas>,
}
export const sugerencias = {
  ok: { items: [
    { sugerenciaId: 'd00d0000-0000-4000-8000-000000000001', socioId: SOCIO_A, autor: 'Cliente A.', tipo: 'PRODUCTO', estrellas: 4, texto: 'Sería bueno tener ollas más chicas.', textoFiltrado: false, estado: 'RECIBIDA', creadaEn: '2026-12-03T09:00:00Z' },
    { sugerenciaId: 'd00d0000-0000-4000-8000-000000000002', socioId: SOCIO_A, autor: 'Cliente B.', tipo: 'MEJORA', estrellas: 5, texto: 'Agreguen envío los sábados.', textoFiltrado: false, estado: 'LEIDA', creadaEn: '2026-11-28T09:00:00Z' },
  ], proximoCursor: null } satisfies P<PaginaDeSugerencias>,
  vacio: { items: [], proximoCursor: null } satisfies P<PaginaDeSugerencias>,
}

export const perfil = {
  ok: { socioId: SOCIO_A, razonSocial: 'Tienda Sintética Uno', nit: '0000000000', matriculaSeprec: '00000-00', domicilioLegal: 'Dirección sintética 123', representanteLegal: 'Representante Sintético', logoUrl: null, descripcion: 'Artículos para el hogar.', rubro: 'Hogar', categoriaPrincipal: 'HOGAR', emailContacto: 'contacto@ejemplo.test', telefonoContacto: '+59100000000', estado: 'ACTIVO', camposProtegidos: ['razonSocial', 'numeroDocumento', 'matriculaSeprec', 'domicilioLegal', 'representanteLegalId'] } satisfies P<PerfilDelPortal>,
}

export const usuarios = {
  ok: { items: [
    { representanteId: 'e0e00000-0000-4000-8000-000000000001', usuarioId: 'f0f00000-0000-4000-8000-000000000001', nombre: 'Persona Sintética A', correoEnmascarado: 'a***@ejemplo.test', rol: 'ADMIN', estado: 'ACTIVO', creadoEn: '2026-11-01T10:00:00Z', acceso: { estado: 'ACTIVO' }, version: 0 },
    { representanteId: 'e0e00000-0000-4000-8000-000000000002', usuarioId: 'f0f00000-0000-4000-8000-000000000002', nombre: 'Persona Sintética B', correoEnmascarado: 'b***@ejemplo.test', rol: 'VENTAS', estado: 'ACTIVO', creadoEn: '2026-11-10T10:00:00Z', acceso: { estado: 'ACTIVO' }, version: 0 },
  ] } satisfies P<ListaDeUsuariosDelSocio>,
  vacio: { items: [] } satisfies P<ListaDeUsuariosDelSocio>,
}

const fila = (numeroFila: number, estado: 'VALIDA' | 'CON_ERROR', titulo: string, precio: string, errores: P<ImportacionDeCatalogo>['filas'][number]['errores'] = []) => ({ numeroFila, estado, datos: { titulo, precio, categoria: 'HOGAR', entregaEstimadaDias: '3' }, errores })
export const importacion = {
  conErrores: { importacionId: 'a1a10000-0000-4000-8000-000000000001', socioId: SOCIO_A, formato: 'CSV', estado: 'CON_ERRORES', filasTotal: 3, filasValidas: 2, filasConError: 1, filas: [fila(2, 'VALIDA', 'Taza de cerámica', '35.00'), fila(3, 'CON_ERROR', 'Plato hondo', '12,5', [{ columna: 'precio', codigo: 'FORMATO', mensaje: 'precio' }]), fila(4, 'VALIDA', 'Jarra de vidrio', '60.00')], proximoCursor: null, creadaEn: '2026-12-05T10:00:00Z', confirmadaEn: null } satisfies P<ImportacionDeCatalogo>,
  lista: { importacionId: 'a1a10000-0000-4000-8000-000000000002', socioId: SOCIO_A, formato: 'CSV', estado: 'LISTA', filasTotal: 2, filasValidas: 2, filasConError: 0, filas: [fila(2, 'VALIDA', 'Taza de cerámica', '35.00'), fila(3, 'VALIDA', 'Jarra de vidrio', '60.00')], proximoCursor: null, creadaEn: '2026-12-05T10:00:00Z', confirmadaEn: null } satisfies P<ImportacionDeCatalogo>,
}
export const importacionConfirmada: P<ImportacionDeCatalogo> = { ...importacion.lista, estado: 'CONFIRMADA', confirmadaEn: '2026-12-05T10:05:00Z' }

/** Catálogo interno sintético de categorías (CU-140): códigos y nombres de prueba, no el catálogo real. */
export const categorias = {
  ok: { items: [{ codigo: 'HOGAR', nombre: 'Hogar', orden: 1, iconoClave: 'hogar' }, { codigo: 'TECNOLOGIA', nombre: 'Tecnología', orden: 2, iconoClave: 'tecnologia' }] } satisfies P<ListaDeCategorias>,
}

/** Sucursales sintéticas (CU-168): una con corte al mediodía, una sin horario y una cerrada. */
const tramos = (dias: number[], ...horas: [string, string][]) => dias.flatMap((dia) => horas.map(([abre, cierra]) => ({ dia, abre, cierra })))
export const SUC_1 = '5e7a0000-0000-4000-8000-000000000201'
export const sucursales = {
  ok: { items: [
    { sucursalId: SUC_1, nombre: 'Centro', direccion: 'Calle de prueba 123', ciudad: 'La Paz', referencia: 'Puerta verde', latitud: '-16.495545', longitud: '-68.133623', horario: [...tramos([1, 2, 3, 4, 5], ['08:30', '12:30'], ['14:30', '18:30']), ...tramos([6], ['09:00', '13:00'])], estado: 'ACTIVA' },
    { sucursalId: '5e7a0000-0000-4000-8000-000000000202', nombre: 'Zona Sur', direccion: 'Avenida de prueba 456', ciudad: 'La Paz', referencia: null, latitud: '-16.541230', longitud: '-68.077910', horario: [], estado: 'ACTIVA' },
    { sucursalId: '5e7a0000-0000-4000-8000-000000000203', nombre: 'El Alto', direccion: 'Calle de prueba 789', ciudad: 'El Alto', referencia: null, latitud: '-16.504720', longitud: '-68.163020', horario: tramos([1], ['20:00', '24:00']), estado: 'INACTIVA' },
  ] } satisfies P<ListaDeSucursales>,
  vacio: { items: [] } satisfies P<ListaDeSucursales>,
}

/** Fotos de un producto (CU-147): portada, una aprobada, una en revisión y una rechazada. */
const foto = (n: number, portada: boolean, estadoModeracion: 'EN_REVISION' | 'APROBADA' | 'RECHAZADA', textoAlternativo: string | null = null, motivoRechazo: string | null = null) => ({ fotoId: `5e7a0000-0000-4000-8000-00000000030${n}`, portada, textoAlternativo, estadoModeracion, motivoRechazo })
export const fotos = {
  ok: { items: [foto(1, true, 'APROBADA'), foto(2, false, 'APROBADA', 'De costado'), foto(3, false, 'EN_REVISION', 'Con su caja'), foto(4, false, 'RECHAZADA', null, 'La foto tiene un teléfono.')] } satisfies P<ListaDeFotos>,
  llena: { items: Array.from({ length: 10 }, (_, i) => ({ ...foto(0, i === 0, 'APROBADA'), fotoId: `5e7a0000-0000-4000-8000-0000000004${String(i).padStart(2, '0')}` })) } satisfies P<ListaDeFotos>,
}
