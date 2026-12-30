> **AVANCE: 14 / 14 — 100 %.** La CI tiene una falla en `entregas`, fuera de este lote.

# Reporte — novena tanda, identidad y datos

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-identidad-y-datos-20261230`
- Peldaño: `TESTED` en kyc, identidad, portal y app (pruebas dirigidas y CI sobre `10df72525`). Sin recorrido en un entorno vivo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1 | Queda registrado quién baja el padrón, aunque la descarga falle, sin datos de personas | `CU134DescargaDelPadronTest`, `DescargaDelPadronWebTest` | PASS |
| H2 | En producción una cuenta tiene un solo cargo, también con dos asignaciones a la vez | `CU08UnSoloCargoTest` | PASS |
| H3 | Borrado de identidad y kyc apagado: dos personas, reanudable, solo UPDATE, constancia sin datos | `BorradoDeDatosRepositorioTest` | PASS |
| H4.S1.M1 | Pedir el nivel completo; solo lo decide otra persona con permiso del documento; nace apagado | `CUNivelCompletoTest` (8), `UsuariosNivelCompletoWebTest` (4), módulo kyc | PASS (ver evidencia) |
| H4.S1.M2 | La aprobación sube `nivel_kyc` de una cuenta activa y nunca lo baja | `CUActivacionPorKycTest` (8) | PASS |
| H4.S1.M3 | La cola, la ficha y el archivo del portal dicen «Qué pide» | CI: f1, f2, f3, f4 | PASS |
| H4.S1.M4 | Entrada en la app y pantalla con cargando, datos, vacío y error | CI: análisis, pruebas, accesibilidad y goldens | PASS |
| H4.S1.M5 | Contrato kyc, catálogo, Postman, simulado, compose y `TEST.md` | `scripts/verificar_*.py` | ver `evidencia/verificadores.txt`: corrida local; `verificar_seguridad.py` salió en rojo por SQL concatenado en una prueba nueva, se
corrigió y la CI lo da en verde.
`evidencia/ci-10df72525.txt`: todos los trabajos en verde salvo `Corredores (parte 4 de 4)` (y su resumen «Los cinco corredores»):
```text
CU133ReintentoDeLaEntregaTest > limite: al sexto intento queda a la vista ... FAILED
    expected: 0.0 but was: NaN   (servicios/entregas, línea 89)
459 tests completed, 1 failed
```
Este lote no toca `entregas`, y ese mismo trabajo había pasado en la corrida anterior (`c311c9e41`): parece intermitente. No se
reintentó ni se tocó; es de quien lleve `entregas`.

## No cubierto
- Las pantallas nuevas (app y portal) no tienen capturas inspeccionadas: sin prueba visual.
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
