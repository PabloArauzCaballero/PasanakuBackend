> **AVANCE: 8 / 8 — 100 %.**

# Reporte — El detalle del integrante responde, y ninguna lectura corre sin transacción (condición 210)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h23`
- Peldaño: servidor `VERIFIED` (servicios reales); app `TESTED` con capturas miradas (no se abrió contra el servidor real). Sin CI todavía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La reputación de un compañero responde 200, sin el puntaje exacto | `:servicios:transparencia:integrationTest --tests '*PerfilEnGrupo*'` | PASS |
| H1.S1.M2 | El teléfono funciona y queda apagado: 403, sin preguntar ni leer | `:servicios:identidad:integrationTest --tests '*ContactoEnGrupo*'` | PASS |
| H1.S1.M3 | Solo ven y muestran datos quienes ya firmaron | `:servicios:grupos:integrationTest --tests '*PertenenciaCompartida*'` | PASS |
| H1.S1.M4 | La app dice que el teléfono no se comparte y muestra la reputación | pruebas de la pantalla, `test:a11y`, `test:goldens` | PASS (8, 32 y 510) |
| H1.S1.M5 | Recorrido con los servicios reales, apagado y encendido | [servicios-reales.txt](./evidencia/servicios-reales.txt) | PASS |
| H2.S1.M1 | La regla señala las dos rutas rotas y ninguna otra, en 17 servicios | `test --tests '*ArquitecturaTest'`, [regla.txt](./evidencia/regla.txt) | PASS |
| H2.S1.M2 | Ningún servicio se queda sin la regla, tampoco uno nuevo | `:plataforma:comun-pruebas:contractTest` | PASS |
| H2.S1.M3 | El mensaje interno ya no le llega a la persona | `:plataforma:comun-datos:test` | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro del alcance. Queda abierta la decisión del dueño (abajo).

## Evidencia
```text
identidad, transparencia, grupos, comun-pruebas, comun-datos (test, webTest, contractTest, integrationTest, check):
  2766 pruebas, 1 roja: la matriz de autorizacion declaraba el chequeo viejo de «mismo grupo». Actualizada al nuevo, que es mas
  estricto; comun-pruebas repetido entero: BUILD SUCCESSFUL.
8 sabotajes, 8 en rojo: telefono sin transaccion · reputacion sin transaccion · interruptor ignorado · no se pregunta a grupos ·
  sin firmar tambien ve · solo firma quien pregunta · mensaje interno a la vista · un servicio sin la regla
app, test:front: 2331 verdes y 1 roja (la prueba nueva buscaba una etiqueta que la pantalla no tiene; corregida, 8/8 en su archivo)
scripts/antes_de_subir.sh: Listo para subir
```
- Capturas: 6 miradas (360, 768 y 1280 × claro y oscuro). No se versionan ni están publicadas todavía.

## Seguridad
- Amenaza: que arreglar la ruta empiece a mostrar un teléfono que nadie aceptó mostrar, o a quien no corresponde.
- Control: `ConsultarContactoEnGrupo` (interruptor, antes que nada) y `ConsultarDetalleDelGrupo.comparten` (los dos firmaron).
- Prueba negativa: quien no es del grupo, quien se fue, quien fue expulsado y quien no firmó reciben 403, en las dos direcciones, también
  con el interruptor encendido. Con él encendido, cada lectura deja su rastro; apagado, ninguno.
- Riesgo residual: con el grupo terminado, sus integrantes siguen contando como «mismo grupo».

## No cubierto
- La app contra el servidor real (la abre E8). `test:front` no se repitió entero tras corregir la prueba: solo su archivo.
- Las suites completas de los otros 14 servicios: ahí solo cambió `ArquitecturaTest`, que sí corrió.
- La regla no ve un método que nadie llama, ni un bloque ajeno escrito en el mismo método que abre la transacción.
- Las acciones (POST) que toca quien usa la app se leyeron en el barrido, **no se ejecutaron**.

## Desvíos del plan
- La prueba de la regla está en `contractTest`: en `test` superaba los 5 s con la máquina cargada, y `testBarrido` no cuenta para cobertura.

## Riesgos residuales
- `SinTransaccion` deja de ser `ErrorDeDominio`: donde antes salía 422 ahora sale 500 sin detalle. La regla evita llegar ahí.

## Decisiones y ambigüedades
- **DECISION_REQUIRED (dueño):** con qué permiso se muestra el teléfono. A) una frase en el reglamento y la política, y lo ven quienes
  firmaron ese texto; B) cada persona lo activa; C) no se muestra. Mientras tanto, `CONTACTO_EN_GRUPO_HABILITADO` no se carga en ningún
  entorno.
- Supuesto a confirmar por el dueño: SUSPENDIDO y EN_MORA siguen siendo integrantes, porque firmaron y no se fueron.
