> **AVANCE: 3/4 — 75,0 %.**

# Reporte — matriz contra la pila, admisión humana en la app y captura intermitente

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-matriz-20270102`
- Peldaño: `TESTED` por área; la corrida completa de la CI es la del PR.

## Completado
| ID | Qué se logró | Comprobación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con admisión humana obligatoria, el organizador ve «Recomendar / No recomendar» y quién decide; con la recomendación enviada no hay botones | prueba de widget y `CU68AdmisionTest` en Actions | 7/7 (53290934592) y verde (53292652403) |
| H1.S1.M2 | Guiones de avisos, calificar, backoffice, traspaso y recarga en revisión | flujo temporal sobre la pila de `ciclo_central_stack.sh` | 21 + 15 + 8 + 6 + 6 = 56 de 56 (53288598982) |

| H1.S1.M4 | PR #1314 a `dev` con la CI en verde, ya fusionado | `gh run view 53298124971` | success, SHA `69f2713a3b` |

## Defectos encontrados
1. **La app ofrecía «Aceptar» y «Rechazar» que fallaban siempre** con admisión humana obligatoria (AP-CU68-15 para las
   dos). Corregido: la lista de solicitudes dice quién decide (`grupos` 4.3.0) y la app manda la propuesta.
2. **Quitar el mismo acceso dos veces a la vez:** las dos respuestas decían que lo habían quitado
   (`yaEstabaRevocada=false`). En la base quedaba una sola revocación. Corregido, con `CU08RevocacionConcurrenteTest`.

## A medias
### H1.S1.M3 — captura intermitente
- Qué anda: el experimento corrió entero: con el renderizador frenado 20 veces, 0 fallas en 250 sin esperar y 0 en 250
  esperando dos cuadros (`guiones/captura_carrera.cjs`, corrida 53288598982).
- Qué no anda: la causa sigue sin demostrarse.
- Descartado: que un renderizador lento alcance para provocarla. Antes: carga en el corredor (seis corredores, 14.000
  capturas por variante: una sola falla, sin carga).
- Qué guarda la CI cuando vuelva a pasar: traza, captura y contexto del e2e (`web-e2e-reporte`) y, desde este cambio, lo
  que Chromium escribe por su salida de errores (`DEBUG=pw:browser` en el paso f5).
- Dónde quedó: las cinco filas siguen A MEDIAS.

## Pendiente
Ninguna.

## Matriz: propuesta para el criterio (no lo cambié)
Hoy pide cero «sin probar». Tres motivos no se pueden cumplir en la pila de Actions: correo o teléfono reales, alertas y
Grafana. Recomiendo: «ninguna casilla de dinero o identidad en “sin probar” entre las que la pila puede levantar; las
demás dicen “no se puede en la pila”, con el motivo y dónde se comprueban (TEST)». Quedaría una de trabajo (la recarga en revisión
se vio después en el emulador, corrida 53304381364): el reverso de una cuota pagada por QR (`cuota_por_qr.py` ya paga por QR; falta encenderlo
en la pila). El acuerdo por Kafka pide publicar el evento a mano contra `garantia`.

## Evidencia
Corridas de Actions citadas arriba. Los guiones usan cuentas y plata sintéticas de la base desechable; nunca TEST.

### Corridas en rojo, y por qué
- **53288598982 y 53290934592 figuran fallidas en conjunto.** El trabajo que se cita de cada una pasó (la matriz y la
  captura en la primera; la app en la segunda); en la primera falló el formato y en la segunda la generación de jOOQ
  del trabajo de pruebas, que no tenía base.
- **53293559970 (primera corrida completa del PR):** falló el verificador de criterios por los nombres de dos pruebas
  nuevas (corregido) y `CU04SinEnumeracionTest` (49,2 ms contra un margen de 39,1). Clase: `ENVIRONMENT`, con **causa
  inferida**: no se tocó el ingreso y pasó en la corrida siguiente; no se reprodujo.

### Propuesta para `CU04SinEnumeracionTest` (sin aplicar)
Promedia 6 mediciones por lado: una sola atípica mueve la media. Recomiendo comparar la **mediana** de 21 pares,
alternando quién va primero en cada par, con el mismo margen del 50 % y sin reintentos. Sigue detectando lo que
protege (sin señuelo, el inexistente tarda casi cero en todas las mediciones) y el ruido de unas pocas no decide. Costo:
unos segundos más. El nombre de la prueba dice «tiempo medio»: el criterio de la bóveda habría que ajustarlo igual.

## No cubierto
- La pantalla real de la recomendación contra la pila; el backoffice resolviéndola en este recorrido.
- En la recarga en revisión el registro pendiente se pone a mano: no se ejercita cómo llega a crearse.
- Los guiones quedan sin flujo que los corra: el temporal se quitó. Se corren con
  `bash despliegue/ensayos/ciclo_central_stack.sh` y `guiones/correr.sh`; el experimento de captura, con el
  trabajo que está en el historial del flujo temporal (`git log -- .github/workflows/matriz-pila.yml`).

## Desvíos del plan
El flujo temporal tuvo cuatro corridas: la primera encontró el defecto 2 y dos nombres de tabla mal en los guiones.

## Riesgos residuales
Una app vieja sigue mostrando «Aceptar»; ve el mensaje claro de AP-CU68-15.

## Decisiones y ambigüedades
- La recomendación usa un motivo fijo («El organizador recomienda aceptar / no aceptar»), como ya hacía el rechazo. Si el
  equipo necesita que el organizador escriba el porqué, falta un campo: a confirmar con el dueño.
