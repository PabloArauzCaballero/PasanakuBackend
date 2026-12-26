import yaml,subprocess,sys,os
d=yaml.safe_load(open('.github/workflows/ci.yml'));mal=0
for j in d['jobs'].values():
    if j.get('name')!='La boveda y el esquema no divergen': continue
    for s in j['steps']:
        if 'run' not in s: continue
        r=subprocess.run(['bash','-eo','pipefail','-c',s['run'].replace('python3 -m pip install --quiet pyyaml',':')],capture_output=True,text=True,env={**os.environ})
        print('OK  ' if r.returncode==0 else 'ROJO',s['name'],flush=True)
        if r.returncode: mal=1; print('\n'.join((r.stdout+r.stderr).splitlines()[-12:]))
print('TOTAL','ROJO' if mal else 'VERDE'); sys.exit(mal)
