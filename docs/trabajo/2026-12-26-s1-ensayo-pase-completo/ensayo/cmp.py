import sys
def l(f): return {x.split('|')[0]:x.strip().split('|')[1:] for x in open(f) if '|' in x}
a,b=l(sys.argv[1]),l(sys.argv[2]); m=[(t,int(a[t][0]),int(b.get(t,['0'])[0])) for t in a]
p=[x for x in m if x[2]<x[1]]; print('tablas',len(a),'pierden filas',len(p),p); print('contenido distinto:',sum(a[t]!=b.get(t) for t in a), 'ganan', sum(x[2]>x[1] for x in m))
