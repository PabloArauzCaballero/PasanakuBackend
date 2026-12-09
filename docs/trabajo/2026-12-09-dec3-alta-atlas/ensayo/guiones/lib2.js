const {abrir,texto}=require('./lib');
exports.abrir=abrir; exports.texto=texto;
exports.resumen = async p => (await texto(p)).split('\n').filter(l=>/^(button|null|heading)\|/.test(l)).map(l=>l.split('|')[1]).filter((v,i,a)=>a.indexOf(v)===i && !/^Volver/.test(v)).slice(0,14).join(' · ');
exports.entrar = async (p, tel, clave) => {
  await p.getByRole('button',{name:'Ya tengo cuenta'}).click(); await p.waitForTimeout(1800);
  const tb=p.getByRole('textbox'); await tb.nth(0).click(); await p.waitForTimeout(600); await p.keyboard.type(tel,{delay:60}); await p.waitForTimeout(400); await tb.nth(1).click(); await p.waitForTimeout(600); await p.keyboard.type(clave,{delay:60}); await p.waitForTimeout(400);
  await p.getByRole('button',{name:'Ingresar'}).click(); await p.waitForTimeout(4000);
};
