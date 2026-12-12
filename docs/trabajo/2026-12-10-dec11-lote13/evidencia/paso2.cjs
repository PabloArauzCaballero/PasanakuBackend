const { abrir, iniciar } = require('./base.cjs');
(async () => {
  const s = await abrir('/tmp/l13shots'); await iniciar(s.p);
  await s.p.getByText('Ya tengo cuenta').first().click({ force: true }); await s.p.waitForTimeout(2500);
  const campos = s.p.getByRole('textbox'); console.log('textboxes', await campos.count());
  await campos.nth(0).click({force:true}); await s.p.keyboard.type(process.env.TEL, {delay:30});
  await campos.nth(1).click({force:true}); await s.p.keyboard.type(process.env.CLAVE, {delay:30});
  await s.foto('login-lleno');
  await s.p.getByText('Ingresar', {exact:true}).first().click({force:true}); await s.p.waitForTimeout(6000);
  await s.foto('tras-ingresar'); console.log(await s.textos()); console.log(s.red, s.consola);
  await s.b.close();
})();
