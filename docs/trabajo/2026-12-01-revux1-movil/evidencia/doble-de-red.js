// DOBLE DECLARADO (regla 65): respuestas SINTETICAS con la forma del contrato OpenAPI de grupos/aportes.
// No son datos reales. Solo sustituyen ejemplos degenerados del simulado (limites 0, estado "estado").
const G='2278637b-4c74-43e7-8e0c-809c6eed4762', P='73fdb6d8-85ec-4614-89ee-7f34f9e9ecec', U='865a6136-dd05-4094-8b5f-c1a2636001ca';
const nombres=['Ana Q.','Bruno C.','Carla M.','Diego R.','Elena V.','Fabio T.','Gaby S.','Hugo P.','Inés L.','José A.'];
function integrantes(n,ocup,firmados,turnos){return Array.from({length:n},(_,i)=>({numero:i+1,cupoId:`00000000-0000-4000-8000-0000000000${String(i+10)}`,usuarioId:i<ocup?`00000000-0000-4000-8000-1000000000${String(i+10)}`:null,nombre:i<ocup?(i===0?'Tú':nombres[i-1]):null,estado:i<ocup?(i<firmados?'FIRMADO':'PENDIENTE_FIRMA'):'LIBRE',esOrganizador:i===0,soyYo:i===0,turno:turnos?i+1:null}));}
const detalle={
 formacion:{grupoId:G,nombre:'Pasanaku de la oficina',estado:'ABIERTO_A_INSCRIPCION',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposTotales:10,cuposOcupados:6,soyOrganizador:true,debeFirmar:false,puedeSortear:false,reglamentoPendienteDeAceptar:false,etapaMinima:null,minimoParaIniciar:10,puedoIniciar:false,reglamento:{texto:'Reglamento sintético de prueba.',hash:'7'.repeat(64)},sorteo:null,integrantes:integrantes(10,6,4,false)},
 curso:{grupoId:G,nombre:'Pasanaku de la oficina',estado:'EN_CURSO',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposTotales:10,cuposOcupados:10,soyOrganizador:false,debeFirmar:false,puedeSortear:false,reglamentoPendienteDeAceptar:false,etapaMinima:null,minimoParaIniciar:10,puedoIniciar:false,reglamento:{texto:'Reglamento sintético de prueba.',hash:'7'.repeat(64)},sorteo:{sorteoId:'3cb61c00-252a-4dc4-899c-e1c461e119c4',estado:'REVELADO'},integrantes:integrantes(10,10,10,true).map((x,i)=>({...x,esOrganizador:i===1,soyYo:i===3,nombre:i===3?'Tú':nombres[i]}))},
};
exports.instalar = async (p, esc={}) => {
  const j=(r,body,status=200)=>r.fulfill({status,contentType:'application/json',body:JSON.stringify(body)});
  await p.route('**/api/v1/grupos/mis-limites', r=> esc.limites==='lleno'? j(r,{organizados:1,limiteDeOrganizar:1,participaciones:3,limiteDeParticipar:3}) : j(r,{organizados:0,limiteDeOrganizar:1,participaciones:1,limiteDeParticipar:3}));
  await p.route('**/api/v1/grupos/participaciones', r=> esc.vacio? j(r,[]) : j(r,[{grupoId:G,participanteId:P,estado:esc.detalle==='formacion'?'ABIERTO_A_INSCRIPCION':'EN_CURSO',nombreDelGrupo:'Pasanaku de la oficina',montoAporte:'500.00',moneda:'BOB',esOrganizador:esc.detalle==='formacion'}]));
  if (esc.detalle) await p.route(`**/api/v1/grupos/${G}/detalle`, async r=>{ if(esc.error) return j(r,{type:'about:blank',title:'Error',status:503,code:'SERVICIO_NO_DISPONIBLE'},503); if(esc.lento) await new Promise(s=>setTimeout(s,esc.lento)); return j(r,detalle[esc.detalle]);});
  await p.route('**/api/v1/grupos/enlace-del-grupo/consultar', r=> esc.enlace==='invalido'? j(r,{type:'about:blank',title:'Código inválido',status:422,code:'ENLACE_INEXISTENTE_O_VENCIDO'},422) : j(r,{grupoId:G,nombre:'Pasanaku de la oficina',montoAporte:'500.00',moneda:'BOB',periodicidad:'MENSUAL',cuposLibres:3,expiraEn:'2026-12-09T23:59:00Z'}));
  await p.route(`**/api/v1/aportes/participantes/*/estado`, r=> j(r,{alDia:false,totalAportado:'1500.00',deudaVigente:'500.00',porAportar:'500.00',obligacionesAbiertas:1,moneda:'BOB'}));
  await p.route(`**/api/v1/cobranza/restricciones/vigentes/*`, r=> j(r,{vigente:false,nivel:'NINGUNO',montoQueLaLevanta:'0.00'}));
};
exports.ids={G,P,U};
