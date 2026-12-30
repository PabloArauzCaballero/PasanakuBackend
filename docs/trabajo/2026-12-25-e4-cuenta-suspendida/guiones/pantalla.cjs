// La app web (flutter build web --profile, API=http://localhost:4400/api/v1, PAGOS_DE_PRUEBA=true) servida por
// ../../2026-12-27-cierre-recorridos/guiones/espejo.py, contra los servicios reales, con una cuenta recien suspendida.
//   node pantalla.cjs <datos.json de PARA_PANTALLA> <carpeta de capturas> <salida de levantar.py>
const { chromium } = require('playwright');
const { execFileSync } = require('child_process');
const datos = JSON.parse(require('fs').readFileSync(process.argv[2]));
(async () => {
  const b = await chromium.launch();
  for (const tema of (process.env.TEMAS || 'light').split(',')) {
    const p = await b.newPage({ viewport: { width: 390, height: 844 }, locale: 'es-BO', colorScheme: tema });
    const fallas = [];
    p.on('console', (m) => m.type() === 'error' && fallas.push(m.text().slice(0, 160)));
    p.on('response', (r) => r.url().includes('/api/') && r.status() >= 400 && fallas.push(r.status() + ' ' + new URL(r.url()).pathname));
    const ver = async (n) => {
      await p.waitForTimeout(3000);
      console.log(`--- ${n}-${tema}`);
      console.log(await p.locator('body').ariaSnapshot());
      await p.screenshot({ path: `${process.argv[3]}/${n}-${tema}.png` });
    };
    const tocar = async (nombre) => { await p.getByRole('button', { name: nombre }).first().click(); await p.waitForTimeout(2500); };
    const escribir = async (nombre, texto) => {
      await p.getByRole('textbox', { name: nombre }).click();
      await p.waitForTimeout(800);
      await p.keyboard.type(texto, { delay: 30 });
    };
    await p.goto('http://localhost:4400/', { waitUntil: 'networkidle', timeout: 60000 });
    await p.locator('flt-semantics-placeholder').evaluate((e) => e.click());
    await tocar('Ya tengo cuenta');
    await escribir('Celular', datos.tel.replace('+591', ''));
    await escribir('Contraseña', datos.clave);
    await tocar('Ingresar');
    await ver('1-suspendida');
    if (process.env.PASOS !== 'mirar') {
      for (const paso of (process.env.PASOS || '').split(';').filter(Boolean)) {
        const [que, arg, texto] = paso.split('|');
        if (que === 'tocar') await tocar(arg);
        if (que === 'escribir') await escribir(arg, texto);
        if (que === 'ver') await ver(arg);
        if (que === 'rueda') { await p.mouse.move(195, 500); await p.mouse.wheel(0, Number(arg)); await p.waitForTimeout(1000); }
        if (que === 'levantar') console.log(execFileSync('python3', [`${__dirname}/levantar.py`, process.argv[2], process.argv[4]], { encoding: 'utf8' }).split('\n').filter((l) => l.startsWith('decision')).join(''));
      }
    }
    console.log('errores de consola o de API:', JSON.stringify(fallas));
    await p.close();
  }
  await b.close();
})();
