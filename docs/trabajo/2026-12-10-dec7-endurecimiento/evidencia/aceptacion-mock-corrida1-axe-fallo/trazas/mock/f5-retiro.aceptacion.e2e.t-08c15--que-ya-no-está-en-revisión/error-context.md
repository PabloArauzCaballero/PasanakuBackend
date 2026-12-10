# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f5-retiro.aceptacion.e2e.ts >> F5 · retiro con doble aprobación (dos tesoreros) >> quien pidió el retiro no lo aprueba; otra persona lo autoriza una sola vez y la tercera ve que ya no está en revisión
- Location: e2e/aceptacion/f5-retiro.aceptacion.e2e.ts:26:7

# Error details

```
Error: axe en F5/b-retiro-formulario

expect(received).toEqual(expected) // deep equality

- Expected  - 1
+ Received  + 4

- Array []
+ Array [
+   "button-name",
+   "button-name",
+ ]
```

# Page snapshot

```yaml
- generic [ref=e4]:
  - complementary [ref=e5]:
    - link "AportaYa Backoffice · ir al inicio" [ref=e6] [cursor=pointer]:
      - /url: /tablero
      - generic [ref=e15]:
        - strong [ref=e16]: AportaYa
        - generic [ref=e17]: Backoffice
    - navigation "Secciones del backoffice" [ref=e18]:
      - list [ref=e20]:
        - listitem [ref=e21]:
          - link "Operación" [ref=e22] [cursor=pointer]:
            - /url: /operacion/retiros
          - list "Pantallas de Operación" [ref=e27]:
            - listitem [ref=e28]:
              - generic "Retiros y recargas" [ref=e29]
              - list "Retiros y recargas" [ref=e34]:
                - listitem [ref=e35]:
                  - link "Retiros en revisión" [ref=e36] [cursor=pointer]:
                    - /url: /operacion/retiros
    - button "Salir" [ref=e41] [cursor=pointer]
  - banner [ref=e45]:
    - generic [ref=e46]:
      - navigation "Migas de pan" [ref=e47]:
        - list [ref=e48]:
          - listitem [ref=e49]:
            - link "Operación" [ref=e50] [cursor=pointer]:
              - /url: /operacion/retiros
          - listitem [ref=e54]:
            - generic [ref=e55]: Aprobación de retiros
      - button "Sobre esta pantalla" [ref=e57] [cursor=pointer]
    - generic [ref=e62]:
      - combobox "Buscar en el backoffice" [ref=e66]
      - generic [aria-hidden] [ref=e67]: ⌘K
    - button "Cómo funciona esta pantalla" [ref=e70] [cursor=pointer]
    - button "Avisos del sistema" [ref=e76] [cursor=pointer]
    - button "Tesoreria" [ref=e81] [cursor=pointer]:
      - generic [aria-hidden] [ref=e82]: T
  - main [ref=e87]:
    - region [ref=e89]:
      - generic [ref=e91]:
        - generic [ref=e93]:
          - heading "Aprobar o rechazar un retiro" [level=1] [ref=e94]
          - paragraph [ref=e95]: "Un retiro que supera el umbral necesita una segunda persona. Quien lo pidió no lo aprueba: lo resuelve otra persona con permiso, con motivo y a su nombre."
        - button "Volver a la bandeja de retiros" [ref=e98] [cursor=pointer]
      - generic [ref=e103]:
        - generic [ref=e104]:
          - alert [ref=e105]:
            - paragraph [ref=e110]: No pudimos traer la orden para mostrarte qué estás decidiendo. Probá de nuevo; sin verla, no se decide.
          - button "Volver a buscar la orden" [ref=e112] [cursor=pointer]
        - generic [ref=e115]:
          - generic [ref=e116]:
            - generic [ref=e117]: Identificador de la orden de retiro
            - textbox "Identificador de la orden de retiro" [disabled] [ref=e120]:
              - /placeholder: ""
              - text: 87a7657a-bd42-4601-a730-3a8b3ff74137
            - paragraph [ref=e121]: Tiene la forma 8-4-4-4-12 (por ejemplo, 9f1c2b7e-3a54-4d0e-8a61-5b7d2c9e4f10).
          - group [ref=e122]:
            - group "Qué decidís" [ref=e124]:
              - generic [ref=e126] [cursor=pointer]:
                - radio "Autorizar el retiro" [ref=e127]
                - generic [ref=e129]: Autorizar el retiro
              - generic [ref=e130] [cursor=pointer]:
                - radio "Rechazar el retiro" [ref=e131]
                - generic [ref=e133]: Rechazar el retiro
          - generic [ref=e134]:
            - generic [ref=e135]: Motivo (opcional)
            - textbox "Motivo (opcional)" [ref=e138]:
              - /placeholder: ""
            - paragraph [ref=e139]: "Queda en el expediente de la orden con tu nombre. Al rechazar, explicá por qué: la persona lo va a necesitar."
          - generic [ref=e140]:
            - generic [aria-hidden] [ref=e141]: Confirmá con tu segundo factor
            - group [ref=e142]:
              - generic [ref=e143]:
                - generic [ref=e144]: Código de 6 dígitos de tu aplicación de autenticación
                - textbox "Código de 6 dígitos de tu aplicación de autenticación" [ref=e152]
            - paragraph [ref=e153]: "Tu firma queda atada a esta orden y a su monto: el código sirve una sola vez y solo para esta decisión."
          - button "Registrar mi decisión" [ref=e156] [cursor=pointer]
```

