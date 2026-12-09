import { chromium } from '/home/user/PasanakuBackend/node_modules/@playwright/test/index.mjs'
const N = Number(process.argv[2] ?? 100)
const VPS = [[360,740],[820,1180],[1280,800]]
let fallos = 0, total = 0
const b = await chromium.launch()
for (let i = 0; i < N; i++) {
  const ctx = await b.newContext({ viewport: { width: 1280, height: 720 } })
  const page = await ctx.newPage()
  await page.goto('http://127.0.0.1:4173/invitacion/g/i')
  for (const [w,h] of VPS) for (const tema of ['light','dark']) {
    await page.setViewportSize({ width: w, height: h })
    await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
    total++
    try { await page.screenshot({ fullPage: true }) } catch (e) { fallos++; console.log('FALLO', i, w, tema, String(e.message).split('\n')[0]) }
  }
  await ctx.close()
}
await b.close()
console.log(`capturas=${total} fallos=${fallos}`)
