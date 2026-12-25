// Paso 6 por la UI real: «Cobrar mi turno» de la organizadora.
// REAL: POST /cuentas-bancarias (CU-18, titularidad contra identidad) y GET /cuentas-bancarias/{id}/disponibilidad.
// DOBLE DECLARADO (regla 65), SOLO a nivel de red: GET /entregas/mi-cobro (entregas 2.4.0, EJEC-10 sin integrar: el servidor
// corre 2.3.x y no la tiene). Cuerpos SINTETICOS con la forma de MiCobro 2.4.0; el grupo es el real y la cuenta que muestra
// el doble es la que el servidor REAL devolvio al registrarla (sec/cuenta.json). ESC = limite | correcto | invalido503 | invalidoSinNeto.
const { abrir, ingresar, escribir } = require('./arnes');
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP, ESC = process.env.ESC;
const DOC = fs.readFileSync('sec/doc_org.txt', 'utf8').trim(), NOMBRE = fs.readFileSync('sec/nombre_org.txt', 'utf8').trim();
const snap = async (p, s) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso6-${ESC}-${s}-390-light.png`, fullPage: true }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
const bs = (m) => ({ monto: m, moneda: 'BOB' });
const leerCuenta = () => (fs.existsSync('sec/cuenta.json') ? JSON.parse(fs.readFileSync('sec/cuenta.json')) : null);
function cuerpo() {
  const c = leerCuenta();
  const base = { grupoId: sec.grupoId, turnoId: '00000000-0000-4000-8000-0000000000a1' };
  if (ESC === 'limite') return { ...base, turnoNumero: 1,
    cuentaDestino: c ? { cuentaId: c.cuentaId, numeroEnmascarado: c.numeroEnmascarado, entidadFinanciera: 'Banco de prueba', estado: c.estado, disponibleDesde: null } : null,
    entrega: { entregaId: '00000000-0000-4000-8000-0000000000e2', estado: 'PROGRAMADA', fechaProgramada: '2026-12-16', fechaEntrega: null, moneda: 'BOB',
      bruto: bs('300.00'), deducciones: [], totalDeducciones: bs('0.00'), neto: bs('300.00') } };
  const correcto = { ...base, turnoNumero: null,
    cuentaDestino: { cuentaId: c.cuentaId, numeroEnmascarado: c.numeroEnmascarado, entidadFinanciera: 'Banco de prueba', estado: 'VERIFICADA', disponibleDesde: '2026-12-01T15:00:00Z' },
    entrega: { entregaId: '00000000-0000-4000-8000-0000000000e1', estado: 'AUTORIZADA', fechaProgramada: '2026-12-16', fechaEntrega: null, moneda: 'BOB',
      bruto: bs('300.00'), deducciones: [{ tipo: 'COSTO_TRANSFERENCIA', descripcion: 'Costo de la transferencia a tu banco', monto: bs('5.00'), esObligatoria: true }],
      totalDeducciones: bs('5.00'), neto: bs('295.00') } };
  if (ESC === 'correcto') return correcto;
  if (ESC === 'invalidoSinNeto') { const e = { ...correcto.entrega }; delete e.neto; return { ...correcto, entrega: e }; }
}
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  const clic = async (s) => { const l = p.getByRole('button', { name: s, exact: !(s instanceof RegExp) }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
  let lecturas = 0;
  await p.route('**/api/v1/entregas/mi-cobro*', async (route) => {
    lecturas++;
    if (ESC === 'invalido503') return route.fulfill({ status: 503, contentType: 'application/json', body: JSON.stringify({ codigo: 'AP-CU22-18', mensaje: 'No se pudo confirmar la pertenencia al grupo.', detalle: {}, trazaId: '00000000-0000-4000-8000-00000000d0b1' }) });
    const c = cuerpo(); console.log('DOBLE mi-cobro', ESC, 'lectura', lecturas, 'cuenta', c.cuentaDestino ? c.cuentaDestino.estado : null);
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(c) });
  });
  p.on('response', async r => {
    if (/\/cuentas-bancarias$/.test(r.url()) && r.request().method() === 'POST') {
      try { const j = await r.json(); console.log('REGISTRO', r.status(), j.codigo || j.estado, 'esNueva=' + j.esNueva); if (r.status() === 201 || r.status() === 200) fs.writeFileSync('sec/cuenta.json', JSON.stringify(j)); } catch {}
    }
  });
  try {
    await ingresar(p, sec.cel, sec.clave); await clic('Dejar el tutorial');
    await clic('Grupos'); await p.waitForTimeout(1500); await clic(new RegExp('Grupo ' + sec.grupo)); await p.waitForTimeout(2500);
    console.log('COBRAR:', await clic('Cobrar mi turno')); await p.waitForTimeout(3000);
    await snap(p, '01-abre'); await dump(p);
    if (ESC === 'limite') {
      const llenar = async (doc) => {
        await escribir(p, 'Banco o billetera', 'Banco de prueba');
        await escribir(p, 'Número de cuenta', process.env.NUMERO || '10000048217');
        await escribir(p, 'Nombre del titular', NOMBRE);
        await escribir(p, 'Carnet del titular', doc);
      };
      // INVALIDO real: carnet que no es el de quien registra -> AP-CU18-01 en el campo, y lo escrito se conserva (95.3.3).
      await llenar('1234567'); await clic('Guardar cuenta'); await p.waitForTimeout(3500);
      await snap(p, '02-titular-ajeno'); await dump(p);
      await escribir(p, 'Carnet del titular', DOC); await clic('Guardar cuenta'); await p.waitForTimeout(4000);
      await snap(p, '03-cuenta-guardada'); await dump(p);
    }
    if (process.env.REINTENTO && ESC === 'invalido503') { console.log('REINTENTAR:', await clic('Volver a intentar')); await p.waitForTimeout(2500); await snap(p, '02-tras-reintento'); }
    console.log('LECTURAS mi-cobro (doble):', lecturas);
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
