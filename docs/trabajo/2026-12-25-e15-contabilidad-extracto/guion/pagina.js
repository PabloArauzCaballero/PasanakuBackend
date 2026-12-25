const { chromium } = require('playwright'); const fs = require('fs')
const T = process.env.TRABAJO + '/'
;(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 1280, height: 900 } })
  const mal = [], urls = []
  p.on('console', m => m.type() === 'error' && mal.push(m.text().slice(0, 200))); p.on('request', r => urls.push(r.method() + ' ' + r.url()))
  const cod = fs.readFileSync(T + 'codigo17', 'utf8').trim()
  await p.goto('http://127.0.0.1:4401/comprobar-extracto', { waitUntil: 'networkidle' })
  await p.getByRole('textbox').first().fill(cod); await p.getByRole('button', { name: /comprobar/i }).first().click()
  await p.waitForTimeout(1500); await p.screenshot({ path: T + 'pag1.png', fullPage: true })
  console.log('AUTENTICO:', (await p.locator('main').innerText()).replace(cod, '<codigo>').slice(0, 900))
  const f = p.locator('input[type=file]')
  if (await f.count()) {
    await f.setInputFiles(T + 'e17.csv'); await p.waitForTimeout(1000); console.log('ARCHIVO ORIGINAL:', (await p.locator('main').innerText()).split('\n').slice(-14).join(' | ').replace(cod, '<codigo>'))
    fs.writeFileSync(T + 'e17-retocado.csv', fs.readFileSync(T + 'e17.csv', 'utf8').replace('Saldo final;329,50', 'Saldo final;9329,50'))
    await f.setInputFiles(T + 'e17-retocado.csv'); await p.waitForTimeout(1000); console.log('ARCHIVO RETOCADO:', (await p.locator('main').innerText()).split('\n').slice(-14).join(' | ').replace(cod, '<codigo>')); await p.screenshot({ path: T + 'pag2.png', fullPage: true })
  }
  console.log('consola', JSON.stringify(mal)); console.log('codigo en alguna direccion:', urls.some(u => u.includes(cod))); console.log([...new Set(urls.filter(u => u.includes('/api/')))])
  await b.close()
})()
