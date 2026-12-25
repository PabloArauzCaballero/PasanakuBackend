# REV-B5 (reusada por REV-B6): 4 clientes, 1 GET cada ~80 ms, sin reintentos en el cliente. carga.py <token> <segundos>
import sys, time, threading, urllib.request, urllib.error, collections
T, DUR = sys.argv[1], float(sys.argv[2]); cnt = collections.Counter(); rep = collections.Counter(); lock = threading.Lock(); maxlat = [0.0]
def cli():
    fin = time.time() + DUR
    while time.time() < fin:
        t0 = time.time()
        try:
            r = urllib.request.urlopen(urllib.request.Request("http://127.0.0.1:8000/api/v1/pagos/proveedores", headers={"Authorization": "Bearer " + T}), timeout=30)
            b = r.read(); c = r.status; who = b'aportes-2' in b and 'aportes-2' or 'aportes'
        except urllib.error.HTTPError as e: c, who = e.code, '-'
        except Exception as e: c, who = 'ERR:' + type(e).__name__, '-'
        with lock:
            cnt[c] += 1; rep[who] += 1; maxlat[0] = max(maxlat[0], time.time() - t0)
        time.sleep(max(0, 0.08 - (time.time() - t0)))
th = [threading.Thread(target=cli) for _ in range(4)]; [t.start() for t in th]; [t.join() for t in th]
print(dict(cnt), dict(rep), "latmax=%.2fs" % maxlat[0], "5xx=%d" % sum(v for k, v in cnt.items() if isinstance(k, int) and k >= 500))
