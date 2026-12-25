// E15 · la pagina publica, en un navegador real, con lo que dejo recorrido_extracto.py.
//   node pagina_publica.js <tmp> <https://sitio>/comprobar-extracto        RC 1 si algo no da lo esperado
const { chromium } = require('playwright')
const fs = require('fs')
const [tmp, pagina] = process.argv.slice(2)
;(async () => {
  const codigo = fs.readFileSync(`${tmp}/codigo.txt`, 'utf8').trim()
  const original = fs.readFileSync(`${tmp}/extracto.csv`, 'utf8')
  const retocado = original.replace(/Saldo final;/, 'Saldo final;9')
  fs.writeFileSync(`${tmp}/extracto-retocado.csv`, retocado)
  const navegador = await chromium.launch()
  const p = await navegador.newPage()
  const consola = [], direcciones = []
  p.on('console', (m) => m.type() === 'error' && consola.push(m.text().slice(0, 200)))
  p.on('request', (r) => direcciones.push(r.url()))
  let mal = 0
  const ver = async (que, texto) => {
    const esta = await p.getByText(texto).first().waitFor({ timeout: 15000 }).then(() => true, () => false)
    console.log(`${esta ? 'PASS' : 'FAIL'} ${que}`)
    if (!esta) mal++
  }
  await p.goto(pagina)
  await p.getByRole('textbox').first().fill(codigo)
  await p.getByRole('button', { name: /comprobar/i }).first().click()
  await ver('el codigo es de un extracto nuestro', 'Este código es de un extracto emitido por AportaYa')
  await p.locator('input[type=file]').setInputFiles(`${tmp}/extracto.csv`)
  await ver('el archivo original se reconoce', 'El archivo es el original')
  await p.locator('input[type=file]').setInputFiles(`${tmp}/extracto-retocado.csv`)
  await ver('uno con el saldo cambiado se rechaza', 'Este archivo no es el que emitimos')
  const filtro = direcciones.some((u) => u.includes(codigo))
  console.log(`${filtro ? 'FAIL' : 'PASS'} el codigo no viaja en ninguna direccion`)
  console.log(`${consola.length ? 'FAIL' : 'PASS'} consola sin errores ${consola.join(' | ')}`)
  await navegador.close()
  process.exit(mal || filtro || consola.length ? 1 : 0)
})()
