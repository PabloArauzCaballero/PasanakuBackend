/** Cada cargo entra desde la pantalla y abre cada opcion de SU menu contra los servicios reales. */
const fs = require('node:fs')
const { chromium } = require('playwright')
const { OPS, sesion, ir } = require('./sesion_backoffice.cjs')

async function enlaces(page) {
  for (let i = 0; i < 4; i++) {
    for (const b of await page.locator('aside button[aria-expanded="false"]').all()) await b.click().catch(() => undefined)
  }
  return [...new Set(await page.locator('aside a[href^="/"]').evaluateAll((as) => as.map((a) => a.getAttribute('href'))))]
}

;(async () => {
  const navegador = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  const soloEstos = process.argv.slice(3)
  const cargos = soloEstos.length ? soloEstos : Object.keys(OPS).filter((a) => !a.includes('#'))
  const salida = []
  for (const alias of cargos) {
    let s
    try {
      s = await sesion(navegador, alias)
    } catch (e) {
      salida.push({ cargo: alias, ingreso: false, motivo: String(e.message).split('\n')[0] })
      console.log(`FALLA ${alias}: no entra`)
      continue
    }
    const { ctx, page, malas, consola } = s
    const fila = { cargo: alias, ingreso: true, pantallas: [] }
    for (const ruta of await enlaces(page)) {
      const desde = malas.length
      const errores = consola.length
      await ir(page, ruta).catch(() => undefined)
      await page.locator('ap-esqueleto').first().waitFor({ state: 'detached', timeout: 10000 }).catch(() => undefined)
      const h1 = await page.locator('h1').first().innerText().catch(() => '')
      const avisos = await page.locator('main [role="alert"]').allInnerTexts().catch(() => [])
      fila.pantallas.push({ ruta, quedo: new URL(page.url()).pathname, h1, avisos: avisos.map((t) => t.slice(0, 160)), respuestas: malas.slice(desde), consola: consola.slice(errores) })
    }
    salida.push(fila)
    const conProblema = fila.pantallas.filter((p) => p.respuestas.length || p.avisos.length || p.consola.length || p.quedo !== p.ruta.split('?')[0])
    console.log(`${conProblema.length ? 'MIRAR' : 'OK   '} ${alias}: ${fila.pantallas.length} pantallas, ${conProblema.length} con algo`)
    await ctx.close()
    fs.writeFileSync(process.argv[2], JSON.stringify(salida))
  }
  fs.writeFileSync(process.argv[2], JSON.stringify(salida))
  await navegador.close()
})()
