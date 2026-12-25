import json,subprocess,datetime as d,collections
from concurrent.futures import ThreadPoolExecutor
R='repos/pabloarauzcaballero/pasanakubackend/actions'
def api(u):
    r=subprocess.run(['gh','api',u],capture_output=True,text=True)
    return json.loads(r.stdout) if r.returncode==0 else {}
wfs=[w for w in api(R+'/workflows?per_page=100').get('workflows',[]) if w['path'].startswith('.github')]
runs=[]
for w in wfs:
    for pg in ([1,2,3] if w['path'].endswith('/ci.yml') else [1]):
        for x in api(f"{R}/workflows/{w['id']}/runs?status=completed&per_page=60&page={pg}").get('workflow_runs',[]): runs.append((w['path'].split('/')[-1],x['id']))
print(len(runs),'corridas')
def jobs(t): return [(t[0],j) for j in api(f"{R}/runs/{t[1]}/jobs?per_page=100").get('jobs',[])]
D=collections.defaultdict(list)
with ThreadPoolExecutor(6) as ex:
    for l in ex.map(jobs,runs):
        for w,j in l:
            if j['conclusion'] in('success','failure') and j['started_at'] and j['completed_at']:
                f=lambda s:d.datetime.fromisoformat(s.replace('Z','+00:00'))
                D[w,j['name']].append(((f(j['completed_at'])-f(j['started_at'])).total_seconds()/60,j['conclusion']))
for k in sorted(D):
    v=[x for x,_ in D[k]]; ok=[x for x,c in D[k] if c=='success'] or [0]
    print(f"{k[0]:28} {k[1][:60]:60} n={len(v):4} max_ok={max(ok):6.1f} max={max(v):6.1f}")
