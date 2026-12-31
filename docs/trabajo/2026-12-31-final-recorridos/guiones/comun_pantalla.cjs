/** Lo que repiten los recorridos: comprobar, mirar la base desechable, firmar con el segundo factor y capturar. */
const { execFileSync } = require('node:child_process')
const { chromium } = require('playwright')
const { sesion, ir, codigo } = require('./sesion_backoffice.cjs')

let fallas = 0
const ver = (que, ok, dato = '') => {
  fallas += !ok
  console.log(`${ok ? 'OK   ' : 'FALLA'} ${que} ${dato}`)
  return ok
}
const sql = (q) =>
  execFileSync('docker', ['exec', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-tAc', q], { encoding: 'utf8' }).trim()
const plano = async (l) => (await l.innerText()).replace(/\s+/g, ' ').trim()
const captura = (page, nombre) => page.screenshot({ path: `${process.env.CAPTURAS}/${nombre}.png` })

/** Motivo y codigo del autenticador en el dialogo de un acto; espera que el dialogo se cierre. */
async function firmar(page, dialogo, alias, boton, motivo) {
  const porQue = dialogo.getByRole('textbox', { name: /Motivo|Por qué|Justificación/ })
  if (motivo && (await porQue.count())) await porQue.fill(motivo)
  await dialogo.getByRole('textbox', { name: /autentica|segundo factor|verificación/i }).fill(await codigo(alias))
  await dialogo.getByRole('button', { name: boton, exact: true }).click()
}

/** Corre la tarea de un cargo en su propio navegador y sale con 1 si algo no dio. */
async function correr(tareas) {
  const cargos = process.argv.slice(2)
  const navegador = await chromium.launch({ args: ['--disable-features=LocalNetworkAccessChecks'] })
  for (const cargo of cargos) {
    console.log(`--- ${cargo}`)
    const antes = fallas
    let s
    try {
      s = await sesion(navegador, cargo)
      await tareas[cargo](s, cargo)
      const graves = s.malas.filter((m) => m.startsWith('5'))
      ver('sin respuestas 5xx ni errores de consola', !graves.length && !s.consola.length, [...graves, ...s.consola].join(' | ').slice(0, 300))
    } catch (e) {
      ver('la tarea llega al final', false, String(e.message).split('\n')[0])
      if (s) {
        await captura(s.page, `falla-${cargo}`).catch(() => undefined)
        console.log('   pedidos rechazados:', s.malas.slice(-5).join(' | '))
        console.log('   en pantalla:', (await plano(s.page.locator('body')).catch(() => '')).slice(-700))
      }
    }
    console.log(`${fallas === antes ? 'TAREA HECHA' : 'TAREA CON FALLAS'} ${cargo}`)
    await s?.ctx.close()
  }
  await navegador.close()
  process.exit(fallas ? 1 : 0)
}
module.exports = { correr, ver, sql, plano, captura, firmar, ir, codigo, sesion }
