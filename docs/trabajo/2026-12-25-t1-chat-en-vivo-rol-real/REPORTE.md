> **AVANCE: 4 / 4 — 100 %.**

# Reporte — El chat en vivo funciona con el rol real de su servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h3`
- Peldaño de evidencia alcanzado: `TESTED` (PostgreSQL real, rol `svc_conversaciones` y socket levantado; sin probar en TEST)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El defecto se ve en las pruebas | `:servicios:conversaciones:integrationTest --tests '*CU153*'` con el código de dev | 15 rojas |
| H1.S1.M2 | Pedir boleto y marcar leído funcionan con el rol real | el mismo comando | 74 pruebas, 0 rojas |
| H1.S1.M3 | Ningún ajeno marca ni lee | `--tests '*CU153AccesoReal*'` | 15 verdes; sabotaje: 6 rojas |
| H1.S1.M4 | El socket de las pruebas usa el rol real | integración completa del servicio | 155 pruebas, 0 rojas, 0 salteadas |

**Causa.** `boleto_tiempo_real`, `participante_conversacion` y `preferencia_chat` solo admiten al sistema o a un rol
privilegiado. El código escribía con la sesión de la persona. Las pruebas pasaban porque corrían con el dueño de la base.

**Arreglo.** El mismo patrón que ya usa el resto del chat (`TransaccionDelChat`): primero se autoriza, después se escribe como
sistema dentro de la misma transacción. No se tocó ningún permiso ni política.

**`CU153ListarEventos` no cambió.** Lee `conversacion`, `evento_conversacion` y `mensaje_chat`, que no tienen política de fila.
Con el rol real ya funciona; elevarlo daría un privilegio que no usa.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
Del código de dev con el rol real, un ejemplo de cada clase:
```text
CU153BoletoTest    new row violates row-level security policy for table "boleto_tiempo_real"
CU153LecturaTest   ConversacionNoVisible
```
Con el arreglo y la suite entera:
```text
BUILD SUCCESSFUL in 2m 35s
[155 pruebas, 0 rojas, 0 salteadas]
```
Sin la comprobación previa de `CU153MarcarLectura` (sabotaje, ya deshecho):
```text
CU153AccesoRealRepositorioTest 15 pruebas, 6 rojas
SIN_RELACION · OPERADOR_DEL_BACKOFFICE · VENTAS_DEL_MISMO_SOCIO · ATENCION_DADO_DE_BAJA
ATENCION_DE_OTRO_SOCIO · CLIENTE_DE_OTRA_CONVERSACION
```
Seguridad (regla 90.6): amenaza, que un ajeno mueva la lectura de otros ahora que la política no lo frena. Control,
`CU153MarcarLectura.aplicar` comprueba el lado antes de escribir y escribe solo la fila de quien llama. El boleto sale siempre a
nombre del usuario del token. Riesgo residual: una operación nueva que escriba como sistema sin comprobar antes.

- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se probó en TEST ni con la app.
- El resto del chat (enviar, reaccionar, carpetas, bloqueos y denuncias) sigue probado con el dueño: va en un cambio aparte.

## Desvíos del plan
- El PLAN se escribió después del arreglo, con el pedido de la condición 109 como guía.
- El pedido nombraba tres operaciones; se cambiaron dos (ver `CU153ListarEventos`).

## Riesgos residuales
- Los dobles de L1 leen con el dueño a propósito, para no tapar ni prestar permisos. El acceso de verdad se prueba aparte.

## Decisiones y ambigüedades
- No elevar la lectura de eventos. A confirmar por R4.
