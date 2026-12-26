import json,sys,time,hmac,hashlib,struct,base64
time.sleep(31-time.time()%30); s=json.load(open(sys.argv[1]))['semilla']; h=hmac.new(base64.b32decode(s),struct.pack('>Q',int(time.time())//30),hashlib.sha1).digest(); o=h[-1]&15; print(f"{(struct.unpack('>I',h[o:o+4])[0]&0x7fffffff)%10**6:06d}")
