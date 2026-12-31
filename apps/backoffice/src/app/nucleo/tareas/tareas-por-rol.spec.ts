import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { provideHttpClient } from '@angular/common/http'
import { provideHttpClientTesting } from '@angular/common/http/testing'
import { EnvironmentInjector, provideZonelessChangeDetection, runInInjectionContext } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, UrlSegment, UrlTree, type Route, type Routes } from '@angular/router'
import { of } from 'rxjs'
import { describe, expect, it } from 'vitest'
import { routes } from '../../app.routes'
import { EstadoDelAutenticador } from '../../rutas/ingreso/autenticador/dominio/factor-totp'
import { leerCatalogoDeRoles } from '../catalogo-de-roles.pruebas'
import { GATEWAY } from '../gateway'
import { Sesion } from '../sesion'
import { LlamadasPorPantalla } from './llamadas-por-pantalla.pruebas'
import { contratoDe, operacionesDelServidor, permisosDe, type Operacion } from './permisos-del-servidor.pruebas'
import { tareasQueNoCierran, type PantallaConLlamadas } from './tareas-que-no-cierran.pruebas'

/**
 * **¿Puede cada rol sembrado terminar su trabajo?** Cruza tres fuentes reales: las rutas con sus guardias, lo que cada
 * pantalla le pide al servidor (leído del código) y el permiso que cada operación exige en Java. Los casos conocidos están
 * en `tareas-que-no-cierran.txt`; esa lista solo se achica: uno nuevo, o uno ya resuelto que siga escrito, falla.
 *
 * No prueba: un botón que la pantalla esconde por otro permiso, un segundo factor, un rechazo por regla de negocio ni un
 * servidor en marcha. Una pantalla que «pide» algo puede pedirlo solo al tocar un botón.
 */
