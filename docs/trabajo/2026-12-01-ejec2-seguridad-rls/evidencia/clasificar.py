import glob,re,sys,os,xml.etree.ElementTree as ET
d=sys.argv[1]
tests={os.path.basename(p)[:-5] for p in glob.glob('servicios/identidad/src/test/java/**/*.java',recursive=True)}
filas=[]
for p in glob.glob(d+'/TEST-*.xml'):
    for c in ET.parse(p).getroot().findall('testcase'):
        x=c.find('failure') if c.find('failure') is not None else c.find('error')
        if x is None: continue
        txt=x.text or ''
        sql=re.search(r'(new row violates row-level security policy for table "?\w+"?|permission denied for (table|schema|function|sequence) \w+|no tiene un correo institucional|Cannot invoke[^\n]{0,60}|no encontrado|AssertionError|AssertionFailedError)',txt)
        causa=sql.group(1) if sql else (x.get('message') or '')[:80]
        prod=None; first_test=None
        for m in re.finditer(r'at (bo\.aportaya\.identidad\.[\w.$]+)\.(\w+)\(([\w$]+)\.java:(\d+)\)',txt):
            cls=m.group(3)
            if cls in tests:
                first_test=first_test or f'{cls}.{m.group(2)}:{m.group(4)}'
                break
            prod=prod or f'{cls}.{m.group(2)}:{m.group(4)}'
        filas.append((c.get('classname').split('.')[-1], c.get('name')[:70], causa[:90], prod or '-', first_test or '-'))
for f in sorted(filas,key=lambda r:(r[3]=='-',r[3],r[0])): print(' | '.join(f))
