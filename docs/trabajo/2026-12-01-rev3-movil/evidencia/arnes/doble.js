// DOBLE DECLARADO (regla 65): respuestas SINTÉTICAS con la forma de grupos.yaml / aportes / entregas
// y de los contratos PROPUESTOS por EJEC-3 (obligaciones, mi-cobro). No son datos reales.
const G='2278637b-4c74-43e7-8e0c-809c6eed4762', P='73fdb6d8-85ec-4614-89ee-7f34f9e9ecec', U='865a6136-dd05-4094-8b5f-c1a2636001ca';
const OB='5f0c6a1e-1111-4a2b-9c3d-000000000001', CU='5f0c6a1e-2222-4a2b-9c3d-000000000002';
const nombres=['Ana Q.','Bruno C.','Carla M.','Diego R.','Elena V.','Fabio T.','Gaby S.','Hugo P.','Inés L.','José A.'];
function integrantes(n,ocup,firmados,turnos){return Array.from({length:n},(_,i)=>({numero:i+1,cupoId:`00000000-0000-4000-8000-0000000000${String(i+10)}`,usuarioId:i<ocup?`00000000-0000-4000-8000-1000000000${String(i+10)}`:null,nombre:i<ocup?nombres[i]:null,estado:i<ocup?(i<firmados?'FIRMADO':'PENDIENTE_FIRMA'):'LIBRE',esOrganizador:i===1,soyYo:i===3,turno:turnos?i+1:null}));}
const detalle={
 curso:{grupoId:G,nombre:'Pasanaku de la oficina',estado:'EN_CURSO',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposTotales:10,cuposOcupados:10,soyOrganizador:false,debeFirmar:false,puedeSortear:false,reglamentoPendienteDeAceptar:false,etapaMinima:null,minimoParaIniciar:10,puedoIniciar:false,reglamento:{texto:'Reglamento sintético de prueba.',hash:'7'.repeat(64)},sorteo:null,integrantes:integrantes(10,10,10,true).map((x,i)=>({...x,nombre:i===3?'Tú':x.nombre}))},
 conformado:{grupoId:G,nombre:'Pasanaku de la oficina',estado:'CONFORMADO',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposTotales:10,cuposOcupados:10,soyOrganizador:true,debeFirmar:false,puedeSortear:true,reglamentoPendienteDeAceptar:false,etapaMinima:null,minimoParaIniciar:10,puedoIniciar:false,reglamento:{texto:'Reglamento sintético de prueba.',hash:'7'.repeat(64)},sorteo:null,integrantes:integrantes(10,10,10,false).map((x,i)=>({...x,soyYo:i===1,esOrganizador:i===1,nombre:i===1?'Tú':x.nombre}))},
};
const cuota=(monto,estado='PENDIENTE')=>({obligacionId:OB,grupoId:G,nombreDelGrupo:'Pasanaku de la oficina',pendiente:{monto,moneda:'BOB'},estado,vence:'2026-12-05'});
const entrega={entregaId:'5f0c6a1e-3333-4a2b-9c3d-000000000003',estado:'AUTORIZADA',fechaProgramada:'2026-12-05',fechaEntrega:null,bruto:{monto:'5000.00',moneda:'BOB'},totalDeducciones:{monto:'250.00',moneda:'BOB'},neto:{monto:'4750.00',moneda:'BOB'},deducciones:[{tipo:'FONDO_GARANTIA',descripcion:'Aporte al fondo de garantía del grupo',monto:{monto:'150.00',moneda:'BOB'}},{tipo:'DEUDA',descripcion:'Cuota 3 pagada por el fondo de garantía',monto:{monto:'100.00',moneda:'BOB'}}]};
const cobros={
 datos:{grupoId:G,turnoNumero:4,cuentaDestino:{cuentaId:CU,numeroEnmascarado:'****4821',entidadFinanciera:'Banco de prueba',estado:'VERIFICADA',disponibleDesde:'2026-12-03T10:00:00Z'},entrega},
 lista:{grupoId:G,turnoNumero:4,cuentaDestino:{cuentaId:CU,numeroEnmascarado:'****4821',entidadFinanciera:'Banco de prueba',estado:'VERIFICADA',disponibleDesde:null},entrega},
 pendiente:{grupoId:G,turnoNumero:4,cuentaDestino:{cuentaId:CU,numeroEnmascarado:'****4821',entidadFinanciera:'Banco de prueba',estado:'PENDIENTE',disponibleDesde:null},entrega:null},
 sinTurno:{grupoId:G,turnoNumero:null,cuentaDestino:null,entrega:null},
 sinMoneda:{grupoId:G,turnoNumero:4,cuentaDestino:null,entrega:{...entrega,neto:{},deducciones:[]}},
};
const prob=(status,codigo)=>({type:'about:blank',title:'x',status,codigo,trazaId:'traza-sintetica-1'});
exports.ids={G,P,U,OB,CU};
exports.instalar = async (p, esc={}) => {
  p._posts=[];
  const j=(r,body,status=200)=>r.fulfill({status,contentType:'application/json',body:JSON.stringify(body)});
  const lento=async()=>{ if(esc.lento) await new Promise(s=>setTimeout(s,esc.lento)); };
  await p.route('**/api/v1/grupos/mis-limites', r=> j(r,{organizados:0,limiteDeOrganizar:1,participaciones:1,limiteDeParticipar:3}));
  await p.route('**/api/v1/grupos/participaciones', r=> j(r,[{grupoId:G,participanteId:P,estado:'EN_CURSO',nombreDelGrupo:'Pasanaku de la oficina',montoAporte:'500.00',moneda:'BOB',esOrganizador:false}]));
  await p.route(`**/api/v1/grupos/${G}/detalle`, async r=>{ await lento(); if(esc.detalleError) return j(r,prob(503,'AP-SIS-01'),503); return j(r,detalle[esc.detalle||'curso']);});
  await p.route('**/api/v1/aportes/participantes/*/estado', r=> j(r,{alDia:true,totalAportado:'1500.00',deudaVigente:'0.00',porAportar:'500.00',obligacionesAbiertas:1,moneda:'BOB'}));
  await p.route('**/api/v1/cobranza/restricciones/vigentes/*', r=> j(r,{vigente:false,nivel:'NINGUNO',montoQueLaLevanta:'0.00'}));
  await p.route('**/api/v1/aportes/participantes/*/obligaciones-abiertas', async r=>{ await lento(); if(esc.cuota==='real404') return j(r,prob(404,'AP-VAL-05'),404); if(esc.cuota==='error') return j(r,prob(503,'AP-SIS-01'),503); if(esc.cuota==='ninguna') return j(r,[]); return j(r,[cuota('500.00')]); });
  await p.route(`**/api/v1/aportes/obligaciones/${OB}`, async r=>{ await lento(); const c=esc.cuota||'datos';
    if(c==='real404') return j(r,prob(404,'AP-VAL-05'),404); if(c==='error') return j(r,prob(503,'AP-SIS-01'),503);
    if(c==='pagada') return j(r,cuota('0.00','PAGADO')); if(c==='sinPendiente') return j(r,{obligacionId:OB,grupoId:G,estado:'PENDIENTE',vence:'2026-12-05'});
    return j(r,cuota('500.00')); });
  await p.route(`**/api/v1/aportes/obligaciones/${OB}/pago-con-saldo`, async r=>{ p._posts.push({url:'pago',key:r.request().headers()['idempotency-key']}); await new Promise(s=>setTimeout(s,esc.pagoLento||2500));
    if(esc.pago==='503' && p._posts.length===1) return j(r,prob(503,'AP-SIS-01'),503);
    if(esc.pago==='422') return j(r,prob(422,'AP-CU21-01'),422);
    return j(r,{pagoId:'5f0c6a1e-4444-4a2b-9c3d-000000000004',obligacionId:OB,estadoObligacion:'PAGADO',pendiente:{monto:'0.00',moneda:'BOB'},esNuevo:p._posts.length===1},201); });
  await p.route('**/api/v1/grupos/enlace-del-grupo/consultar', r=> esc.enlace==='422'? r.fulfill({status:422,contentType:'application/problem+json',body:JSON.stringify(prob(422,'AP-CU69-11'))}) : j(r,{grupoId:G,nombre:'Pasanaku de la oficina',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposLibres:3,expiraEn:'2026-12-09T23:59:00Z'}));
  await p.route('**/api/v1/entregas/mi-cobro*', async r=>{ await lento(); const c=esc.cobro||'datos';
    if(c==='real404') return j(r,prob(404,'AP-VAL-05'),404); if(c==='error') return j(r,prob(503,'AP-SIS-01'),503); if(c==='noIntegrante') return j(r,prob(403,'AP-AUT-03'),403);
    return j(r,cobros[c]); });
  await p.route('**/api/v1/cuentas-bancarias/*/disponibilidad', r=> esc.disp==='error'? j(r,prob(503,'AP-SIS-01'),503) : j(r,{disponible:false,restanteSegundos:72000,motivo:'ENFRIAMIENTO'}));
  await p.route('**/api/v1/cuentas-bancarias**', async r=>{ if(r.request().method()!=='POST') return r.fallback(); if(r.request().url().includes('/verificacion')){ p._posts.push({url:'verificacion',body:r.request().postData()}); return j(r,{cuentaId:CU,estado:'VERIFICADA',disponibleDesde:esc.verifSinFecha?null:'2026-12-03T10:00:00Z'}); } p._posts.push({url:r.request().url(),body:r.request().postData()}); await new Promise(s=>setTimeout(s,1500)); if(esc.registro==='422') return j(r,prob(422,'AP-CU18-01'),422); return j(r,{cuentaId:CU,numeroEnmascarado:'****4821',estado:'PENDIENTE'},201); });
  await p.route('**/api/v1/grupos', async r=>{ if(r.request().method()!=='POST') return r.continue(); p._posts.push({url:'grupos',body:r.request().postData(),key:r.request().headers()['idempotency-key']}); await new Promise(s=>setTimeout(s,2000));
    if(esc.crear==='422') return r.fulfill({status:422,contentType:'application/problem+json',body:JSON.stringify({...prob(422,'AP-CU20-07'),detalle:{cuposMax:8,aporteMax:'300.00'}})});
    return j(r,{grupoId:G,estado:'ABIERTO_A_INSCRIPCION'},202); });
};
