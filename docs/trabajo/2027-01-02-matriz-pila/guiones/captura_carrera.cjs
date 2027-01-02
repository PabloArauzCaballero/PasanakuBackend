// Experimento acotado de H6.S1.M10. Hipótesis: la captura falla si se pide antes de que exista un cuadro del tamaño
// nuevo. Si es así, frenar el renderizador (CPU x20) tiene que multiplicar las fallas sin esperar (D) y no con dos
// cuadros de espera (E). Cantidad fija de capturas; sin reintentos que cuenten como éxito.
const { chromium } = require('@playwright/test')
const VUELTAS = 250
const ruta = '/invitacion/11111111-1111-4111-8111-111111111111/22222222-2222-4222-8222-222222222222#t=' + 'c3'.repeat(32)
const dosCuadros = () => new Promise((listo) => requestAnimationFrame(() => requestAnimationFrame(() => listo())))

;(async () => {
  const navegador = await chromium.launch()
  const r = { D: [0, 0], E: [0, 0] } // capturas, fallas
  for (let i = 0; i < VUELTAS * 2; i++) {
    const modo = i % 2 ? 'E' : 'D'
    const contexto = await navegador.newContext({ baseURL: 'http://127.0.0.1:4173', viewport: { width: 1280, height: 900 } })
    const pagina = await contexto.newPage()
    await pagina.goto(ruta)
    await pagina.getByRole('status').filter({ hasText: 'Tu invitación está lista' }).waitFor()
    const cdp = await contexto.newCDPSession(pagina)
    await cdp.send('Emulation.setCPUThrottlingRate', { rate: 20 })
    await pagina.setViewportSize({ width: 360, height: 740 })
    await pagina.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
    if (modo === 'E') await pagina.evaluate(dosCuadros)
    r[modo][0]++
    try {
      await pagina.screenshot({ type: 'png', fullPage: true })
    } catch (error) {
      if (!/Unable to capture screenshot/.test(error.message)) throw error
      r[modo][1]++
    }
    await contexto.close()
  }
  console.log(`MEDIDO chromium=${navegador.version()} CPUx20 ${JSON.stringify(r)}`)
  await navegador.close()
})()
