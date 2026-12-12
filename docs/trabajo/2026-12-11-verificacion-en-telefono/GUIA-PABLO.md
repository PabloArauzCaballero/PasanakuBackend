# Guía para probar en tu teléfono (Pablo)

Lo que el emulador y el simulador no prueban: tu cara, la cámara, Face ID, TestFlight, un Android de gama
media y abrir enlaces desde WhatsApp. Son 10 pasos, unos 25 minutos. Hacelos con la versión que te paso al
terminar el tren 9 (APK 77 y TestFlight nuevo). Con la versión 76, los retiros no funcionan.

Antes de empezar:
- Usá una cuenta de prueba nueva, no la de una persona real.
- Hacé capturas solo si te lo pide un paso. Mandámelas por el chat; no las subas a GitHub.
- Si algo falla, anotá el número de paso y qué ves. No hace falta más.

## iPhone (TestFlight)

1. **Instalar.** Abrí TestFlight, instalá AportaYa y abrila.
   - **Bien:** ves la portada, sin un cartel rojo de bloqueo.
2. **Face ID.** Entrá con tu cuenta de prueba y activá «Entrar con Face ID» en Perfil. Cerrá la app del todo
   y volvé a abrirla.
   - **Bien:** pide Face ID y entra. Si tapás la cámara, no entra y te ofrece la contraseña.
3. **Enlace de grupo.** Desde otro teléfono, mandate por WhatsApp un enlace de invitación (`/g/...`) y tocalo.
   - **Bien:** se abre la app directo en el grupo, no el navegador.
4. **Retiro.** Retirá Bs 10. La app te pide el código de tu segundo factor y después confirma el retiro.
   - **Bien:** aparece «Tu retiro quedó instruido» y el saldo retenido baja.

## Android (APK, mejor un teléfono de gama media)

5. **Instalar.** Instalá el APK y abrila.
   - **Bien:** abre en menos de 3 segundos, sin pantalla en negro.
6. **Alta con tu cara.** Hacé un alta nueva: foto del carnet de los dos lados, selfie y los gestos de la
   prueba de vida (mirar al frente, girar a la izquierda, girar a la derecha).
   - **Bien:** la silueta te guía y la app no se traba. Mandame una captura de la pantalla final.
7. **Escanear un QR.** Desde «Pasanaku → Escanear», apuntá al QR de un grupo que se vea en otra pantalla.
   - **Bien:** el marco reconoce el QR y te ofrece unirte.
8. **Compartir.** En un grupo tocá «Compartir» y elegí WhatsApp y después SMS.
   - **Bien:** abre WhatsApp con el mensaje armado y el SMS con el número.
9. **Pantalla.** Con la app abierta, apagá y prendé la pantalla y tocá un botón.
   - **Bien:** responde sin reiniciarse.
10. **Fluidez.** Deslizá Inicio arriba y abajo durante 10 segundos.
    - **Bien:** se mueve fluido, sin saltos que se noten.

Cuando termines, decime «guía hecha» y el número de cada paso que falló. Yo cierro las filas con lo que me
pases.

## GitHub (5 minutos, no es urgente)

No hay ningún secreto en juego: solo libera espacio de capturas viejas. Entrá a https://support.github.com/contact
con tu cuenta y pegá este texto:

> Subject: Remove cached objects after history rewrite — PabloArauzCaballero/PasanakuBackend
>
> We rewrote the history of this repository with git filter-repo to remove binary screenshots (no secrets
> involved) and force-pushed all branches and tags on 2026-12-08. Old objects are still referenced by pull
> request refs. Could you please run a garbage collection and remove the cached views and dereferenced objects,
> so the repository size reflects the rewritten history?

Pasame el número de ticket que te responden.
