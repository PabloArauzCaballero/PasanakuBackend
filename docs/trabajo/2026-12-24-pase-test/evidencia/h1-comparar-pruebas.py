import glob,re,sys,collections
import xml.etree.ElementTree as ET
def load(d):
    r={}
    for f in glob.glob(d+'/**/*.xml',recursive=True):
        mod=f.split('/servicios/')[-1].split('/')[0] if '/servicios/' in f else f.split('/plataforma/')[-1].split('/')[0]
        for tc in ET.parse(f).getroot().iter('testcase'):
            k=(mod,tc.get('classname'),tc.get('name'))
            fl=tc.find('failure')
            if fl is None: fl=tc.find('error')
            sk=tc.find('skipped') is not None
            r[k]=('FAIL',(fl.text or '')+' '+(fl.get('message') or '')) if fl is not None else ('SKIP','') if sk else ('OK','')
    return r
a=load(sys.argv[1]); b=load(sys.argv[2])
def cnt(r): return collections.Counter(v[0] for v in r.values())
print('base (63f/63f):',dict(cnt(a)),' nuevo (63f/5b3):',dict(cnt(b)))
new=[k for k,v in b.items() if v[0]=='FAIL' and a.get(k,('?',))[0]!='FAIL']
print('fallos nuevos:',len(new))
print('por modulo:',dict(collections.Counter(k[0] for k in new)))
def sig(t):
    for p in [r'ERROR: ([^\n]{0,140})', r'(AP-CU[0-9]+-[0-9]+)', r'constraint "([^"]+)"']:
        m=re.search(p,t)
        if m: return m.group(1)
    return t.strip().split('\n')[0][:160]
g=collections.defaultdict(list)
for k in new:
    g[(k[0],re.sub(r'[0-9a-f]{8}-[0-9a-f-]{27}','<uuid>',sig(b[k][1])))].append(k)
for (m,s),ks in sorted(g.items(),key=lambda x:(x[0][0],-len(x[1]))):
    print(f'[{m}] x{len(ks)} :: {s}  ::  {ks[0][1].split(".")[-1]}')