const RAIZ = join(process.cwd(), '../..')
const LISTA = join(process.cwd(), 'src/app/nucleo/tareas/tareas-que-no-cierran.txt')
const { roles, tokenDe } = leerCatalogoDeRoles(readFileSync(join(RAIZ, 'sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))
/** Quien usa la app o es otro servicio no trabaja en el backoffice. */
const DEL_PERSONAL = [...roles].filter((r) => !r.startsWith('SERVICIO_') && !['PARTICIPANTE', 'ORGANIZADOR', 'ANUNCIANTE'].includes(r))
const TOKENS = new Map(DEL_PERSONAL.map((r) => [r, [...tokenDe(r), 'BACKOFFICE']]))
/** Lecturas que la pantalla pide solo con el permiso, o cuya falta explica en su lugar. Mirado en el código el 2026-12-25. */
const CONDICIONALES: Record<string, string> = {
  '/contabilidad/contratos GET /erp/proveedores': 'se piden en el alta de un contrato, que solo ve quien tiene CONTABILIDAD_ERP_CONTRATOS (`pantalla-de-contratos.ts`)',
  '/tablero': 'cada bandeja se pide si el rol la atiende (`bandejas.ts`)',
  '/contabilidad/restituciones GET /contabilidad/restituciones/{reversoId}/reclamos': '«Ver reclamos» aparece solo con RESTITUCION_AUTORIZAR (`tarjeta-de-restitucion.ts`)',
  '/ GET /indicadores/catalogo-de-datos': 'el buscador pide las tablas con `ver:catalogo`',
  '/ GET /notificaciones/avisos-internos': 'la campana aparece con uno de los permisos que pide el servidor',
  '/tablero/comercial GET /indicadores/operacion/endpoints': 'solo el tablero de sistemas monta esa tabla',
  '/tablero/financiero GET /indicadores/operacion/endpoints': 'solo el tablero de sistemas monta esa tabla',
  '/grupos/:grupoId GET /qr/simulador/grupos/{grupoId}/pagos': 'el sondeo pide PAGO_SIMULAR',
  '/ GET /aportes/simulador-de-pagos': 'el menú lo pregunta con PAGO_SIMULAR y RECARGA_VER (`simulador-de-pagos.ts`)',
  '/ GET /billetera/simulaciones': 'el menú lo pregunta con uno de los permisos que pide el servidor (`simulador-de-pagos.ts`)',
  '/ GET /qr/simulador/grupos/{grupoId}/pagos': 'el sondeo pide PAGO_SIMULAR (`simulador-de-pagos.ts`)',
  '/soporte/respuestas GET /conversaciones/soporte/atencion/respuestas/{respuestaId}/versiones': '«Ver cambios» aparece solo con RESPUESTA_SOPORTE_EDITAR (`pantalla-de-respuestas.ts`)',
  '/soporte/tickets/:ticketId GET /conversaciones/soporte/atencion/respuestas/{respuestaId}/versiones': 'la ficha solo lista las respuestas para elegir una; no pide sus cambios (`elegir-respuesta.ts`)',
  '/soporte/tickets/:ticketId GET /conversaciones/soporte/atencion/operadores': 'se pide al reasignar, que solo ve quien atiende (`pantalla-de-ticket.html`)',
  '/soporte/tickets/:ticketId GET /conversaciones/soporte/atencion/respuestas': 'se piden desde el redactor, que solo ve quien atiende (`impedimento`)',
  '/operacion/pagos-simulados': 'cuotas, recargas y retiros aparecen cada uno con su permiso (`Sesion.simulables`)',
  '/operacion/reclamos GET /reclamos/{reclamoId}': 'la ficha se pide al responder, con RECLAMO_ATENDER',
  '/cumplimiento/uif/requerimientos GET /uif/requerimientos/{requerimientoId}/respuesta': 'el botón exige el permiso de aprobar',
  '/contabilidad/compras GET /erp/ordenes-de-compra': 'la pestaña aparece con uno de los permisos que pide el servidor',
  '/contabilidad/compras GET /erp/proveedores': 'la pestaña «Proveedores» y el alta de una orden exigen CONTABILIDAD_ERP_COMPRAS o CUENTAS_POR_PAGAR',
  '/contabilidad/compras GET /erp/opciones-de-gasto': 'se piden al crear una orden o cargar una factura, que exigen esos mismos permisos',
  '/contabilidad/compras GET /erp/documentos-sin-autor': 'la pestaña aparece con uno de los permisos que pide el servidor',
  '/contabilidad/compras GET /erp/anulaciones-pendientes': 'la pestaña «Anulaciones» pide cuentas por pagar o pagar: quien solo firma no la ve',
  '/contabilidad/compras GET /erp/cuentas-por-cobrar/{cuentaId}/cobros': 'solo lo pide la anulación de un cobro, dentro de «Anulaciones»',
  '/contabilidad/compras GET /erp/terceros/{terceroId}/cuentas': 'las cuentas se abren desde «Proveedores», que quien solo firma no ve',
  '/cumplimiento/verificaciones/:verificacionId GET /identidad/verificaciones/{verificacionId}/fotos/{cara}/contenido': 'sin DOCUMENTO_IDENTIDAD_VER la ficha explica que falta el permiso',
  '/cumplimiento/negocios/:socioId GET /socios/expedientes/{socioId}/documentos/{documentoId}/contenido': 'Cumplimiento abre todos por la apertura con motivo; la descarga directa es la de Publicidad (`seccion-de-documentos.ts`)',
  '/operacion/retiros-pendientes GET /contabilidad/retiros-pendientes/{ordenId}/titular': 'se pide al abrir «Liberar», que solo se muestra con TESORERIA_OPERAR',
  '/operacion/por-autorizar': 'cada sección aparece con el permiso que pide su servicio',
  '/publicidad/campanas GET /publicidad/anunciantes': 'se piden al abrir «Nueva campaña», que exige el permiso',
  '/publicidad/anuncios/:anuncioId GET /anuncios/imagenes': 'la ficha usa el mismo servicio que el editor, pero no pide las opciones: solo ver, pausar y reanudar',
  '/publicidad/anuncios/:anuncioId GET /anuncios/lugares': 'la ficha usa el mismo servicio que el editor, pero no pide las opciones: solo ver, pausar y reanudar',
  '/publicidad/anuncios/:anuncioId GET /anuncios/publicos': 'la ficha usa el mismo servicio que el editor, pero no pide las opciones: solo ver, pausar y reanudar',
  '/configuracion/parametros-financieros GET /grupos/backoffice': 'explica que falta el permiso (`grupos-que-afecta.ts`)',
}
/** Vive en `packages/tutoriales` y no le pide nada al servidor. */
const FUERA_DE_LA_APP = ['PantallaCentroDeAyuda']

let siguiente = 0
type Guardia = { guardia: NonNullable<Route['canMatch']>[number]; ruta: Route; desde: number }
type Pantalla = PantallaConLlamadas & { guardias: readonly Guardia[] }

/** Cada pantalla de las rutas reales, con la cadena entera de guardias que atraviesa. El marco (menú, avisos) cuenta como una. */
async function pantallasDe(rutas: Routes, llamadas: LlamadasPorPantalla, prefijo = '', antes: readonly Guardia[] = []): Promise<Pantalla[]> {
  const salida: Pantalla[] = []
  for (const r of rutas) {
    const ruta = r.path ? `${prefijo}/${r.path}` : prefijo
    const guardias = [...antes, ...(r.canMatch ?? []).map((guardia) => ({ guardia, ruta: r, desde: prefijo.split('/').length }))]
    const clase = ((await r.loadComponent?.()) ?? r.component) as { name: string } | undefined
    const nombre = clase?.name.replace(/^_/, '')
    if (nombre) salida.push({ id: siguiente++, ruta: ruta || '/', guardias, pide: FUERA_DE_LA_APP.includes(nombre) ? [] : llamadas.de(nombre) })
    const hijas = r.children ?? (r.loadChildren ? ((await r.loadChildren()) as Routes) : [])
    salida.push(...(await pantallasDe(hijas, llamadas, ruta, guardias)))
  }
  return salida
}

/** Corre las guardias reales con el token de cada rol. `requiereSesion` y el autenticador contestan por observable: pasan. */
function aperturas(pantallas: readonly Pantalla[]): Set<string> {
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: GATEWAY, useValue: '/api/v1' },
      { provide: EstadoDelAutenticador, useValue: { consultar: () => of(true), marcarConfirmado: () => undefined } },
    ],
  })
  const sesion = TestBed.inject(Sesion)
  const inyector = TestBed.inject(EnvironmentInjector)
  const abiertas = new Set<string>()
  for (const [rol, token] of TOKENS) {
    sesion.abrir('token', token, 'OPERADOR')
    for (const p of pantallas) {
      const deja = ({ guardia, ruta, desde }: Guardia) => {
        const segmentos = p.ruta.split('/').slice(desde).map((x) => new UrlSegment(x, {}))
        const r = runInInjectionContext(inyector, () => (guardia as (...a: unknown[]) => unknown)(ruta, segmentos))
        return r !== false && !(r instanceof UrlTree)
      }
      if (p.guardias.every(deja)) abiertas.add(`${rol} ${p.id}`)
    }
  }
  return abiertas
}