# Test source

```ts
  1  | import { expect, type Page } from '@playwright/test'
  2  | import { appendFileSync, mkdirSync, readFileSync } from 'node:fs'
  3  | import path from 'node:path'
  4  | import { CAPTURAS, EVIDENCIA, MODO, TEMAS, VIEWPORTS, type Tema, type Viewport } from './entorno'
  5  | 
  6  | /**
  7  |  * Capturas por viewport (móvil/tablet/escritorio) y tema (claro/oscuro) de UN estado, con:
  8  |  *  - desborde horizontal medido (hace fallar la prueba: es un defecto visible);
  9  |  *  - axe-core completo (WCAG 2.0/2.1/2.2 A y AA + mejores prácticas) registrado en `axe-<modo>.jsonl`. Las violaciones NO hacen fallar la
  10 |  *    prueba funcional (son defectos de `src/` que se reportan al agente de frontend); `AXE_ESTRICTO=1` las convierte en fallo.
  11 |  */
  12 | const AXE = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8')
  13 | mkdirSync(CAPTURAS, { recursive: true })
  14 | const INFORME_AXE = path.join(EVIDENCIA, `axe-${MODO}.jsonl`)
  15 | const INDICE = path.join(EVIDENCIA, `capturas-${MODO}.jsonl`)
  16 | 
  17 | type Nodo = { destino: string; resumen: string; html: string }
  18 | export type Violacion = { regla: string; impacto: string | null; ayuda: string; nodos: Nodo[] }
  19 | 
  20 | export async function auditarAxe(page: Page): Promise<Violacion[]> {
  21 |   await page.evaluate(AXE)
  22 |   return page.evaluate(async () => {
  23 |     // eslint-disable-next-line @typescript-eslint/no-explicit-any
  24 |     const r = await (window as any).axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] } })
  25 |     // eslint-disable-next-line @typescript-eslint/no-explicit-any
  26 |     return r.violations.map((v: any) => ({
  27 |       regla: v.id,
  28 |       impacto: v.impact,
  29 |       ayuda: v.help,
  30 |       // eslint-disable-next-line @typescript-eslint/no-explicit-any
  31 |       nodos: v.nodes.slice(0, 4).map((n: any) => ({ destino: String(n.target), resumen: String(n.failureSummary ?? '').split('\n').slice(0, 3).join(' | '), html: String(n.html).slice(0, 140) })),
  32 |     }))
  33 |   })
  34 | }
  35 | 
  36 | /** Una captura por viewport y tema del estado `nombre` del flujo `flujo`. Devuelve las violaciones de axe halladas. */
  37 | export async function capturarEstado(page: Page, flujo: string, nombre: string, opciones: { viewports?: Viewport[]; temas?: readonly Tema[]; ruta?: string } = {}): Promise<Violacion[]> {
  38 |   const todas: Violacion[] = []
  39 |   for (const vp of opciones.viewports ?? (Object.keys(VIEWPORTS) as Viewport[])) {
  40 |     for (const tema of opciones.temas ?? TEMAS) {
  41 |       await page.setViewportSize(VIEWPORTS[vp])
  42 |       await page.emulateMedia({ colorScheme: tema })
  43 |       await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
  44 |       await page.addStyleTag({ content: '*,*::before,*::after{transition:none !important;animation:none !important}' })
  45 |       await page.evaluate(() => document.fonts.ready)
  46 |       const archivo = `${flujo}-${nombre}-${vp}-${tema}.png`
  47 |       await page.screenshot({ path: path.join(CAPTURAS, archivo), fullPage: true })
  48 |       const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  49 |       const violaciones = await auditarAxe(page)
  50 |       appendFileSync(INDICE, JSON.stringify({ archivo, url: page.url().replace(/#.*$/, ''), desborde, axe: violaciones.length }) + '\n')
  51 |       if (violaciones.length > 0) appendFileSync(INFORME_AXE, JSON.stringify({ archivo, violaciones }) + '\n')
  52 |       todas.push(...violaciones)
  53 |       expect(desborde, `${flujo}/${nombre} ${vp} ${tema}: la página no desplaza en horizontal`).toBeLessThanOrEqual(0)
  54 |     }
  55 |   }
> 56 |   if (process.env['AXE_ESTRICTO']) expect(todas.map((v) => v.regla), `axe en ${flujo}/${nombre}`).toEqual([])
     |                                                                                                   ^ Error: axe en F5/b-retiro-formulario
  57 |   return todas
  58 | }
  59 | 
```