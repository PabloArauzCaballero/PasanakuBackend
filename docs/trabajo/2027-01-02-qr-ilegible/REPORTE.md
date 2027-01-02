# Reporte — el QR del extracto que no se lee

> **AVANCE: 1 / 2 — 50,0 %.** El arreglo está escrito; falta la CI.

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Peldaño: WRITTEN (el experimento, ejecutado en Actions)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Era un defecto real | `guiones/ExperimentoQr.java`, corrida 53261543674 | `evidencia/experimento.txt` |

Con el dibujo anterior, 459 de 100.000 QR (0,46 %) no los lee ZXing ni con una imagen perfecta, ni con TRY_HARDER, ni
más grandes. zbar leyó los 60 que se le pasaron y ZXing en modo de imagen pura también: el contenido está bien dibujado;
lo que falla es encontrar las esquinas del QR, confundidas por el patrón que deja la máscara elegida. En una foto
simulada (girada 7 grados y ampliada) no se leyeron 401 de esos 459, contra 7 de 500 sanos; con otra máscara se
leyeron los 459. Así que alguien con un lector basado en ZXing podía no poder leer su extracto.

Arreglo: si la matriz no se lee, se usa la primera máscara de las ocho que sí (en el experimento bastaron la 0 y la 1).

## A medias
### H1.S1.M2
- Qué anda: nada demostrado con el código nuevo.
- Qué no anda: sin verificar.
- Qué falta exactamente: la CI del PR en verde.
- Dónde quedó: rama claude/f1-qr-ilegible-20270102.

## Pendiente
ninguna

## Evidencia
```text
evidencia/rojo-ci-1304.txt  el rojo intermitente en el PR #1304, ajeno a ese PR; ese trabajo se relanzó una vez
evidencia/experimento.txt   semilla 20270102, 50.000 códigos por 2 formas, con los que fallaban
```

## No cubierto
Lectura con un teléfono real. Los QR que dibuja la app con `qr_flutter` no se midieron.

## Desvíos del plan
El experimento corrió en un flujo temporal de Actions que ya se quitó. La prueba de muchos códigos usa códigos
derivados de un resumen (el control de seguridad no admite `Random`) y va de a cien, dentro del plazo de cada prueba.

## Riesgos residuales
Los extractos ya descargados conservan el QR viejo; el código escrito sirve igual.

## Decisiones y ambigüedades
Solo el extracto usa este dibujante.