describe('tareas que cada rol puede terminar', () => {
  it('no aparece ninguna tarea nueva sin terminar, y las resueltas salen de la lista', async () => {
    const operaciones = operacionesDelServidor(RAIZ)
    const pantallas = await pantallasDe(routes, new LlamadasPorPantalla(join(process.cwd(), 'src/app'), contratoDe(operaciones)))
    const publicadas = new Set(operaciones.map((o) => `${o.metodo} ${o.ruta}`))
    const abiertas = aperturas(pantallas)

    expect(pantallas.length, 'pantallas recorridas').toBeGreaterThan(80)
    expect(TOKENS.size, 'roles del personal').toBeGreaterThan(25)
    expect(pantallas.flatMap((p) => p.pide).filter((l) => !publicadas.has(l)), 'llamadas que ningún contrato publica').toEqual([])
    expect(operaciones.flatMap((o) => o.codigos).filter((c) => !/^[A-Z][A-Z_]+$/.test(c)), 'códigos que no se pudieron leer').toEqual([])

    const hoy = tareasQueNoCierran({ pantallas, operaciones, tokens: TOKENS, abre: (rol, id) => abiertas.has(`${rol} ${id}`), condicionales: Object.keys(CONDICIONALES) })
    const conocidas = readFileSync(LISTA, 'utf8').split('\n').filter((l) => l && !l.startsWith('#'))
    expect(hoy.filter((l) => !conocidas.includes(l)), 'tareas nuevas que alguien no puede terminar').toEqual([])
    expect(conocidas.filter((l) => !hoy.includes(l)), 'ya resueltas: borralas de tareas-que-no-cierran.txt').toEqual([])
  }, 90_000)

  // Lo mismo, con un recorrido chico y sintético: qué detecta y qué no.
  const PAGAR: Operacion = { id: 'x pagar', metodo: 'POST', ruta: '/pagos', codigos: ['PAGAR'] }
  const LISTAR: Operacion = { id: 'x listar', metodo: 'GET', ruta: '/pagos', codigos: ['VER'] }
  const recorrer = (tokens: Record<string, string[]>, abre: (rol: string) => boolean, pide = ['POST /pagos', 'GET /pagos']) =>
    tareasQueNoCierran({ pantallas: [{ id: 1, ruta: '/caja', pide }], operaciones: [PAGAR, LISTAR], tokens: new Map(Object.entries(tokens)), abre })

  it('quien abre la pantalla y tiene los permisos termina la tarea', () => {
    expect(recorrer({ CAJA: ['PAGAR', 'VER'] }, () => true)).toEqual([])
  })

  it('si uno tiene el permiso y otro la pantalla, no la termina nadie', () => {
    expect(recorrer({ PAGA: ['PAGAR'], MIRA: ['VER'] }, (rol) => rol === 'MIRA')).toEqual(['nadie POST /pagos'])
  })

  it('dice el rol que tiene el permiso y no la pantalla, y la lectura que se le niega a quien entra', () => {
    expect(recorrer({ CAJA: ['PAGAR', 'VER'], PAGA: ['PAGAR'], OTRO: [] }, (rol) => rol !== 'PAGA')).toEqual(['lectura /caja GET /pagos · OTRO', 'rol PAGA POST /pagos'])
  })

  it('dice lo que el servidor permite y ninguna pantalla ofrece', () => {
    expect(recorrer({ CAJA: ['PAGAR', 'VER'] }, () => true, ['GET /pagos'])).toEqual(['sin-pantalla POST /pagos'])
  })

  it('lee el permiso con sus alternativos y sus constantes, y una constante que no encuentra no se la da a nadie', () => {
    const java = `
    private static final String VER = "PAGOS_VER";
    @Override
    @Permiso("PAGAR")
    @PermisoAlternativo({VER, AJENA})
    public ResponseEntity<Salida> pagar(UUID id) {`
    expect(permisosDe([java]).get('pagar')).toEqual(['PAGAR', 'PAGOS_VER', 'AJENA'])
  })
})
