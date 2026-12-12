# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f4-limites.aceptacion.e2e.ts >> F4 · límites de la admisión >> respuesta perdida: B no la reenvía a ciegas, verifica, y el reintento con la MISMA clave no duplica
- Location: e2e/aceptacion/f4-limites.aceptacion.e2e.ts:79:7

# Error details

```
Error: expect(locator).toBeVisible() failed

Locator: getByText('No pudimos confirmar si tu resolución quedó registrada')
Expected: visible
Timeout: 15000ms
Error: element(s) not found

Call log:
  - Expect "toBeVisible" getByText('No pudimos confirmar si tu resolución quedó registrada') with timeout 15000ms
  - waiting for getByText('No pudimos confirmar si tu resolución quedó registrada')

```

```yaml
- complementary:
  - link "AportaYa Backoffice · ir al inicio":
    - /url: /tablero
    - strong: AportaYa
    - text: Backoffice
  - navigation "Secciones del backoffice":
    - list:
      - listitem:
        - link "Operación":
          - /url: /admisiones
        - list "Pantallas de Operación":
          - listitem:
            - text: Grupos y admisiones
            - list "Grupos y admisiones":
              - listitem:
                - link "Admisiones a grupos":
                  - /url: /admisiones
              - listitem:
                - link "Grupos":
                  - /url: /grupos
  - button "Salir"
- banner:
  - navigation "Migas de pan":
    - list:
      - listitem:
        - link "Operación":
          - /url: /admisiones
      - listitem: Solicitud de ingreso
  - combobox "Buscar en el backoffice"
  - button "Avisos del sistema"
  - button "Administración de plataforma"
- main:
  - heading "Solicitud de ingreso a un grupo" [level=1]
  - paragraph: "Resolver, con motivo y a tu nombre, si una persona entra a un grupo. El administrador propone y el algoritmo solo recomienda: la decisión final es de backoffice."
  - link "Volver a las solicitudes":
    - /url: /admisiones
  - region "Evidencia del algoritmo":
    - heading "Evidencia del algoritmo" [level=2]
    - paragraph: "Sin alertas: puntaje sintético del doble."
    - paragraph: "Es una recomendación. No acepta ni rechaza a nadie: lo decide una persona."
  - region "Decisiones registradas":
    - heading "Decisiones registradas" [level=2]
    - group "Descargar historial de la solicitud":
      - button "Descargar CSV"
      - button "Descargar JSON"
      - text: 1 fila
    - list:
      - listitem:
        - heading "Propuesta del administrador" [level=3]
        - text: Aceptar
        - paragraph: Propuesta.
        - paragraph:
          - text: Revisión 1 · Decidió el administrador del grupo ·
          - time: 10/12/2026 01:03 (La Paz)
  - region "Tu resolución":
    - heading "Tu resolución" [level=2]
    - paragraph: Resolvés sobre la propuesta vigente. Podés contradecirla o contradecir al algoritmo, pero tenés que explicar por qué.
    - group:
      - group "Resultado":
        - text: Resultado
        - radio "Aceptar"
        - text: Aceptar
        - radio "Rechazar" [checked]
        - text: Rechazar
    - text: Motivo de la resolución
    - textbox "Motivo de la resolución":
      - /placeholder: ""
      - text: "Se rechaza: no cumple la concentración de riesgo."
    - paragraph: Obligatorio. Queda en el expediente, con tu nombre y sin posibilidad de editarlo después.
    - button "Resolver solicitud"
```

# Test source

