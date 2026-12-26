from flujo import *
import pickle
K='Clave-de-Ensayo-7391-larga'
a=activar('ap@ensayo.example',K);s=activar('sa@ensayo.example',K)
r=ver('entra ADMIN_PLATAFORMA',entrar('ap@ensayo.example',K,a));x=ver('entra SUPER_ADMIN sin codigo de correo',entrar('sa@ensayo.example',K,s))
pickle.dump({'K':K,'a':a,'s':s,'ta':(r[1] or {}).get('tokenAcceso')},open('e.pkl','wb'))
print([c['asunto'] for c in correos('sa@ensayo.example')])
