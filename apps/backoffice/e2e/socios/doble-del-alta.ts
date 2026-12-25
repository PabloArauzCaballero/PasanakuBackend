import type { Page, Route } from '@playwright/test'

/**
 * **BACKEND SIMULADO, DECLARADO** (regla 65 y 80.3.10). Doble CON ESTADO del alta de un negocio con la forma exacta de
 * `publicidad.yaml` 3.0.0 y `nucleo-financiero.yaml` y datos SINTÉTICOS. Prueba la interfaz, no los servicios: el mismo
 * recorrido contra los servicios reales es `docs/trabajo/2026-12-25-e7-kyp-proveedores/recorrido/recorrido_nuevo.py`.
 *
 * Tres niveles del contrato: **aceptado** (el alta completa), **límite** (planilla con errores de celda; repetir la misma
 * operación no duplica; dos personas editando el mismo expediente) e **inválido** (`fallar` por operación: 503 del
 * cribado, 500 de la bandeja, 422 de la planilla, 409 de la versión).
 */
export const SOCIO = '6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41'
export const OTRO = '7f8b4a23-9c5d-4e3f-8a2b-1d6c8e0f3b52'

type Doc = { documentoId: string; tipo: string; tipoContenido: string; tamanoBytes: number; huellaSha256: string; estado: string; creadoEn: string; reservado: boolean }
export type Fallas = Partial<Record<'bandeja' | 'cribado' | 'planilla' | 'version', number>>

export function estadoInicial() {
  return {
    estado: 'BORRADOR' as string,
    version: 0,
    domicilio: 'Calle Ficticia 123',
    representante: null as null | { usuarioId: string; nombre: string; kycAprobado: boolean },
    beneficiarios: [] as Record<string, unknown>[],
    coincidencias: [] as Record<string, unknown>[],
    paquete: null as null | Record<string, unknown>,
    usuarios: [] as Record<string, unknown>[],
    sinRol: [] as Record<string, unknown>[],
    documentos: [] as Doc[],
    cribado: null as null | { cribadoId: string; resultado: string },
    cuenta: null as null | Record<string, unknown>,
    invitaciones: 0,
    importaciones: 0,
    pedidosPorClave: new Map<string, number>(),
  }
}
export type Estado = ReturnType<typeof estadoInicial>

const json = (route: Route, status: number, cuerpo: unknown) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })
const error = (route: Route, status: number, codigo: string) => json(route, status, { codigo, mensaje: 'mensaje del servidor (no se muestra)', trazaId: 'traza-e2e' })

function faltantes(e: Estado): string[] {
  const tipos = new Set(e.documentos.map((d) => d.tipo))
  const f: string[] = []
  if (!tipos.has('NIT')) f.push('DOCUMENTO_NIT')
  if (!tipos.has('MATRICULA_SEPREC')) f.push('DOCUMENTO_MATRICULA_SEPREC')
  if (!tipos.has('PODER_REPRESENTANTE')) f.push('DOCUMENTO_PODER_REPRESENTANTE')
  if (!e.representante) f.push('REPRESENTANTE_LEGAL')
  if (!e.beneficiarios.length) f.push('BENEFICIARIOS_FINALES')
  if (!e.cribado || !['SIN_COINCIDENCIA', 'DESCARTADA'].includes(e.cribado.resultado)) f.push('CRIBADO')
  if (e.beneficiarios.some((b) => !['SIN_COINCIDENCIA', 'DESCARTADA'].includes(String(b['resultadoCribado'])))) f.push('CRIBADO_BENEFICIARIOS')
  if (e.coincidencias.some((c) => c['estado'] === 'CONFIRMADA')) f.push('COINCIDENCIA_CONFIRMADA')
  if (e.cuenta?.['estadoVerificacion'] !== 'VERIFICADO') f.push('CUENTA_BANCARIA_VERIFICADA')
  return f
}

