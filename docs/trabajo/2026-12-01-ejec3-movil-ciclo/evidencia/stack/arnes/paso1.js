// Paso 1 por la UI real: alta (fase 1..4) + ingreso. Escribe red en $LOG y capturas en $CAP.
const { abrir, semantica, escribir } = require('./arnes');
const fs = require('fs'); const { execSync } = require('child_process');
const CAP = process.env.CAP, LOG = process.env.LOG, HASTA = +(process.env.HASTA || 99);
const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const snap = async (p, n) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso1-${n}-390-light.png` }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
(async () => {
  const { b, p, consola } = await abrir({ log: LOG });
  try {
    await p.goto('http://localhost:4200/'); await semantica(p);
    await p.getByRole('button', { name: 'Crear mi cuenta' }).click();
    await escribir(p, 'Celular', sec.cel);
    await escribir(p, 'Correo electrónico', sec.correo);
    await escribir(p, 'Contraseña', sec.clave);
    await snap(p, '01-fase1');
    await p.getByRole('button', { name: 'Continuar' }).click();
    await p.waitForTimeout(2500);
    await snap(p, '02-codigo'); if (HASTA <= 2) { await dump(p); return; }
    const vid = (await p.evaluate(() => 0), require('fs').readFileSync(LOG,'utf8').match(/correo -> 202 \{"verificacionId":"([^"]+)"/)[1]);
    const otp = execSync(`python3 otp.py '${sec.correo}' ${vid}`).toString().trim();
    const cajas = p.getByRole('textbox', { name: '' , exact: true });
    for (let i = 0; i < 6; i++) { await cajas.nth(i).click(); await p.waitForTimeout(150); await p.keyboard.type(otp[i]); await p.waitForTimeout(250); }
    await snap(p, '03-codigo-escrito');
    await p.getByRole('button', { name: 'Continuar' }).click();
    await p.waitForTimeout(2500);
    await snap(p, '04-fase2'); if (HASTA <= 4) { await dump(p); return; }
    const clic = async (n) => { const l = p.getByRole('button', { name: n, exact: true }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
    const foto = async (i) => {
      await clic('Tomar foto'); await clic('Abrir el escáner');
      await p.waitForTimeout(2500);
      await clic('Tomar foto');
      for (let k = 0; k < +(process.env.ESPERA||40); k++) { if (await p.getByRole('heading', { name: 'Crear cuenta' }).count()) break; await clic('Usar esta foto'); await clic('Usar foto'); await clic('Confirmar'); await p.waitForTimeout(1000); }
      await p.waitForTimeout(1000);
    };
    await foto(0);
    await snap(p, '05-anverso'); if (HASTA <= 5) { await dump(p); return; }
    await foto(1); await snap(p, '06-reverso');
    await clic('Tomar foto');
    for (let k = 0; k < 120; k++) { if (await p.getByText('Tus capturas (5 de 5)').count()) break; if (k % 10 === 0) console.log('VIDA', k, (await p.locator('body').ariaSnapshot()).split('\n').slice(0,3).join(' | ').slice(0,200)); await clic('Usar esta foto'); await clic('Continuar'); await p.waitForTimeout(1000); }
    await snap(p, '07-cinco-capturas'); if (HASTA <= 7) { await dump(p); return; }
    await escribir(p, 'Número de CI', sec.ci);
    await clic('Expedido en'); await p.waitForTimeout(800);
    await clic('Santa Cruz');
    await clic('Día'); await clic('15');
    await clic('Mes'); { const m = p.getByRole('button', { name: /^jun/i }); if (await m.count()) { await m.first().click(); await p.waitForTimeout(1200); } else { console.log(await p.locator('body').ariaSnapshot()); } }
    await clic('Año'); { const a = p.getByRole('textbox', { name: /Buscar/ }); if (await a.count()) { await a.first().focus(); await p.keyboard.type('2031', { delay: 80 }); await p.waitForTimeout(600); } await clic('2031'); }
    await snap(p, '08-documento'); if (HASTA <= 8) { await dump(p); return; }
    await clic('Enviar documento');
    for (let k = 0; k < 60; k++) { if (!(await p.getByText('Tus capturas').count())) break; await p.waitForTimeout(1000); }
    await p.waitForTimeout(1500);
    await snap(p, '09-fase3'); if (HASTA <= 9) { await dump(p); return; }
    await escribir(p, 'Primer nombre', 'Prueba');
    await escribir(p, 'Apellido paterno', 'Sintetica');
    await escribir(p, 'Apellido materno', 'Recorrido');
    await clic('Día'); await clic('10');
    await clic('Mes'); { const m = p.getByRole('button', { name: /^mar/i }); if (await m.count()) { await m.first().click(); await p.waitForTimeout(1200); } }
    await clic('Año'); { const a = p.getByRole('textbox', { name: /Buscar/ }); if (await a.count()) { await a.first().focus(); await p.keyboard.type('1990', { delay: 80 }); await p.waitForTimeout(600); } await clic('1990'); }
    await snap(p, '10-datos'); await clic('Continuar'); await p.waitForTimeout(3000);
    await snap(p, '11-origen'); if (HASTA <= 11) { await dump(p); return; }
    const elegirPrimero = async (campo) => { await clic(campo); const g = p.getByRole('group').last().getByRole('button'); console.log('OPCIONES', campo, (await g.allInnerTexts()).slice(0,6).join(' | ')); await g.first().click(); await p.waitForTimeout(1200); };
    await elegirPrimero('Origen de los fondos');
    await elegirPrimero('Actividad económica');
    await escribir(p, 'Monto mensual estimado', '1500');
    await snap(p, '12-origen-lleno'); await clic('Continuar'); await p.waitForTimeout(4000);
    await snap(p, '13-fase4'); if (HASTA <= 13) { await dump(p); return; }
    await clic('Continuar'); await p.waitForTimeout(3000);
    await snap(p, '14-contrato'); if (HASTA <= 14) { await dump(p); return; }
    await p.mouse.move(195, 450);
    for (let k = 0; k < 120; k++) { await p.mouse.wheel(0, 1500); await p.waitForTimeout(60); }
    await p.waitForTimeout(800);
    const ultimas = async () => (await p.locator('body').ariaSnapshot()).split('\n').filter(l => /button|checkbox|switch|heading "Ac|por ciento/.test(l)).slice(-12).join('\n');
    console.log('TRAS DESLIZAR\n' + await ultimas());
    await snap(p, '15-contrato-final'); if (HASTA <= 15) return;
    for (const n of ['Acepto el contrato de adhesión', 'Acepto el tarifario vigente', 'Acepto el tratamiento de mis datos personales']) { await p.getByRole('checkbox', { name: n }).click(); await p.waitForTimeout(300); }
    await clic('Aceptar y continuar');
    for (let k = 0; k < 90; k++) { const t = await p.locator('body').ariaSnapshot(); if (!/Aceptar y continuar|Subiendo|Enviando/.test(t)) break; await p.waitForTimeout(1000); }
    await p.waitForTimeout(3000);
    await snap(p, '16-tras-alta'); if (HASTA <= 16) { await dump(p); return; }
    await snap(p, '05-foto1'); if (HASTA <= 5) { await dump(p); return; }
  } finally { console.log('CONSOLA', JSON.stringify(consola)); await b.close(); }
})();
