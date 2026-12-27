> **AVANCE: 18 / 18 — 100 %.**

# Reporte — Plataforma: avisos en orden, identidad con su rol real y cuentas del almacén

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-plataforma-20261227`, desde `59570f1f7`
- Peldaño: `TESTED` en las tres piezas, con PostgreSQL, Kafka y MinIO reales. Nada se desplegó ni se tocó el entorno TEST.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1–M5 | Los avisos de un caso salen en orden y el que no sale no se pierde (#1154), en `7aa0e5b16` | `:plataforma:comun-mensajeria:check` y ensayo del esquema sobre una base anterior | PASS · [evidencia](./evidencia/1154-avisos-en-orden.txt) |
| H2.S1.M1–M3 | Las pruebas de integración de identidad entran con `svc_identidad` (#1110), en `ae6f9c2f4` | `:servicios:identidad:check` con sus cuatro corredores | PASS, 1.366 pruebas · [evidencia](./evidencia/1110-rol-real.txt) |
| H3.S1.M1–M5 | Cada servicio entra al almacén con su cuenta y solo alcanza sus carpetas (#1100), en `1e91b9cfa` | `probar_cuentas_del_almacen.sh`, `probar_reconstruir.sh`, suites de kyc, publicidad y conversaciones | PASS, 29 comprobaciones y 1.695 pruebas · [evidencia](./evidencia/1100-cuentas-del-almacen.txt) |
| H4.S1.M1 | Los 17 `scripts/verificar_*.py` y lo generado al día | `verificar_*.py`, `regenerar.sh --rapido` | PASS |
| H4.S1.M2 | Este reporte | — | — |
| H5.S1.M1 | `dev` `4d162bbba` unida; no cambió ningún archivo | `git merge-base --is-ancestor` | PASS, en `55e6ee826` |
| H5.S1.M2 | El ensayo de alarmas pasa entero; ninguna alarma se tocó | `ensayo_alarmas.sh` | PASS, en `83d8ce653` · [evidencia](./evidencia/h5-ensayo-de-alarmas.txt) |
| H5.S1.M3 | Vuelta atrás con avisos apartados, ensayada y escrita en `despliegue/TEST.md` | `probar_vuelta_atras_con_apartados.sh` | PASS, 22 comprobaciones · [evidencia](./evidencia/h5-vuelta-atras.txt) |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Orden de despliegue
1. **Guion del servidor.** Instalar el `reconstruir-si-cambio.sh` de esta rama: es el que frena si faltan las variables nuevas.
2. **Cuentas del almacén**, con todo andando: `cuentas-del-almacen.sh crear` y después `comprobar`, que tiene que decir SEGUIR.
   No corta nada: lo que corre sigue con la cuenta principal.
3. **Ocho variables en Coolify**, con los valores que dejó el paso anterior, y borrar ese archivo:
   `KYC_ARCHIVOS_USUARIO`, `KYC_ARCHIVOS_CLAVE`, `IDENTIDAD_ARCHIVOS_USUARIO`, `IDENTIDAD_ARCHIVOS_CLAVE`,
   `CONVERSACIONES_ARCHIVOS_USUARIO`, `CONVERSACIONES_ARCHIVOS_CLAVE`, `PUBLICIDAD_ARCHIVOS_USUARIO`, `PUBLICIDAD_ARCHIVOS_CLAVE`.
   `ARCHIVOS_USUARIO` y `ARCHIVOS_CLAVE` se quedan: son las del contenedor del almacén.
4. **Esquema**, antes que los servicios: `aplicar-esquema.sh` crea los índices de la cola sin frenar las escrituras. Lo hace el
   autodespliegue.
5. **Servicios.** El orden por caso queda garantizado cuando ya no corre ninguna réplica anterior.

Para volver atrás: el código anterior lee y guarda con la cuenta principal, sin tocar nada. En la cola, si alguien apartó un aviso,
primero se lo devuelve con `VOLVER`, que solo existe en la imagen nueva: el paso está en `despliegue/TEST.md`.

## No cubierto
- La versión de MinIO del servidor (2025-09-07): su imagen no se pudo descargar. Se usó la del 2025-07-23.
- La clave principal del almacén, si tiene `:`, no la admite `mc`: el guion para sin cambiar nada.
- En la vuelta atrás, que el código anterior publique el aviso devuelto: se comprobó que queda en espera y primero, no su salida.
- El comando de ALR-54 dentro del servidor: se corrió el mismo proceso con el jar del servicio, no con su contenedor.
- El orden entre avisos de distinto tipo del lado de quien recibe: hay un tópico por tipo.
- `regenerar.sh` completo: no cambió ningún OpenAPI, así que se corrió el modo rápido.
- Con perfil `local` o `test` el servicio no comprueba su cuenta al arrancar; ahí el control es `comprobar`.

## Desvíos del plan
- Los commits se trajeron como el cambio total de cada PR, resuelto sobre la base, y no uno por uno: chocaban entre sí.
- **#1100:** la base guarda las imágenes de anuncios en `publicidad/`, una carpeta que el PR no conocía. Se sumó a la cuenta de
  publicidad, con una prueba que falla si el servicio guarda en una carpeta sin declarar.
- **#1100:** se agregó `probar_cuentas_del_almacen.sh`, que ensaya el paso con archivos guardados de antes.
- **#1110:** once pruebas de la base preparaban datos con la conexión equivocada; se corrigió la preparación. Cinco nombres de
  prueba pasaron a la forma `rls: …`, porque no son criterios de la bóveda. El tope solo se bajó en identidad.
- **#1154:** la alarma ALR-54 recibió destinatario y permiso de lectura por columnas, como las demás de la base.

## Riesgos residuales
- Mientras convivan réplicas viejas y nuevas, una vieja puede adelantar un aviso.
- Un aviso que tomó un proceso que murió retiene a los de su caso hasta 5 minutos.
- En un entorno recién creado suenan ALR-06, ALR-25 y ALR-28 hasta que el personal confirma su correo, se carga la cotización y corre
  el control de saldos. Es lo que dicen sus reglas; el ensayo ahora lo comprueba.
- `claude/s6-archivos-20261226` (`c7240c12b`) se unió en un ensayo sin choques. Las dos ramas tocan `TEST.md`, el compose,
  `generar_compose.py` y el `application.yml` de identidad, kyc y publicidad. No se corrieron las pruebas de Java de la unión.
  Después de unirlas, rehacer lo generado.

## Decisiones y ambigüedades
| Pregunta | Qué se tomó | A quién confirmar |
|---|---|---|
| ¿`publicidad` conserva `paginas-de-enlaces/`, que la base todavía no usa? | Sí, como estaba en el PR | Quien coordina |
| ¿Quiénes son las dos personas que pueden apartar un aviso? | El código pide dos distintas; no se nombró a nadie | Pablo |
| ¿Quién borra archivos cuando vence la retención? | Ninguna cuenta de servicio puede; hoy nadie lo hace | Pablo |
