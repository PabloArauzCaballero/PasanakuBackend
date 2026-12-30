> **AVANCE: 12 / 14 — 85,7 %.**

# Reporte — novena tanda, identidad y datos

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-identidad-y-datos-20261230`
- Peldaño: backend `TESTED` (pruebas dirigidas); portal y app `WRITTEN` hasta que corra la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1 | Queda registrado quién baja el padrón, aunque la descarga falle, sin datos de personas | `CU134DescargaDelPadronTest`, `DescargaDelPadronWebTest` | PASS |
| H2 | En producción una cuenta tiene un solo cargo, también con dos asignaciones a la vez | `CU08UnSoloCargoTest` | PASS |
| H3 | Borrado de identidad y kyc apagado: dos personas, reanudable, solo UPDATE, constancia sin datos | `BorradoDeDatosRepositorioTest` | PASS |
| H4.S1.M1 | Pedir el nivel completo; solo lo decide otra persona con permiso del documento; nace apagado | `CUNivelCompletoTest` (8), `UsuariosNivelCompletoWebTest` (4), módulo kyc | PASS (ver evidencia) |
| H4.S1.M2 | La aprobación sube `nivel_kyc` de una cuenta activa y nunca lo baja | `CUActivacionPorKycTest` (8) | PASS |
| H4.S1.M5 | Contrato kyc, catálogo, Postman, simulado, compose y `TEST.md` | `scripts/verificar_*.py` | ver `evidencia/verificadores.txt` |

## A medias
### H4.S1.M3 — Portal
- Qué anda: cola, ficha y archivo exportado dicen «Qué pide»; `yarn lint` pasó.
- Qué no anda: sin prueba en verde. La corrida local falló al compilar por clientes Angular generados en paralelo, que se pisan entre servicios (`--no-parallel`).
- Qué falta exactamente: que la CI corra las pruebas y el typecheck del portal.
- Dónde quedó: `apps/backoffice/src/app/rutas/cumplimiento/`.

### H4.S1.M4 — App
- Qué anda: entrada en la tarjeta de identidad y pantalla con cargando, datos, vacío y error, escritas con su prueba.
- Qué no anda: la prueba no llegó a ejecutarse (clientes Dart locales sin generar).
- Qué falta exactamente: CI en verde (analyze, pruebas y goldens) y mirar las capturas.
- Dónde quedó: `apps/movil/lib/pantallas/identidad/`. Sin prueba visual.

## Pendiente
ninguna microtarea sin empezar. El borrado no tiene quién lo dispare: ver «No cubierto».

## Evidencia
```text
kyc: integrationTest 102/0 · webTest 124/0 · test 28/0 · contractTest 15/0 (BUILD SUCCESSFUL)
CUNivelCompletoTest tests="8" skipped="0" failures="0"
CUActivacionPorKycTest tests="8" skipped="0" failures="0"
```
`evidencia/verificadores.txt`: esa corrida marcó `verificar_seguridad.py` en rojo por SQL concatenado en una prueba nueva; se corrigió y
al repetirlo no dio fallas. La prueba corregida se vuelve a correr en la CI.

## No cubierto
- Kafka y Docker: el recorrido kyc → identidad corre solo en la CI.
- `verificar_rol_real.py` no se repitió después del nivel completo (no hay tablas ni permisos de base nuevos).
- El diagnóstico de cuentas con dos cargos no se corrió en ningún servidor.
- Que TEST arranque con un perfil de prueba (de eso depende que allí se permitan dos cargos) no se comprobó en el servidor.
- El borrado no tiene ruta ni orden: faltan la orden con dos personas en `auditoria`, las respuestas de los demás servicios y el
  borrado de todas las versiones de un archivo en plataforma. Contrato en `docs/operacion/borrado-de-datos-identidad-y-kyc.md`.

## Desvíos del plan
- Se sumó H4 por decisión del dueño, antes de H3 en el orden pedido; H3 ya estaba cerrado cuando llegó.
- Archivos compartidos tocados: pactos kyc–identidad, `eventos-sin-oyente.json`, catálogo de operaciones, Postman, simulado y compose.

## Riesgos residuales
- **Cumplimiento puede frenar salidas.** `ConsumidorDeVerificacionesKafka` trata cada aprobación de una persona cuya primera
  aprobación es posterior al control como un alta: aprobar el nivel completo la frenaría hasta volver a cribarla. Es de la rama de
  cumplimiento; no se tocó. Hay que revisarlo antes de encender.
- Subir a `COMPLETO` cambia los umbrales de vigilancia (`umbral_operativo`, BOB): saldo 2000→50000, recarga y retiro por operación
  1000→20000, transferencias por día 500→10000, efectivo por día 700→7000. Según la semilla solo vigilan; los topes que rechazan
  (`limite_operativo_billetera`) dependen de la debida diligencia y esto no la cambia. También habilita al representante de un negocio.
- Una aprobación que llega con la cuenta no activa no sube el nivel después.
- La descarga interna del personal no deja el mismo resumen que la del padrón.

## Decisiones y ambigüedades
| Pregunta | A quién | Recomendación |
|---|---|---|
| ¿Qué se exige para el nivel completo? Hoy: identidad aprobada y vigente más prueba de vida nueva; nada define más | Cumplimiento | Definirlo antes de encender |
| ¿Cuándo encender `KYC_NIVEL_COMPLETO_HABILITADO`? Apagado, no se aprueba ningún negocio nuevo | dueño | Cuando Cumplimiento confirme requisitos y el freno de arriba |
| Datos marcados FRENADO en el inventario del borrado: ¿cuánto se conservan? | asesoría legal | No borrar hasta tener plazo con fuente |
