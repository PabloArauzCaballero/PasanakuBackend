"""Una clave RSA sintetica en formato JWK, para el entorno descartable del ensayo. Sale por stdout."""
import base64, json
from cryptography.hazmat.primitives.asymmetric import rsa

k = rsa.generate_private_key(public_exponent=65537, key_size=2048).private_numbers()
b = lambda n: base64.urlsafe_b64encode(n.to_bytes((n.bit_length() + 7) // 8, "big")).decode().rstrip("=")
print(json.dumps({"kty": "RSA", "use": "sig", "alg": "RS256", "kid": "ensayo-d1", "n": b(k.public_numbers.n), "e": b(k.public_numbers.e),
                  "d": b(k.d), "p": b(k.p), "q": b(k.q), "dp": b(k.dmp1), "dq": b(k.dmq1), "qi": b(k.iqmp)}, separators=(",", ":")))
