// Página de invitación real: misma secuencia que la prueba, en tres variantes alternadas en el mismo navegador.
// A: cambia el tamaño y captura. B: igual, esperando dos cuadros. C: nace ya con el tamaño chico y no lo cambia.
// Las variantes a medir se pasan como segundo argumento (por defecto, las tres).
const { chromium } = require('@playwright/test')
const segundos = Number(process.argv[2] || 600)
const variantes = process.argv[3] || 'ABC'
const ruta = '/invitacion/11111111-1111-4111-8111-111111111111/22222222-2222-4222-8222-222222222222#t=' + 'c3'.repeat(32)
const chico = { width: 360, height: 740 }
const dosCuadros = () => new Promise((listo) => requestAnimationFrame(() => requestAnimationFrame(() => listo())))

;(async () => {
  const navegador = await chromium.launch()
  // capturas, fallas y, de las fallas, las que salen: al pedirlas enseguida, tras dos cuadros, solo la ventana
  const r = Object.fromEntries([...variantes].map((v) => [v, [0, 0, 0, 0, 0]]))
  const fin = Date.now() + segundos * 1000
  for (let i = 0; Date.now() < fin; i++) {
    const modo = variantes[i % variantes.length]
    const contexto = await navegador.newContext({
      baseURL: 'http://127.0.0.1:4173',
      colorScheme: 'light',
      viewport: modo === 'C' ? chico : { width: 1280, height: 900 },
    })
    const pagina = await contexto.newPage()
    await pagina.goto(ruta)
    await pagina.getByRole('status').filter({ hasText: 'Tu invitación está lista' }).waitFor()
    if (modo !== 'C') await pagina.setViewportSize(chico)
    await pagina.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
    if (modo === 'B') await pagina.evaluate(dosCuadros)
    r[modo][0]++
    try {
      await pagina.screenshot({ type: 'png', fullPage: true })
    } catch (error) {
      if (!/Unable to capture screenshot/.test(error.message)) throw error
      r[modo][1]++
      // Solo para el diagnóstico: ¿la misma página se puede capturar después, y cómo?
      const sale = (opciones) => pagina.screenshot(opciones).then(() => 1, () => 0)
      r[modo][2] += await sale({ fullPage: true })
      await pagina.evaluate(dosCuadros)
      r[modo][3] += await sale({ fullPage: true })
      r[modo][4] += await sale({})
    }
    await contexto.close()
  }
  console.log(`MEDIDO chromium=${navegador.version()} ${JSON.stringify(r)}`)
  await navegador.close()
})()