function pasoActual(e: Estado): string {
  if (e.estado === 'APROBADO') return !e.paquete ? 'PAQUETE' : e.usuarios.length ? 'LISTO' : 'ACCESOS'
  const f = faltantes(e)
  if (f.some((x) => x.startsWith('DOCUMENTO_'))) return 'DOCUMENTOS'
  if (f.some((x) => x.startsWith('REPRESENTANTE') || x.startsWith('BENEFICIARIOS'))) return 'PERSONAS'
  return f.length ? 'CUENTA' : 'DECISION'
}

export const PAQUETE = {
  paqueteId: '00000000-0000-4000-8000-0000000000e1', codigo: 'GENERAL', nombre: 'General', descripcion: 'Sin topes: todo lo que ofrece el marketplace.', maxProductos: null, maxSucursales: null, maxUsuarios: null,
  incluyeChat: true, incluyePublicidad: true, incluyeImportacion: true, todasLasCategorias: true, categorias: [], estado: 'ACTIVO', version: 1, negocios: 4,
}
const OTRO_PAQUETE = { ...PAQUETE, paqueteId: '00000000-0000-4000-8000-0000000000e2', codigo: 'SINTETICO', nombre: 'Sintético de prueba', descripcion: 'Con topes, para la prueba.', maxProductos: 20, maxSucursales: 1, maxUsuarios: 3, incluyePublicidad: false, todasLasCategorias: false, categorias: ['HOGAR'], negocios: 0 }
const CATEGORIAS = [{ codigo: 'HOGAR', nombre: 'Hogar' }, { codigo: 'MODA', nombre: 'Moda' }]

function expediente(e: Estado) {
  return {
    socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', nit: '1234567', matriculaSeprec: 'SEP-0001', domicilioLegal: e.domicilio,
    estadoSocio: e.estado === 'APROBADO' ? 'ACTIVO' : 'POSTULADO', estado: e.estado, documentos: e.documentos,
    representanteLegal: e.representante, beneficiarios: e.beneficiarios, coincidencias: e.coincidencias, umbralDeParticipacion: '20', paquete: e.paquete, usuariosActivos: e.usuarios.length, pasoActual: pasoActual(e), version: e.version,
    rubro: 'Alimentos', emailContacto: 'contacto@ejemplo.invalid', telefonoContacto: null, cargadoPorMi: false,
    cribado: e.cribado, listasSimuladas: !!e.cribado || e.beneficiarios.some((b) => !!b.resultadoCribado), cuentaBancaria: e.cuenta ? { enmascarado: e.cuenta['enmascarado'], estadoVerificacion: e.cuenta['estadoVerificacion'] } : null,
    faltantes: faltantes(e), motivoDecision: null, abiertoPorMi: false, resueltoEn: null, creadoEn: '2026-12-01T12:00:00Z',
  }
}

const FILAS_CON_ERROR = [
  { numeroFila: 1, estado: 'VALIDA', datos: { titulo: 'Pan integral', texto: 'Pan de molde sintético', precio: '12.50', stock: '10', entregaEstimadaDias: '2', categoria: 'ALIMENTOS', imagen: 'pan.jpg', vigenteHasta: null }, errores: [] },
  { numeroFila: 2, estado: 'CON_ERROR', datos: { titulo: 'Torta de cumpleaños sintética', texto: null, precio: 'doce', stock: '3', entregaEstimadaDias: '5', categoria: 'POSTRES', imagen: null, vigenteHasta: null },
    errores: [{ columna: 'precio', codigo: 'FORMATO', mensaje: 'El precio va con punto y dos decimales, por ejemplo 12.50' }, { columna: 'categoria', codigo: 'CATEGORIA_DESCONOCIDA', mensaje: 'Esa categoría no existe en el catálogo' }] },
]

