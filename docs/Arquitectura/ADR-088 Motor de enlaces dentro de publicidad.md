---
tags:
  - arquitectura
  - adr
  - publicidad
titulo: "ADR-088 — Motor de enlaces dentro de publicidad"
estado: propuesta
fecha: 2026-12-25
---

# ADR-088 — Motor de enlaces dentro de publicidad

> Pedido del usuario del 2026-12-25: un motor de links para compartir y medir, manejable por alguien que no es de
> sistemas. **Pendiente de confirmación**: el dominio, la lista permitida y quiénes administran y aprueban.

## Contexto

No había acortador ni página de enlaces. Lo parecido tiene otro propósito: la invitación a un grupo (`/g/…`) es una
credencial que da acceso, y el QR de cobro mueve dinero. Un enlace para compartir no hace ninguna de las dos cosas.

## Decisión

1. **Es un módulo de `publicidad`** (`bo.aportaya.publicidad.enlaces`, prefijo `/enlaces`), no un servicio. No cumple
   ninguna razón de la regla 98.7: lo opera la misma gente que las campañas, es material de promoción, no tiene otra
   cadencia y no mueve dinero ni guarda datos de personas.
2. **El QR lleva un código al azar, no el destino.** 58 bits: no se recorre en serie. El código no cambia nunca (R-ENL-01).
3. **Ningún destino se publica sin control.** Solo https a un dominio público. Un dominio exacto de
   `ENLACES_DOMINIOS_PERMITIDOS` se publica en el acto; cualquier otro lo aprueba otra persona (R-ENL-03), y mientras
   tanto sigue el destino anterior. La ruta pública recibe un código y nunca una dirección.
4. **La ruta pública usa el corte general de Kong, 100 por segundo y por IP**, no el de 10 de las rutas de ingreso y
   dinero: en un evento, cientos de teléfonos salen por la misma IP del operador móvil. Y 100 no ayuda a adivinar: con
   mil enlaces vivos, a ese ritmo se acierta uno cada 115.000 años en promedio. Quien recibe el corte ve una página que
   le pide probar de nuevo.
5. **302 con `no-store`, nunca 301.** Un navegador que guarda la redirección seguiría yendo al destino viejo.
6. **Compartir y escanear usan caminos distintos**, `/e/` y `/q/`: así se separan sin seguir a nadie.
7. **El dominio es `ENLACES_URL_BASE`.** Vacía, no hay dirección ni QR: imprimir con un dominio provisorio es un error
   que no se corrige después. Conviene decidirla antes de imprimir, porque cambiarla rompe lo impreso.
8. **El QR para imprimir se distingue del de cobro**: marco, título y «No sirve para pagar». La app no lo acepta como pago.

## Motivo

El valor del enlace es poder corregirlo después de imprimirlo, y ese mismo poder es el riesgo: un QR con nuestra marca,
ya repartido, que pasa a llevar a un sitio falso. Por eso el control está en el cambio de destino, donde una segunda
persona cuesta poco, y no en la redirección, que tiene que ser rápida. OWASP pide lo mismo: guardar los destinos en el
servidor y que el público mande solo un identificador.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Servicio nuevo | No cumple la regla 98.7; suma base, despliegue y guardia para tres tablas |
| Dentro de `notificaciones` | Entrega mensajes; no es dueño de lo que se promociona |
| Acortador de un tercero | El destino y las visitas saldrían del sistema (regla 90.2.4) y el QR impreso dependería de su continuidad |
| Reusar `/g/` | Mezclaría una credencial de grupo con material público |
| Subdominios heredan el permiso | Un subdominio abandonado o de otro equipo pasaría sin que nadie lo mire |

## Consecuencias

- `publicidad` es nivel N3, lo primero que se apaga en degradación: mientras esté apagado, los QR impresos no abren.
- **Condición para sumar un dominio a la lista:** que ese sitio no tenga una redirección abierta propia
  (`…/?ir=https://otro`). Si la tiene, nuestro enlace llevaría a cualquier lado sin que nadie lo mire, y desde acá no se
  puede detectar. Lo revisa quien administra la configuración.
- La lista permitida vive en la configuración. Sacar un dominio frena los cambios nuevos, no lo ya publicado: eso se pausa.
- Quien tiene los dos permisos igual no puede aprobar lo que propuso: se compara la persona, en el servicio y en la base.

## Cómo se verifica

- `DestinoDeEnlaceTest` (evasiones de OWASP), `CU185Test` y `CU185RechazosTest` con el rol `svc_publicidad`.
- Recorrido con servicio y base reales: crear, aprobar, abrir, cambiar el destino y volver a abrir el mismo código.
