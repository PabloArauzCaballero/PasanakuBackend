# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f5-retiro.aceptacion.e2e.ts >> F5 · retiro con doble aprobación (dos tesoreros) >> quien pidió el retiro no lo aprueba; otra persona lo autoriza una sola vez y la tercera ve que ya no está en revisión
- Location: e2e/aceptacion/f5-retiro.aceptacion.e2e.ts:26:7

# Error details

```
Error: expect(locator).toBeVisible() failed

Locator: getByText('No podés resolver un retiro que pediste vos')
Expected: visible
Timeout: 15000ms
Error: element(s) not found

Call log:
  - Expect "toBeVisible" getByText('No podés resolver un retiro que pediste vos') with timeout 15000ms
  - waiting for getByText('No podés resolver un retiro que pediste vos')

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
          - /url: /operacion/retiros
        - list "Pantallas de Operación":
          - listitem:
            - text: Retiros y recargas
            - list "Retiros y recargas":
              - listitem:
                - link "Retiros en revisión":
                  - /url: /operacion/retiros
  - button "Salir"
- banner:
  - navigation "Migas de pan":
    - list:
      - listitem:
        - link "Operación":
          - /url: /operacion/retiros
      - listitem: Aprobación de retiros
  - button "Sobre esta pantalla"
  - combobox "Buscar en el backoffice"
  - button "Cómo funciona esta pantalla"
  - button "Avisos del sistema"
  - 'button "Cuenta: Tesoreria"': Tesoreria
- main:
  - 'region "Aprobar o rechazar un retiro Un retiro que supera el umbral necesita una segunda persona. Quien lo pidió no lo aprueba: lo resuelve otra persona con permiso, con motivo y a su nombre. Volver a la bandeja de retiros"':
    - heading "Aprobar o rechazar un retiro" [level=1]
    - paragraph: "Un retiro que supera el umbral necesita una segunda persona. Quien lo pidió no lo aprueba: lo resuelve otra persona con permiso, con motivo y a su nombre."
    - button "Volver a la bandeja de retiros"
    - alert:
      - paragraph: No pudimos traer la orden para mostrarte qué estás decidiendo. Probá de nuevo; sin verla, no se decide.
    - button "Volver a buscar la orden"
    - text: Identificador de la orden de retiro
    - textbox "Identificador de la orden de retiro" [disabled]:
      - /placeholder: ""
      - text: a96b55d1-b601-4a82-a915-ad6d0325b6ae
    - paragraph: Tiene la forma 8-4-4-4-12 (por ejemplo, 9f1c2b7e-3a54-4d0e-8a61-5b7d2c9e4f10).
    - group:
      - group "Qué decidís":
        - text: Qué decidís
        - radio "Autorizar el retiro" [checked]
        - text: Autorizar el retiro
        - radio "Rechazar el retiro"
        - text: Rechazar el retiro
    - paragraph: Autorizar manda la orden al proveedor de pagos. No se puede deshacer desde acá.
    - text: Motivo (opcional)
    - textbox "Motivo (opcional)":
      - /placeholder: ""
    - paragraph: "Queda en el expediente de la orden con tu nombre. Al rechazar, explicá por qué: la persona lo va a necesitar."
    - group:
      - text: Código de 6 dígitos de tu aplicación de autenticación
      - textbox "Código de 6 dígitos de tu aplicación de autenticación" [invalid]
      - alert: Escribí el código de 6 dígitos de tu aplicación de autenticación.
    - paragraph: "Tu firma queda atada a esta orden y a su monto: el código sirve una sola vez y solo para esta decisión."
    - button "Registrar mi decisión"
```

# Test source