/** Instala el doble en la página. Devuelve el estado para que la prueba lo inspeccione (p. ej. cuántas invitaciones salieron). */
export async function instalarDoble(page: Page, fallas: Fallas = {}, estado: Estado = estadoInicial()): Promise<Estado> {
  await page.route(/\/api\/v1\/(socios|billeteras-de-socio)\//, async (route) => {
    const req = route.request()
    const ruta = new URL(req.url()).pathname.replace(/^.*\/api\/v1/, '')
    const metodo = req.method()
    const clave = req.headers()['idempotency-key']
    if (clave) estado.pedidosPorClave.set(clave, (estado.pedidosPorClave.get(clave) ?? 0) + 1)

    if (metodo === 'GET' && ruta === '/socios/expedientes') {
      if (fallas.bandeja) return error(route, fallas.bandeja, 'AP-SISTEMA-01')
      const sinNadie = { socioId: OTRO, razonSocial: 'Librería Inventada SRL', estado: 'APROBADO', faltantes: 0, sinAdministrador: true, creadoEn: '2026-11-20T12:00:00Z' }
      if (new URL(req.url()).searchParams.get('sinAdministrador') === 'true') return json(route, 200, { items: [sinNadie], proximoCursor: null })
      const otro = { socioId: OTRO, razonSocial: 'Ferretería Ficticia SA', estado: 'OBSERVADO', faltantes: 2, sinAdministrador: false, creadoEn: '2026-11-28T12:00:00Z' }
      return json(route, 200, { items: [{ socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', estado: estado.estado, faltantes: faltantes(estado).length, sinAdministrador: false, creadoEn: '2026-12-01T12:00:00Z' }, otro], proximoCursor: null })
    }
    if (metodo === 'GET' && ruta === `/socios/expedientes/${SOCIO}`) return json(route, 200, expediente(estado))
    if (metodo === 'POST' && ruta === '/socios/expedientes') return json(route, 201, expediente(estado))
    if (metodo === 'PATCH' && ruta === `/socios/expedientes/${SOCIO}`) {
      if (fallas.version) {
        fallas.version = undefined
        Object.assign(estado, { domicilio: 'Avenida de Otra Persona 9', version: estado.version + 1 })
        return error(route, 409, 'AP-CU143-13')
      }
      const { version, domicilioLegal } = req.postDataJSON() as { version: number; domicilioLegal: string }
      if (version !== estado.version) return error(route, 409, 'AP-CU143-13')
      Object.assign(estado, { domicilio: domicilioLegal, version: version + 1 })
      return json(route, 200, expediente(estado))
    }
    if (metodo === 'PUT' && ruta === `/socios/expedientes/${SOCIO}/representante-legal`) {
      estado.representante = { usuarioId: '00000000-0000-4000-8000-0000000000a1', nombre: 'Ana P.', kycAprobado: true }
      return json(route, 200, expediente(estado))
    }
    if (metodo === 'PUT' && ruta === `/socios/expedientes/${SOCIO}/beneficiarios`) {
      const { beneficiarios } = req.postDataJSON() as { beneficiarios: { documento: string }[] }
      estado.beneficiarios = beneficiarios.map(({ documento, ...b }, i) => ({ ...b, beneficiarioId: `b-${i}`, documentoEnmascarado: `***${documento.slice(-3)}`, resultadoCribado: null }))
      return json(route, 200, expediente(estado))
    }
    if (metodo === 'POST' && ruta === `/socios/expedientes/${SOCIO}/revision`) {
      estado.estado = 'EN_REVISION'
      return json(route, 200, expediente(estado))
    }
    if (metodo === 'GET' && ruta === '/socios/paquetes') return json(route, 200, { items: [PAQUETE, OTRO_PAQUETE], categoriasDisponibles: CATEGORIAS })
    if (ruta === `/socios/${SOCIO}/paquete`) {
      if (metodo === 'PUT') estado.paquete = { paqueteId: PAQUETE.paqueteId, codigo: PAQUETE.codigo, nombre: PAQUETE.nombre }
      if (!estado.paquete) return error(route, 404, 'AP-VAL-05')
      return json(route, 200, { paquete: PAQUETE, vigenteDesde: '2026-12-05T12:00:00Z', uso: { productos: 0, usuarios: estado.usuarios.length } })
    }
    if (metodo === 'GET' && ruta === `/socios/${SOCIO}/usuarios`) return json(route, 200, { items: estado.usuarios, sinRol: estado.sinRol })
    if (metodo === 'POST' && ruta === `/socios/expedientes/${SOCIO}/documentos`) {
      const cuerpo = req.postDataBuffer()?.toString('latin1') ?? ''
      const tipo = /name="tipo"\r\n\r\n([A-Z_]+)/.exec(cuerpo)?.[1] ?? 'OTRO'
      const doc = { documentoId: `00000000-0000-4000-8000-${String(estado.documentos.length + 1).padStart(12, '0')}`, tipo, tipoContenido: 'application/pdf', tamanoBytes: 2048, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-05T12:00:00Z', reservado: !['NIT', 'MATRICULA_SEPREC'].includes(tipo) }
      estado.documentos.push(doc)
      return json(route, 201, doc)
    }
    if (metodo === 'POST' && ruta === `/socios/expedientes/${SOCIO}/cribado`) {
      if (fallas.cribado) {
        fallas.cribado = undefined // la siguiente vez responde: el reintento funciona
        return error(route, 503, 'AP-CU143-08')
      }
      estado.beneficiarios = estado.beneficiarios.map((b) => ({ ...b, resultadoCribado: 'SIN_COINCIDENCIA' }))
      estado.cribado = { cribadoId: '00000000-0000-4000-8000-0000000000cc', resultado: 'SIN_COINCIDENCIA' }
      estado.estado = 'EN_REVISION' // como el servidor: un control limpio ya lo deja en revisión
      return json(route, 200, expediente(estado))
    }
    if (metodo === 'POST' && ruta === `/socios/expedientes/${SOCIO}/decision`) {
      const { decision } = req.postDataJSON() as { decision: string }
      if (decision === 'APROBAR' && faltantes(estado).length) return json(route, 409, { codigo: 'AP-CU143-05', mensaje: 'x', trazaId: 't', detalle: { faltantes: faltantes(estado) } })
      estado.estado = decision === 'APROBAR' ? 'APROBADO' : decision === 'RECHAZAR' ? 'RECHAZADO' : 'OBSERVADO'
      return json(route, 200, expediente(estado))
    }
    if (ruta === `/billeteras-de-socio/${SOCIO}/cuenta-bancaria`) {
      if (metodo === 'GET') return estado.cuenta ? json(route, 200, estado.cuenta) : error(route, 404, 'AP-VAL-404')
      const e = req.postDataJSON() as { entidadFinanciera: string; numeroCuenta: string; titularNombre: string; titularDocumento: string }
      if (e.titularDocumento !== '1234567') return error(route, 422, 'AP-CU149-05')
      estado.cuenta = { instrumentoId: '00000000-0000-4000-8000-0000000000b1', entidadFinanciera: e.entidadFinanciera, enmascarado: `****${e.numeroCuenta.slice(-4)}`, titularNombre: e.titularNombre, moneda: 'BOB', estadoVerificacion: 'PENDIENTE', bloqueadoHasta: '2026-12-08T12:00:00Z', verificadoEn: null }
      return json(route, 200, estado.cuenta)
    }
    if (metodo === 'POST' && ruta === `/billeteras-de-socio/${SOCIO}/cuenta-bancaria/verificacion`) {
      if (!estado.cuenta) return error(route, 404, 'AP-VAL-404')
      estado.cuenta = { ...estado.cuenta, estadoVerificacion: 'VERIFICADO', verificadoEn: '2026-12-05T12:30:00Z' }
      return json(route, 200, estado.cuenta)
    }
    if (metodo === 'POST' && ruta === `/socios/${SOCIO}/usuarios/r-9/rol`) {
      const u = { ...estado.sinRol[0], usuarioId: 'u-9', rol: (req.postDataJSON() as { rol: string }).rol, permisos: [], todasLasSucursales: true, sucursales: [], version: 2, estado: 'ACTIVO', acceso: { estado: 'INVITACION_PENDIENTE', invitacionVenceEn: '2026-12-08T12:00:00Z' }, invitacionEnviada: true, creadoEn: '2026-10-05T12:00:00Z' }
      Object.assign(estado, { usuarios: [...estado.usuarios, u], sinRol: [] })
      return json(route, 200, u)
    }
    if (metodo === 'POST' && ruta === `/socios/${SOCIO}/usuarios`) {
      const u = { representanteId: 'r-1', usuarioId: 'u-2', nombre: 'Bruno S.', correoEnmascarado: 'b***@e***.invalid', rol: 'ADMIN', plantilla: 'ADMIN', permisos: [], todasLasSucursales: true, sucursales: [], version: 1, estado: 'ACTIVO', acceso: { estado: 'INVITACION_PENDIENTE', invitacionVenceEn: '2026-12-08T12:00:00Z' }, invitacionEnviada: true, creadoEn: '2026-12-05T12:00:00Z' }
      if (!(clave && estado.pedidosPorClave.get(clave)! > 1)) estado.invitaciones++
      estado.usuarios = [u]
      return json(route, 201, u)
    }
    if (metodo === 'POST' && ruta === `/socios/${SOCIO}/importaciones`) {
      if (fallas.planilla) {
        fallas.planilla = undefined
        return error(route, 422, 'AP-CU144-01')
      }
      estado.importaciones++
      const conErrores = estado.importaciones === 1
      const filas = conErrores ? FILAS_CON_ERROR : [FILAS_CON_ERROR[0]]
      return json(route, 201, { importacionId: `00000000-0000-4000-8000-00000000000${estado.importaciones}`, socioId: SOCIO, formato: 'CSV', estado: conErrores ? 'CON_ERRORES' : 'LISTA', filasTotal: filas.length, filasValidas: 1, filasConError: conErrores ? 1 : 0, filas, proximoCursor: null, creadaEn: '2026-12-05T12:00:00Z', confirmadaEn: null })
    }
    if (metodo === 'POST' && /\/socios\/[^/]+\/importaciones\/[^/]+\/descarte$/.test(ruta)) {
      return json(route, 200, { importacionId: 'x', socioId: SOCIO, formato: 'CSV', estado: 'DESCARTADA', filasTotal: 2, filasValidas: 1, filasConError: 1, filas: FILAS_CON_ERROR, proximoCursor: null, creadaEn: '2026-12-05T12:00:00Z', confirmadaEn: null })
    }
    if (metodo === 'POST' && /\/socios\/[^/]+\/importaciones\/[^/]+\/confirmacion$/.test(ruta)) {
      return json(route, 200, { importacionId: 'x', socioId: SOCIO, formato: 'CSV', estado: 'CONFIRMADA', filasTotal: 1, filasValidas: 1, filasConError: 0, filas: [{ ...FILAS_CON_ERROR[0], estado: 'CREADA' }], proximoCursor: null, creadaEn: '2026-12-05T12:00:00Z', confirmadaEn: '2026-12-05T12:05:00Z' })
    }
    return error(route, 404, 'AP-VAL-404')
  })
  return estado
}

/**
 * R0 #639 H12: anota cada respuesta 4xx/5xx como «estado METODO ruta». Un «Failed to load resource» de la consola no
 * dice cual fue; esta lista si, y cada prueba declara cuales espera (nada mas).
 */
export function vigilarRed(page: Page): string[] {
  const respuestas: string[] = []
  page.on('response', (r) => {
    if (r.status() >= 400) respuestas.push(`${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`)
  })
  return respuestas
}
