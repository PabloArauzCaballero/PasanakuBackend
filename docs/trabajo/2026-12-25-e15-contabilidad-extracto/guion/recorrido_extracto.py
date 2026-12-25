"""Recorrido con los 17 servicios: una persona real del ciclo central carga, paga su cuota, transfiere, retira y baja su extracto."""
import os,sys,pathlib,json,hashlib,time,uuid,urllib.request,urllib.error,subprocess
sys.argv=['recorridos_t2.py',os.environ['TRABAJO'],'nada']
_f=pathlib.Path(os.environ['RAIZ']+'/docs/trabajo/2026-12-25-t2-integracion/recorrido/recorridos_t2.py'); _t=_f.read_text(); _t=_t[:_t.index('\nfor n in PEDIDOS:')]
exec(compile(_t.replace('__file__',repr(str(_f))),str(_f),'exec'),globals())
class Bit2(Bit):
    res=[]
    def veredicto(self,p,e,d,firma=None): self.res.append((p,e)); print(f'  ciclo {p}: {e} {"" if e=="PASS" else d[:300]}',flush=True)
    resultados=property(lambda s:[(p,e,'') for p,e in s.res]); firmas={}
c.B=Bit2()
from decimal import Decimal as D
def armar_operadores_del_ciclo():
    import importlib.util
    s=importlib.util.spec_from_file_location('ciclo0',str(RAIZ/'scripts/ciclo_central_recorrido.py')); m=importlib.util.module_from_spec(s); s.loader.exec_module(m)
    m.PYLIB,m.SECRETOS=c.PYLIB,c.SECRETOS; m.B=c.B; return m
if 'p1' not in E:
    m=armar_operadores_del_ciclo(); prep=m.preparar()
    for nombre,fn in m.PASOS[:5]: fn(prep)
    for i,(nom,tk,uid) in enumerate(x for x in m.CTX['miembros'] if x[0].startswith('participante')):
        p=m.CTX['personas'][uid]; n=f'p{i+1}'
        r=ok(http('POST','/sesion/factores/totp',tk),'iniciar TOTP'); ok(http('POST',f"/sesion/factores/totp/{r['factorId']}/confirmacion",tk,{'codigo':paso_libre(r['semilla'])}),'confirmar TOTP')
        cta=ok(http('GET','/billetera/cuentas/propia?moneda=BOB',tk),'cuenta')['cuentaId']
        E[n]={**{k:p[k] for k in('tel','uid','nombre','doc','correo')},'sem':r['semilla'],'cta':cta}; guardar()
    E['grupo17']=str(m.CTX['grupo']); guardar()
print('persona del recorrido: participante 1 del grupo; saldo',saldo('p1'))
CTA=lambda n:persona(n)['cta']; S=lambda n:D(saldo(n)[0]); nueva=lambda:str(uuid.uuid4())
def exigir(x,d):
    if not x: raise Corte(d)
def binario(cuerpo,t=None,ruta='/extractos'):
    q=urllib.request.Request('http://127.0.0.1/api/v1'+ruta,data=json.dumps(cuerpo).encode(),method='POST'); q.add_header('Content-Type','application/json')
    if t:q.add_header('Authorization','Bearer '+t)
    try:
        with urllib.request.urlopen(q,timeout=60) as r:return r.status,r.read(),dict(r.headers)
    except urllib.error.HTTPError as e:return e.code,e.read(),dict(e.headers)
