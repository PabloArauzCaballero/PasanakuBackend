// Alterna, en el MISMO navegador y la misma maquina, capturas con y sin esperar dos cuadros despues de cambiar el tamano.
const { chromium } = require('@playwright/test')
const seg = +process.argv[2] || 190
;(async () => {
  const b = await chromium.launch(); const r = { sin: [0, 0], con: [0, 0] }; const fin = Date.now() + seg * 1000
  for (let i = 0; Date.now() < fin; i++) {
    const modo = i % 2 ? 'con' : 'sin'
    const c = await b.newContext({ viewport: { width: 1280, height: 900 } }); const p = await c.newPage()
    await p.setContent('<style>body{margin:0}div{height:400px;background:linear-gradient(red,blue);box-shadow:0 0 90px #000;filter:blur(1px)}</style>' + '<div>x</div>'.repeat(12))
    await p.setViewportSize({ width: 360, height: 740 }); await p.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
    if (modo === 'con') await p.evaluate(() => new Promise((ok) => requestAnimationFrame(() => requestAnimationFrame(ok))))
    r[modo][0]++
    try { await p.screenshot({ fullPage: true }) } catch (e) { if (!/Unable to capture/.test(e.message)) throw e; r[modo][1]++ }
    await c.close()
  }
  console.log(`MEDIDO sin-espera ${r.sin[1]}/${r.sin[0]} fallas; con-espera ${r.con[1]}/${r.con[0]} fallas`); await b.close()
})()