```ts
  1  | import { test, expect, ingresarBackoffice } from './apoyo/escenario'
  2  | import { ClienteApi } from './apoyo/api'
  3  | import { capturarEstado } from './apoyo/capturas'
  4  | import { BASE_API, MODO } from './apoyo/entorno'
  5  | 
  6  | /**
  7  |  * F5 · RETIRO CON DOBLE APROBACIÓN (CU-11, `aprobarRetiro`, permiso RETIRO_APROBAR, ADR-049). Dos personas de tesorería, cada una en una
  8  |  * sesión independiente del backoffice.
  9  |  *
  10 |  * `VERIFIED_FUNCTIONAL_ONLY` y solo contra el DOBLE con estado: sembrar una orden «EN_REVISION» real exige un retiro por encima del
  11 |  * umbral con MFA y fondos (carril G). La bandeja `GET /billetera/retiros` ya existe (carril A · H2); la decisión se abre por enlace
  12 |  * profundo `operacion/retiros/:ordenId`, con la orden fijada por la ruta (carril B · L1). Lo que SÍ se
  13 |  * prueba acá es la pantalla y su contrato: entrada estricta (sin campos de más), la segregación (quien pidió no aprueba), la carrera
  14 |  * (el segundo recibe 409, nunca un doble efecto) y que el rechazo con motivo queda registrado.
  15 |  */
  16 | test.describe('F5 · retiro con doble aprobación (dos tesoreros)', () => {
  17 |   test.fixme(MODO === 'real', 'BLOQUEADO en modo real: no hay cómo sembrar una orden de retiro en revisión (sin alta de prueba en nucleo-financiero)')
  18 | 
  19 |   async function orden(solicitadaPor: string): Promise<string> {
  20 |     const r = await fetch(`${BASE_API}/__doble/retiro`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ solicitadaPor }) })
  21 |     expect(r.ok, 'el doble siembra una orden en revisión').toBe(true)
  22 |     return ((await r.json()) as { ordenId: string }).ordenId
  23 |   }
  24 |   const instantanea = async () => (await (await fetch(`${BASE_API}/__doble/instantanea`)).json()) as { retiros: { id: string; estado: string; aprobadaPor?: string; motivo?: string }[] }
  25 | 
  26 |   test('quien pidió el retiro no lo aprueba; otra persona lo autoriza una sola vez y la tercera ve que ya no está en revisión', async ({ b, mundo }) => {
  27 |     const t1 = mundo.tesoreria!
  28 |     const t2 = mundo.tesoreria2!
  29 |     const ordenId = await orden(t1.id!)
  30 | 
  31 |     // Quien pidió el retiro (t1) abre la pantalla, ve su alcance y el servidor le dice que no.
  32 |     await ingresarBackoffice(b.page, t1, `/operacion/retiros/${ordenId}`)
  33 |     await expect(b.page.getByRole('heading', { name: 'Aprobar o rechazar un retiro' })).toBeVisible()
  34 |     await expect(b.page.getByLabel(/Identificador de la orden de retiro/), 'la orden la fija la ruta').toHaveValue(ordenId)
  35 |     await expect(b.page.getByLabel(/Identificador de la orden de retiro/)).toBeDisabled()
  36 |     await capturarEstado(b.page, 'F5', 'b-retiro-formulario')
  37 | 
  38 |     const marca = b.obs.marca()
  39 |     await b.page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  40 |     await expect(b.page.getByText('Elegí si autorizás o rechazás')).toBeVisible()
  41 |     expect(b.obs.peticiones.slice(marca).filter((p) => p.metodo === 'POST'), 'el formulario sin decisión no llega al servidor').toEqual([])
  42 |     await capturarEstado(b.page, 'F5', 'b-retiro-errores-por-campo', { viewports: ['movil', 'escritorio'] })
  43 | 
  44 |     await b.page.getByLabel('Autorizar el retiro', { exact: true }).check({ force: true })
  45 |     await b.page.getByRole('button', { name: 'Registrar mi decisión' }).click()
> 46 |     await expect(b.page.getByText('No podés resolver un retiro que pediste vos')).toBeVisible()
     |                                                                                   ^ Error: expect(locator).toBeVisible() failed
  47 |     await expect(b.page.getByLabel(/Identificador de la orden de retiro/)).toHaveValue(ordenId)
  48 |     await capturarEstado(b.page, 'F5', 'b-retiro-autoaprobacion-rechazada')
  49 |     expect((await instantanea()).retiros.find((r) => r.id === ordenId)?.estado, 'la orden sigue en revisión').toBe('EN_REVISION')
  50 | 
  51 |     // La segunda persona (t2), en una sesión nueva, autoriza. Sin motivo: el cuerpo lleva solo `desenlace`.
  52 |     await b.page.reload()
  53 |     await ingresarBackoffice(b.page, t2, `/operacion/retiros/${ordenId}`)
  54 |     await b.page.getByLabel('Autorizar el retiro', { exact: true }).check({ force: true })
  55 |     const desde = b.obs.marca()
  56 |     await b.page.getByRole('button', { name: 'Registrar mi decisión' }).dblclick()
  57 |     await expect(b.page.getByText('la orden quedó autorizada')).toBeVisible()
  58 |     const envios = b.obs.peticiones.slice(desde).filter((p) => p.metodo === 'POST' && p.url.includes('/aprobacion'))
  59 |     expect(envios.length, 'el doble clic produce un solo envío').toBe(1)
  60 |     await capturarEstado(b.page, 'F5', 'b-retiro-autorizado')
  61 |     const final = (await instantanea()).retiros.find((r) => r.id === ordenId)
  62 |     expect(final?.estado).toBe('AUTORIZADA')
  63 |     expect(final?.aprobadaPor, 'aprobó otra persona, no quien lo pidió').not.toBe(t1.id)
  64 | 
  65 |     // La carrera perdida: t1 ya no puede (es quien pidió), pero una tercera persona con permiso ve 409 y NO hay segundo efecto.
  66 |     const otraOrden = await orden(mundo.operador.id!)
  67 |     const c2 = await ClienteApi.crear(t2)
  68 |     await c2.ingresar()
  69 |     expect((await c2.enviar('POST', `billetera/retiros/${otraOrden}/aprobacion`, { desenlace: 'AUTORIZADA' }, crypto.randomUUID())).estado).toBe(200)
  70 |     await c2.cerrar()
  71 |     await b.page.reload()
  72 |     await ingresarBackoffice(b.page, t1, `/operacion/retiros/${otraOrden}`)
  73 |     await b.page.getByLabel('Rechazar el retiro', { exact: true }).check({ force: true })
  74 |     await b.page.getByLabel(/Motivo/).fill('Titular no coincide con la cuenta de destino.')
  75 |     await b.page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  76 |     await expect(b.page.getByText('otra persona la resolvió primero')).toBeVisible()
  77 |     await capturarEstado(b.page, 'F5', 'b-retiro-ya-resuelto')
  78 |     const estados = (await instantanea()).retiros
  79 |     expect(estados.find((r) => r.id === otraOrden)?.estado, 'la decisión perdida no cambió nada').toBe('AUTORIZADA')
  80 |   })
  81 | 
  82 |   test('rechazar con motivo libera la orden y queda registrado; un campo de más no llega al servidor', async ({ b, mundo }) => {
  83 |     const t1 = mundo.tesoreria!
  84 |     const ordenId = await orden(mundo.operador.id!)
  85 |     await ingresarBackoffice(b.page, t1, `/operacion/retiros/${ordenId}`)
  86 |     await b.page.getByLabel('Rechazar el retiro', { exact: true }).check({ force: true })
  87 |     await b.page.getByLabel(/Motivo/).fill('La cuenta de destino está en enfriamiento.')
  88 |     const desde = b.obs.marca()
  89 |     await b.page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  90 |     await expect(b.page.getByText('la orden quedó rechazada')).toBeVisible()
  91 |     const envio = b.obs.peticiones.slice(desde).filter((p) => p.metodo === 'POST' && p.url.includes('/aprobacion'))
  92 |     expect(envio).toHaveLength(1)
  93 |     await capturarEstado(b.page, 'F5', 'b-retiro-rechazado')
  94 |     const registro = (await instantanea()).retiros.find((r) => r.id === ordenId)
  95 |     expect(registro?.estado).toBe('RECHAZADA')
  96 |     expect(registro?.motivo).toBe('La cuenta de destino está en enfriamiento.')
  97 |   })
  98 | })
  99 | 
```