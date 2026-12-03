import glob,sys,xml.etree.ElementTree as ET
d=sys.argv[1]; t=f=e=s=0; fallos=[]
for p in glob.glob(d+'/TEST-*.xml'):
    r=ET.parse(p).getroot(); t+=int(r.get('tests'));f+=int(r.get('failures'));e+=int(r.get('errors'));s+=int(r.get('skipped'))
    for c in r.findall('testcase'):
        for k in ('failure','error'):
            x=c.find(k)
            if x is not None: fallos.append((c.get('classname').split('.')[-1],c.get('name'),(x.get('message') or '')[:220].replace('\n',' ')))
print(f"clases={len(glob.glob(d+'/TEST-*.xml'))} tests={t} failures={f} errors={e} skipped={s}")
for x in sorted(fallos): print(' | '.join(x))
