# La siembra de operadores, con el servicio real

Todo es sintético y en memoria. PostgreSQL 16 con el esquema de la unión, Kafka con el canal `aportaya.identidad.revocacion` creado a mano (sin él, `identidad` rechaza toda sesión, y está bien), y `identidad` compilado de esa unión. `gmail.py` hace de Gmail: escucha en la puerta de la red de Docker, con un certificado propio que solo acepta el Java del ensayo, y guarda los correos en un archivo. **No sale ninguno.**

1. Arrancar `identidad` con `SPRING_PROFILES_ACTIVE=local`, `NOTIFICATION_EMAIL_PROVIDER=gmail_api` e `IDENTIDAD_SIEMBRA_OPERADORES=SUPER_ADMIN=…,ADMIN_PLATAFORMA=…`.
2. `python3 activar.py`: cada una abre su invitación, elige su clave y enrola su autenticador.
3. `python3 cruce.py`: cada una pide un alta, la otra la aprueba, y se le quita el cargo a la cuenta vieja.
