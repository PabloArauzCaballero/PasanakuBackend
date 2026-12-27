---
tags:
  - arquitectura
  - adr
  - dinero
  - extracto
titulo: "ADR-097 — El extracto sale del libro y se comprueba sin decir de quién es"
estado: propuesta
fecha: 2026-12-25
---

# ADR-097 — El extracto sale del libro y se comprueba sin decir de quién es

> La persona baja su extracto en PDF o CSV, cerrado al centavo contra el libro. Quien lo recibe comprueba que es auténtico
> con un código, sin tener cuenta y sin enterarse de quién es ni cuánto dice.

## Contexto

CU-15 solo devolvía el saldo final. Además:

- exigía el cierre diario de la última fecha, que corre una persona: el día que nadie lo corría no había extracto;
- cortaba el día en hora UTC, así que un pago de las 21:00 aparecía al día siguiente;
- le restaba a un saldo pasado lo que está retenido hoy;
- sellaba el documento con un SHA-256 de datos que cualquiera conoce: quien falsificaba el papel calculaba el sello.

## Decisión

1. **El libro es `movimiento_billetera`**, inmutable y por persona; el mayor lleva el total de todas en `2.1.01`. El control
   diario compara los dos; el extracto no los mezcla.
2. **El saldo es disponible más retenido.** Una retención no es un movimiento. Si el período llega a hoy, el pie dice cuánto
   está retenido.
3. **Se emite si cierra**: el inicial más los movimientos da el final, el libro entero da el saldo que muestra la app, y
   nada contradice al cierre sellado de ese día. El cierre se mira si existe; no se exige. Se compara contra el libro **del
   momento en que corrió**, porque guarda ese saldo y no el de medianoche.
4. **Todo sale de una sola foto de la base** (`REPEATABLE READ`), sin bloquear la cuenta.
5. **El código es azar**, de 100 bits, y va escrito y en un QR. La base guarda su huella. En la dirección del QR va después
   del `#`, que el navegador no manda al servidor.
6. **La comprobación pública responde lo mínimo**: si es auténtico, cuándo se emitió y el período. Devuelve también la huella
   del archivo, para que el navegador diga si fue alterado sin subirlo.
7. **El archivo no se guarda.** Queda una constancia que no se edita (`estado_cuenta_billetera`, R-CTB-21). Bajar otra vez
   es emitir otro documento.
8. **`com.google.zxing:core` 3.5.4** dibuja el QR. Es Apache 2.0, no trae dependencias y no tiene avisos en OSV al
   2026-12-25. Hay una 3.6.0 publicada seis días antes: se prefiere la que lleva un año en uso. Ningún otro módulo del
   servidor genera un QR.

## Motivo

El extracto lo usa la persona para un trámite: si no cierra o no se puede comprobar, se entera cuando ya le costó algo. Y lo
ve gente que no conocemos, así que comprobarlo no puede contar nada de ella.

## Alternativas descartadas

- **Firmar el documento con la clave del servidor (HMAC o PAdES):** el tercero igual tendría que preguntarnos, o necesitaría
  un certificado reconocido que hoy no tenemos. El código al azar da lo mismo sin otra clave que cuidar.
- **Mostrar los saldos al comprobar:** serviría para detectar un papel retocado, pero le diría el saldo a cualquiera que
  encuentre el papel.
- **Guardar el PDF:** suma un depósito de datos financieros que proteger, para algo que se vuelve a generar.

## Consecuencias

- **Un papel retocado con un código verdadero se ve como auténtico.** La página lo dice y pide el archivo para comparar la
  huella. Quien solo tiene el papel puede confirmar el código y el período, no los importes.
- El extracto lleva el nombre del titular, y nada más de su identidad. Lo tiene `identidad`: se le pide al emitir, con la
  cuenta de servicio de núcleo y una ruta que solo devuelve el nombre, y queda en el documento y en su constancia. Si
  `identidad` no contesta en 2 segundos no se emite y se pide intentar más tarde (`AP-CU15-08`): nada de extractos sin
  nombre. La página que comprueba el código no lo muestra.
- Un PDF tiene hasta 100 páginas (ADR-098). Lo que no entra se rechaza y se sugiere pedirlo por mes o en CSV.

## Cómo se verifica

- `ExtractoTest` y `CodigoDeComprobacionTest`: la cuenta y el código, sin base.
- `CU15DescargarExtractoTest`: que cierre en el cambio de día, un mes vacío, con plata retenida y con 5000 movimientos.
- `CU15ComprobarExtractoTest`: quién puede bajarlo, el rastro y la comprobación, con el rol real de la base.
- `DibujanteDeQrZxingTest`: el QR se vuelve a leer y lleva solo el código.
- `NombreDelTitularPactoContratoTest`: el pedido a `identidad`, y qué pasa si rechaza, falla, tarda o habla de otra persona.
- `rechaza por R-CTB-21`: la base no admite una constancia incompleta.
