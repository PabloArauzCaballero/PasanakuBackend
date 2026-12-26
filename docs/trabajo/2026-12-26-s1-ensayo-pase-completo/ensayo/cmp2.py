import sys
def l(f): return {x.split('|')[0]:x.strip().split('|')[1:] for x in open(f) if '|' in x}
a,b=l(sys.argv[1]),l(sys.argv[2]); print('mismas filas, otro contenido:',', '.join(t for t in a if a[t]!=b.get(t) and a[t][0]==b[t][0]))
