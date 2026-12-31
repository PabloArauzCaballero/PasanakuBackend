import re
rx=re.compile(r"spring_security_.*|kafka_consumer_(commit|connection|coordinator|failed|incoming|io|network|outgoing|poll|reauth|request|response|select|successful|time).*|kafka_consumer_fetch_manager_(bytes|fetch|records_consumed|records_lead|records_per).*|kafka_app_info.*|.*_active_milliseconds_(bucket|count|sum)|tomcat_.*|jvm_(buffer|classes|compilation)_.*|hikaricp_connections_(acquire|creation|usage)_milliseconds_bucket")
def names(f): return {re.split(r'[{ ]',l)[0] for l in open(f) if l.strip() and l[0]!='#'}
a,b=names('antes.prom'),names('filtro.prom')
ka={n for n in a if not rx.fullmatch(n)}; kb={n for n in b if not rx.fullmatch(n)}
print('antes guarda',len(ka),'con filtro guarda',len(kb),'perdidas',sorted(ka-kb),'nuevas',sorted(kb-ka))
print('quedan en el recolector y Prometheus descarta',sorted(n for n in b if rx.fullmatch(n))[:8])
