# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f2-aceptar.aceptacion.e2e.ts >> F2 · aceptar una solicitud (dos usuarios) >> B aprueba con motivo, el estado persiste tras recargar y A ve su participación una sola vez
- Location: e2e/aceptacion/f2-aceptar.aceptacion.e2e.ts:20:7

# Error details

```
Error: expect(locator).toBeVisible() failed

Locator: getByText('Escribí el motivo')
Expected: visible
Timeout: 15000ms
Error: element(s) not found

Call log:
  - Expect "toBeVisible" getByText('Escribí el motivo') with timeout 15000ms
  - waiting for getByText('Escribí el motivo')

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
  - 'button "Cuenta: Administración de plataforma"': Administración de plataforma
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
        - paragraph: Referencias verificadas por el administrador.
        - paragraph:
          - text: Revisión 1 · Decidió el administrador del grupo ·
          - time: 10/12/2026 01:07 (La Paz)
  - region "Tu resolución":
    - heading "Tu resolución" [level=2]
    - paragraph: Resolvés sobre la propuesta vigente. Podés contradecirla o contradecir al algoritmo, pero tenés que explicar por qué.
    - group:
      - group "Resultado":
        - text: Resultado
        - radio "Aceptar"
        - text: Aceptar
        - radio "Rechazar"
        - text: Rechazar
    - text: Motivo de la resolución
    - textbox "Motivo de la resolución":
      - /placeholder: ""
    - paragraph: Obligatorio. Queda en el expediente, con tu nombre y sin posibilidad de editarlo después.
    - button "Resolver solicitud"
```

# Test source