```ts
  1   | import { ClienteApi } from './apoyo/api'
  2   | import { test, expect, ingresarBackoffice, irA } from './apoyo/escenario'
  3   | import { capturarEstado } from './apoyo/capturas'
  4   | import { PERMITIDAS_DEL_INGRESO } from './apoyo/observador'
  5   | import { abrirExpediente, llenarResolucion, prepararSolicitud, resolver, unica } from './apoyo/flujo'
  6   | 
  7   | const RESOLUCIONES = /\/grupos\/solicitudes\/[^/]+\/resoluciones$/
  8   | 
  9   | /** F4 · LÍMITES: permisos, separación de funciones, carrera de dos pestañas de B y respuesta perdida con reintento de la misma clave. */
  10  | test.describe('F4 · límites de la admisión', () => {
  11  |   test('un operador sin permiso sobre admisiones no ve la sección ni puede abrirla; el servidor también lo rechaza (403)', async ({ b, mundo, api }) => {
  12  |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Propuesta.' })
  13  |     // Por la UI: entra directo al expediente (como un enlace pegado) y el guardián lo devuelve al tablero.
  14  |     await ingresarBackoffice(b.page, mundo.sinPermiso, `/admisiones/${s.solicitudId}`)
  15  |     await expect(b.page).toHaveURL(/\/tablero$/)
  16  |     await expect(b.page.getByRole('navigation').getByRole('link', { name: /Admisiones|Solicitudes de ingreso/ })).toHaveCount(0)
  17  |     await expect(resolver(b.page)).toHaveCount(0)
  18  |     await capturarEstado(b.page, 'F4', 'b-sin-permiso-vuelve-al-tablero')
  19  |     // Aunque forzara la petición: el servidor decide (el rol oculta, no protege).
  20  |     const forzada = await api.sinPermiso.resolver(s.solicitudId, 'ACEPTAR', 'Sin permiso.', 1, s.propuesta!.id)
  21  |     expect(forzada.estado).toBe(403)
  22  |     expect((await api.sinPermiso.historial(s.solicitudId)).estado, 'tampoco lee el expediente').toBeGreaterThanOrEqual(400)
  23  |     // Sin token: 401, no 403 (son situaciones distintas).
  24  |     const anonimo = await ClienteApi.crear(mundo.sinPermiso)
  25  |     expect((await anonimo.resolver(s.solicitudId, 'ACEPTAR', 'Anónimo.', 1, s.propuesta!.id)).estado).toBe(401)
  26  |     await anonimo.cerrar()
  27  |     expect((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION'), 'nada se resolvió').toEqual([])
  28  |     expect(b.obs.consolaInesperada(PERMITIDAS_DEL_INGRESO), `consola de B: ${b.obs.consola.join(' | ')}`).toEqual([])
  29  |   })
  30  | 
  31  |   test('nadie resuelve su propia postulación ni se la propone: A (postulante) recibe 403 en ambas rutas', async ({ mundo, api }) => {
  32  |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Propuesta.' })
  33  |     expect((await api.a.proponer(s.solicitudId, 'ACEPTAR', 'Me propongo.', 1)).estado).toBe(403)
  34  |     expect((await api.a.resolver(s.solicitudId, 'ACEPTAR', 'Me resuelvo.', 1, s.propuesta!.id)).estado).toBe(403)
  35  |     // El organizador tampoco resuelve: la resolución es de backoffice (otro responsable humano).
  36  |     expect((await api.organizador.resolver(s.solicitudId, 'ACEPTAR', 'Resuelve el organizador.', 1, s.propuesta!.id)).estado).toBe(403)
  37  |     expect((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION')).toEqual([])
  38  |     test.info().annotations.push({
  39  |       type: 'NO-CUBIERTO',
  40  |       description: 'La regla «Nadie puede decidir su propia admisión» (CU68AceptarIngreso.decidir) exige una cuenta con el rol de B Y que sea la postulante; con tokens de un solo rol no es alcanzable por el contrato: queda cubierta solo por la prueba unitaria del servicio.',
  41  |     })
  42  |   })
  43  | 
  44  |   test('doble resolución concurrente: dos pestañas de B con decisiones opuestas dejan UNA sola decisión', async ({ b, mundo, api }) => {
  45  |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Propuesta.' })
  46  |     await ingresarBackoffice(b.page, mundo.operador)
  47  |     await abrirExpediente(b.page, s.solicitudId)
  48  |     // Segunda pestaña del MISMO contexto de B (la sesión vive en memoria: entra por su cuenta).
  49  |     const otra = await b.contexto.newPage()
  50  |     await otra.route('**/*', async (ruta) => {
  51  |       if (ruta.request().resourceType() !== 'document') return ruta.fallback()
  52  |       const r = await ruta.fetch()
  53  |       return ruta.fulfill({ response: r, body: (await r.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  54  |     })
  55  |     await otra.route('**/sesion/refrescar', (r) => r.fulfill({ status: 401, json: {} }))
  56  |     await ingresarBackoffice(otra, mundo.operador, `/admisiones/${s.solicitudId}`)
  57  |     await expect(otra.getByRole('heading', { name: 'Tu resolución' })).toBeVisible()
  58  |     await llenarResolucion(b.page, 'Aceptar', 'Pestaña 1: aceptar.')
  59  |     await llenarResolucion(otra, 'Rechazar', 'Pestaña 2: rechazar.')
  60  |     await capturarEstado(b.page, 'F4', 'b-pestana-1-antes-de-la-carrera', { viewports: ['escritorio'], temas: ['light'] })
  61  | 
  62  |     await Promise.all([resolver(b.page).click(), resolver(otra).click()])
  63  |     const hist = (await api.b.historial(s.solicitudId)).cuerpo
  64  |     const finales = hist.filter((d) => d.fase === 'RESOLUCION')
  65  |     const ganadora = unica(finales, 'una sola resolución pese a las dos pestañas')
  66  |     // La pestaña perdedora lo dice con claridad y no deja la solicitud a medias.
  67  |     const confirmaciones = [b.page, otra].map((p) => p.getByText('Resolución registrada. La solicitud quedó cerrada.'))
  68  |     const cuantas = async () => (await Promise.all(confirmaciones.map((c) => c.isVisible()))).filter(Boolean).length
  69  |     await expect.poll(cuantas, { message: 'exactamente una pestaña confirma' }).toBe(1)
  70  |     const visibles = await Promise.all(confirmaciones.map((c) => c.isVisible()))
  71  |     const perdedora = visibles[0] ? otra : b.page
  72  |     await expect(perdedora.getByText(/Otra persona ya resolvió|La solicitud cambió|ya está resuelta/).first()).toBeVisible()
  73  |     await capturarEstado(perdedora, 'F4', 'b-pestana-perdedora-otra-persona-resolvio')
  74  |     const participaciones = (await api.a.misParticipaciones()).cuerpo.filter((p) => p.grupoId === s.grupoId)
  75  |     expect(participaciones, 'la membresía corresponde a la decisión ganadora y no se duplicó').toHaveLength(ganadora.decision === 'ACEPTAR' ? 1 : 0)
  76  |     await otra.close()
  77  |   })
  78  | 
  79  |   test('respuesta perdida: B no la reenvía a ciegas, verifica, y el reintento con la MISMA clave no duplica', async ({ b, mundo, api }) => {
  80  |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Propuesta.' })
  81  |     await ingresarBackoffice(b.page, mundo.operador)
  82  |     await abrirExpediente(b.page, s.solicitudId)
  83  |     await llenarResolucion(b.page, 'Rechazar', 'Se rechaza: no cumple la concentración de riesgo.')
  84  | 
  85  |     // Falla de red inyectada en el NAVEGADOR (no se simula el servidor): la petición SÍ llega y el servidor la procesa, pero la respuesta se corta.
  86  |     let perdida = true
  87  |     await b.page.route(RESOLUCIONES, async (ruta) => {
  88  |       if (!perdida) return ruta.continue()
  89  |       perdida = false
  90  |       await ruta.fetch() // llega al servidor real y se procesa
  91  |       return ruta.abort('connectionreset')
  92  |     })
  93  |     const desde = b.obs.marca()
  94  |     await resolver(b.page).click()
> 95  |     await expect(b.page.getByText('No pudimos confirmar si tu resolución quedó registrada')).toBeVisible()
      |                                                                                              ^ Error: expect(locator).toBeVisible() failed
  96  |     await expect(b.page.getByLabel(/Motivo de la resolución/)).toHaveValue('Se rechaza: no cumple la concentración de riesgo.')
  97  |     await capturarEstado(b.page, 'F4', 'b-respuesta-perdida-sin-confirmar')
  98  | 
  99  |     // Verificar consulta el historial: la resolución está y NO se reenvía nada.
  100 |     await b.page.getByRole('button', { name: 'Verificar si se registró' }).click()
  101 |     await expect(b.page.getByText('Resolución registrada. La solicitud quedó cerrada.')).toBeVisible()
  102 |     expect(b.obs.peticiones.slice(desde).filter((p) => p.metodo === 'POST' && RESOLUCIONES.test(p.url)), 'un solo envío de resolución').toHaveLength(1)
  103 |     unica((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION'), 'una sola resolución persistida')
  104 | 
  105 |     // Y a nivel de API: reenviar con la misma clave devuelve LA MISMA decisión; con otra, se rechaza.
  106 |     const envio = b.obs.peticiones.find((p) => p.metodo === 'POST' && RESOLUCIONES.test(p.url))
  107 |     const clave = (JSON.parse(envio?.cabeceras ?? '{}') as Record<string, string>)['idempotency-key']
  108 |     expect(clave, 'el navegador mandó Idempotency-Key').toMatch(/^[0-9a-f-]{36}$/)
  109 |     const original = unica((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION'), 'resolución')
  110 |     const igual = await api.b.resolver(s.solicitudId, 'RECHAZAR', 'Se rechaza: no cumple la concentración de riesgo.', 1, s.propuesta!.id, clave)
  111 |     expect(igual.estado).toBe(200)
  112 |     expect(igual.cuerpo.id).toBe(original.id)
  113 |     // La misma clave con OTRO contenido es un error de uso, no se aplica.
  114 |     const otraCosa = await api.b.resolver(s.solicitudId, 'ACEPTAR', 'Distinto contenido.', 1, s.propuesta!.id, clave)
  115 |     expect(otraCosa.estado).toBe(422)
  116 |     expect((await api.a.misParticipaciones()).cuerpo.filter((p) => p.grupoId === s.grupoId)).toEqual([])
  117 |     // Consola: el aborto intencional deja un `net::ERR_*` / «Failed to load resource» esperado SOLO para esa petición.
  118 |     expect(b.obs.consola.filter((c) => !/Failed to load resource|ERR_CONNECTION_RESET|status of 401/.test(c)), `consola: ${b.obs.consola.join(' | ')}`).toEqual([])
  119 |   })
  120 | 
  121 |   test('el envío que nunca llegó: verificar no la encuentra y el reintento reutiliza la MISMA clave', async ({ b, mundo, api }) => {
  122 |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Propuesta.' })
  123 |     await ingresarBackoffice(b.page, mundo.operador)
  124 |     await abrirExpediente(b.page, s.solicitudId)
  125 |     await llenarResolucion(b.page, 'Aceptar', 'Referencias verificadas por el equipo.')
  126 |     let corta = true
  127 |     await b.page.route(RESOLUCIONES, (ruta) => (corta ? ruta.abort('connectionreset') : ruta.continue()))
  128 |     await resolver(b.page).click()
  129 |     await expect(b.page.getByText('No pudimos confirmar si tu resolución quedó registrada')).toBeVisible()
  130 |     await b.page.getByRole('button', { name: 'Verificar si se registró' }).click()
  131 |     await expect(b.page.getByText('La resolución no se registró')).toBeVisible()
  132 |     expect((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION'), 'nada llegó al servidor').toEqual([])
  133 |     await capturarEstado(b.page, 'F4', 'b-envio-no-registrado')
  134 |     corta = false
  135 |     await b.page.getByRole('button', { name: 'Reintentar el envío' }).click()
  136 |     await expect(b.page.getByText('Resolución registrada. La solicitud quedó cerrada.')).toBeVisible()
  137 |     const envios = b.obs.peticiones.filter((p) => p.metodo === 'POST' && RESOLUCIONES.test(p.url))
  138 |     expect(envios).toHaveLength(2)
  139 |     const claves = envios.map((p) => (JSON.parse(p.cabeceras) as Record<string, string>)['idempotency-key'])
  140 |     expect(claves[0], 'el reintento reutiliza la clave de idempotencia').toBe(claves[1])
  141 |     unica((await api.b.historial(s.solicitudId)).cuerpo.filter((d) => d.fase === 'RESOLUCION'), 'una sola resolución')
  142 |     expect((await api.a.misParticipaciones()).cuerpo.filter((p) => p.grupoId === s.grupoId)).toHaveLength(1)
  143 |   })
  144 | 
  145 |   test('estados de la pantalla: cargando, vacío (sin propuesta) y error del servidor', async ({ b, mundo, api }) => {
  146 |     const s = await prepararSolicitud(api, mundo, null) // el administrador todavía no propuso
  147 |     await ingresarBackoffice(b.page, mundo.operador)
  148 |     // Cargando: se retiene la respuesta del historial hasta capturar.
  149 |     let soltar!: () => void
  150 |     const retenida = new Promise<void>((ok) => (soltar = ok))
  151 |     await b.page.route(/\/grupos\/solicitudes\/[^/]+\/decisiones$/, async (ruta) => {
  152 |       await retenida
  153 |       await ruta.continue()
  154 |     })
  155 |     await abrirExpedienteSinEsperar(b.page, s.solicitudId)
  156 |     await expect(b.page.getByRole('status', { name: 'Cargando el expediente de la solicitud' })).toBeVisible()
  157 |     await capturarEstado(b.page, 'F4', 'b-expediente-cargando')
  158 |     soltar()
  159 |     await expect(b.page.getByText('todavía no propuso una decisión').first()).toBeVisible()
  160 |     await capturarEstado(b.page, 'F4', 'b-expediente-vacio-sin-propuesta')
  161 |     // Error: una solicitud que no existe → el servidor contesta 422 y la pantalla lo dice sin volcar el error crudo.
  162 |     await b.page.unroute(/\/grupos\/solicitudes\/[^/]+\/decisiones$/)
  163 |     const inexistente = '00000000-0000-4000-8000-000000000000'
  164 |     await abrirExpediente(b.page, inexistente)
  165 |     await expect(b.page.getByRole('alert')).toBeVisible()
  166 |     await capturarEstado(b.page, 'F4', 'b-expediente-error')
  167 |     expect(b.obs.consolaInesperada([...PERMITIDAS_DEL_INGRESO, { url: /\/decisiones$/, estados: [422], razon: 'la solicitud inexistente se contesta 422 y la pantalla lo muestra' }]), `consola: ${b.obs.consola.join(' | ')}`).toEqual([])
  168 |   })
  169 | })
  170 | 
  171 | async function abrirExpedienteSinEsperar(page: import('@playwright/test').Page, id: string): Promise<void> {
  172 |   await irA(page, `/admisiones/${id}`)
  173 | }
  174 | 
```