hoy=time.strftime('%Y-%m-%d',time.gmtime(time.time()-4*3600))
# 1 cargar
a=S('p1'); o,t=recargar('p1','500.00'); b=S('p1'); exigir(b-a==500,'recarga'); print(f'1 cargar 500.00 (pagada dos veces): {a} -> {b}')
print('2 cuota del grupo: pagada en el ciclo central, 100.00 desde el saldo')
# 3 transferir
c.sql(f"UPDATE grupos.participante SET alias='Sint Dos E15' WHERE usuario_id='{E['p2']['uid']}'")
k=nueva(); d=ok(http('POST','/billetera/transferencias/destino',tok('p1'),{'tipo':'ALIAS','valor':'Sint Dos E15'}),'destino')
cu={'cuentaOrigenId':CTA('p1'),'destino':{'tipo':'ALIAS','valor':'Sint Dos E15'},'monto':bob('120.50'),'concepto':'Devolución del almuerzo','evidenciaMfa':evidencia('p1',d['destinoDeConfirmacion'],'120.50',k,'TRANSFERENCIA')}
a,b=S('p1'),S('p2'); ok(http('POST','/billetera/transferencias',tok('p1'),cu,idem=k),'transferir'); a2,b2=S('p1'),S('p2'); exigir(a-a2==b2-b==D('120.50'),'transferencia'); print(f'3 transferir 120.50 con segundo factor: {a} -> {a2}; el otro {b} -> {b2}')
# 4 retirar
p=persona('p1')
if 'destino' not in p:
    enfriamiento_sintetico(); time.sleep(2)
    p['destino']=guardar_cuenta('p1',{'tipoCuenta':'AHORRO','entidadFinanciera':'Banco Sintetico','numeroCuenta':str(10**9+secrets.randbelow(10**8)),'titularNombre':p['nombre'],'titularDocumento':p['doc'],'moneda':'BOB'})['cuentaId']
    ok(http('POST',f"/cuentas-bancarias/{p['destino']}/verificacion-de-prueba",tok('p1'),idem=True),'verificar la cuenta'); time.sleep(4); guardar()
def retiro(m):
    k=nueva(); q=http('POST','/billetera/cotizaciones',tok('p1'),{'operacion':'RETIRO','cuentaBilleteraId':p['cta'],'monto':bob(m)},idem=k); cu={'cuentaBilleteraId':p['cta'],'monto':bob(m),'instrumentoDestinoId':p['destino']}
    if q.get('cotizacionId'): cu['cotizacionId']=q['cotizacionId']
    return ok(http('POST','/billetera/retiros',tok('p1'),{**cu,'evidenciaMfa':evidencia('p1',p['destino'],m,k)},idem=k),'retirar')
a=saldo('p1'); o=retiro('100.00'); m=saldo('p1'); ok(http('POST',f"/pagos-de-prueba/retiros/{o['ordenRetiroId']}/desembolso",tok('p1'),{'resultado':'PAGADO'},idem=True),'desembolso'); b=saldo('p1'); print(f'4 retirar 100.00: (disponible, apartado) {a} -> {m} -> {b}')
retiro('30.00'); print('  y otro de 30.00 que queda en curso:',saldo('p1'))
# 5 extracto
ped=lambda f:{'cuentaBilleteraId':CTA('p1'),'desde':hoy[:8]+'01','hasta':hoy,'formato':f}
s,csv,h=binario(ped('CSV'),tok('p1')); exigir(s==200,f'CSV {s} {csv[:200]}'); x=csv.decode('utf-8-sig'); print('5 planilla:'); print('\n'.join('   '+l for l in x.split('\r\n') if not l.startswith(('Código','Titular'))))
exigir('Titular;'+p['nombre'] in x,'el nombre no es el de identidad'); print('   el titular es el nombre que tiene identidad')
s,pdf,h=binario(ped('PDF'),tok('p1')); exigir(s==200 and pdf[:5]==b'%PDF-','PDF'); T=pathlib.Path(os.environ['TRABAJO']); (T/'e17.pdf').write_bytes(pdf); (T/'e17.csv').write_bytes(csv)
txt=subprocess.run(['pdftotext','-layout',str(T/'e17.pdf'),'-'],capture_output=True,text=True).stdout
fin=[l for l in x.split('\r\n') if l.startswith('Saldo final;')][0].split(';')[1]; tot=sum(D(v) for v in saldo('p1')); exigir(D(fin.replace(',','.'))==tot and fin in txt,f'{fin} {tot}'); print(f'6 PDF: mismo saldo final {fin}; en la app {saldo("p1")} suma {tot}')
libro=c.sql(f"SELECT sum(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END), count(*) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id='{CTA('p1')}'")[0]; print('7 libro en la base (suma, movimientos):',libro); exigir(D(libro[0])==tot,'libro')
cod=[l for l in x.split('\r\n') if l.startswith('Código')][0].split(';')[1]; (T/'codigo17').write_text(cod)
s,r,_=binario({'codigo':cod},ruta='/extractos/comprobacion'); r=json.loads(r); exigir(r['autentico'] and r['huellaDelArchivo']==hashlib.sha256(csv).hexdigest(),'comprobacion'); print('8 comprobacion publica: autentico, la huella es la del archivo; campos',sorted(r))
s,r,_=binario(ped('CSV'),tok('p2')); print('9 el otro participante pide este extracto:',s,json.loads(r)['codigo'])