```ts
  1   | import { test, expect, ingresarBackoffice } from './apoyo/escenario'
  2   | import { ClienteApi } from './apoyo/api'
  3   | import { capturarEstado } from './apoyo/capturas'
  4   | import { PERMITIDAS_DEL_INGRESO } from './apoyo/observador'
  5   | import { abrirExpediente, llenarResolucion, prepararSolicitud, resolver, unica } from './apoyo/flujo'
  6   | 
  7   | /**
  8   |  * F2 · ACEPTAR. B (operador de backoffice, en SU navegador) abre la solicitud de A, la ve con la propuesta del administrador y la aprueba con motivo;
  9   |  * A (con SU sesión, independiente) ve el estado actualizado tras «recargar» (sesión nueva) y la membresía existe UNA sola vez aunque B haga doble
  10  |  * clic o reintente.
  11  |  *
  12  |  * Diferencias con lo que pedía el encargo, verificadas en el código y no supuestas:
  13  |  *  - No hay «bandeja» de admisiones en el backoffice: `entrada-de-admision.ts` dice «Todavía no hay un listado de solicitudes pendientes: cada una
  14  |  *    se abre por su identificador». B abre la solicitud por su identificador.
  15  |  *  - Aceptar no activa la membresía: crea un participante «pendiente de firma del reglamento» (textos.ts `reservaCupos`). Lo que se verifica es que
  16  |  *    existe UNA participación y su estado real, no que sea ACTIVA.
  17  |  *  - apps/web no tiene pantallas de participante: «A ve el estado» se verifica por la API de A (`GET /grupos/participaciones`), igual que la app móvil.
  18  |  */
  19  | test.describe('F2 · aceptar una solicitud (dos usuarios)', () => {
  20  |   test('B aprueba con motivo, el estado persiste tras recargar y A ve su participación una sola vez', async ({ b, mundo, api }) => {
  21  |     const s = await prepararSolicitud(api, mundo, { decision: 'ACEPTAR', motivo: 'Referencias verificadas por el administrador.' })
  22  |     expect((await api.a.misParticipaciones()).cuerpo, 'antes de resolver, A todavía no es participante').toEqual([])
  23  | 
  24  |     // B: ingreso (teléfono + contraseña + segundo factor) y expediente.
  25  |     await ingresarBackoffice(b.page, mundo.operador)
  26  |     await expect(b.page.getByRole('navigation').getByRole('link', { name: /Solicitudes de ingreso|Admisiones/ }).first()).toBeVisible()
  27  |     await irAEntrada(b.page)
  28  |     await capturarEstado(b.page, 'F2', 'b-entrada-de-admision')
  29  |     await abrirExpediente(b.page, s.solicitudId)
  30  |     await expect(b.page.getByRole('heading', { name: 'Solicitud de ingreso a un grupo' })).toBeVisible()
  31  |     await expect(b.page.getByText('Propuesta del administrador')).toBeVisible()
  32  |     await expect(b.page.getByRole('heading', { name: 'Tu resolución' })).toBeVisible()
  33  |     await capturarEstado(b.page, 'F2', 'b-expediente-con-propuesta')
  34  | 
  35  |     // Error por campo: sin resultado ni motivo no se manda nada.
  36  |     const marca = b.obs.marca()
  37  |     await resolver(b.page).click()
> 38  |     await expect(b.page.getByText('Escribí el motivo')).toBeVisible()
      |                                                         ^ Error: expect(locator).toBeVisible() failed
  39  |     await expect(b.page.getByText('Elegí si aceptás o rechazás')).toBeVisible()
  40  |     expect(b.obs.peticiones.slice(marca).filter((p) => p.metodo === 'POST'), 'el formulario vacío no llega al servidor').toEqual([])
  41  |     await capturarEstado(b.page, 'F2', 'b-resolver-errores-por-campo', { viewports: ['movil', 'escritorio'] })
  42  | 
  43  |     // Aprobar con motivo, con DOBLE CLIC: una sola petición de resolución.
  44  |     await llenarResolucion(b.page, 'Aceptar', 'Evidencia suficiente; hay cupos y el perfil es compatible.')
  45  |     const desde = b.obs.marca()
  46  |     await resolver(b.page).dblclick()
  47  |     await expect(b.page.getByText('Resolución registrada. La solicitud quedó cerrada.')).toBeVisible()
  48  |     const envios = b.obs.peticiones.slice(desde).filter((p) => p.metodo === 'POST' && p.url.includes('/resoluciones'))
  49  |     expect(envios.length, 'el doble clic produce un solo envío').toBe(1)
  50  |     await expect(resolver(b.page)).toHaveCount(0)
  51  |     await capturarEstado(b.page, 'F2', 'b-resolucion-confirmada')
  52  | 
  53  |     // Estado REAL persistido (no el de la pantalla): una sola resolución, con motivo y a nombre de B.
  54  |     const hist = (await api.b.historial(s.solicitudId)).cuerpo
  55  |     const resolucion = unica(hist.filter((d) => d.fase === 'RESOLUCION'), 'una sola resolución en el historial')
  56  |     expect(resolucion.decision).toBe('ACEPTAR')
  57  |     expect(resolucion.motivo).toBe('Evidencia suficiente; hay cupos y el perfil es compatible.')
  58  |     expect(resolucion.propuestaId).toBe(s.propuesta?.id)
  59  |     expect(resolucion.actorId).not.toBe(s.propuesta?.actorId)
  60  | 
  61  |     // «Recargar»: la sesión de B vive solo en memoria, así que recargar la pantalla exige volver a entrar; lo resuelto sigue resuelto.
  62  |     await b.page.reload()
  63  |     await expect(b.page).toHaveURL(/\/ingreso(\?|$)/)
  64  |     await ingresarBackoffice(b.page, mundo.operador, `/admisiones/${s.solicitudId}`)
  65  |     await expect(b.page.getByRole('heading', { name: 'Resolución de backoffice', level: 3 })).toBeVisible()
  66  |     await expect(b.page.getByText('La solicitud ya está resuelta')).toBeVisible()
  67  |     await expect(resolver(b.page)).toHaveCount(0)
  68  |     await capturarEstado(b.page, 'F2', 'b-expediente-ya-resuelto')
  69  | 
  70  |     // A, con sesión nueva (equivale a cerrar y reabrir la app): ve UNA participación en ese grupo.
  71  |     const aNueva = await ClienteApi.crear(mundo.participante)
  72  |     await aNueva.ingresar()
  73  |     const mias = (await aNueva.misParticipaciones()).cuerpo.filter((p) => p.grupoId === s.grupoId)
  74  |     const participacion = unica(mias, 'A tiene una sola participación en el grupo')
  75  |     expect(participacion.participanteId).toBe(resolucion.participanteId)
  76  |     test.info().annotations.push({ type: 'ESTADO-REAL', description: `participación de A tras aceptar: ${participacion.estado}` })
  77  |     await aNueva.cerrar()
  78  | 
  79  |     // Reintento de B con la MISMA clave: misma decisión, no una segunda membresía. Con OTRA clave: rechazo claro.
  80  |     const claveOriginal = (await porClave(b.obs, s.solicitudId)) ?? undefined
  81  |     if (claveOriginal) {
  82  |       const reintento = await api.b.resolver(s.solicitudId, 'ACEPTAR', 'Evidencia suficiente; hay cupos y el perfil es compatible.', 1, s.propuesta!.id, claveOriginal)
  83  |       expect(reintento.estado, 'mismo envío con la misma clave: se reconoce').toBe(200)
  84  |       expect(reintento.cuerpo.id).toBe(resolucion.id)
  85  |     }
  86  |     const otraClave = await api.b.resolver(s.solicitudId, 'ACEPTAR', 'Otro intento.', 1, s.propuesta!.id)
  87  |     expect(otraClave.estado).toBe(422)
  88  |     expect(otraClave.cuerpo.mensaje).toMatch(/ya fue resuelta|cambió/)
  89  |     expect((await api.a.misParticipaciones()).cuerpo.filter((p) => p.grupoId === s.grupoId), 'sigue habiendo una sola participación').toHaveLength(1)
  90  | 
  91  |     // Consola y red de B: solo el 401 del refresco de sesión que `prepararArranque` responde a propósito (no hay cookie), y el 422 del reintento
  92  |     // NO pasa por el navegador (se hizo por API).
  93  |     expect(b.obs.consolaInesperada(PERMITIDAS_DEL_INGRESO), `consola de B: ${b.obs.consola.join(' | ')}`).toEqual([])
  94  |     expect(b.obs.inesperadas(PERMITIDAS_DEL_INGRESO)).toEqual([])
  95  |   })
  96  | })
  97  | 
  98  | async function irAEntrada(page: import('@playwright/test').Page): Promise<void> {
  99  |   await page.getByRole('link', { name: /Solicitudes de ingreso/ }).first().click()
  100 |   await expect(page.getByRole('heading', { name: 'Abrir una solicitud' })).toBeVisible()
  101 | }
  102 | 
  103 | /** La clave de idempotencia con la que el navegador de B mandó la resolución de esta solicitud. */
  104 | async function porClave(obs: import('./apoyo/observador').Observador, solicitudId: string): Promise<string | null> {
  105 |   const p = obs.peticiones.find((x) => x.metodo === 'POST' && x.url.includes(`/grupos/solicitudes/${solicitudId}/resoluciones`))
  106 |   if (!p) return null
  107 |   return (JSON.parse(p.cabeceras) as Record<string, string>)['idempotency-key'] ?? null
  108 | }
  109 | 
```