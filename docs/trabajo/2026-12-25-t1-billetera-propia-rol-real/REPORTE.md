> **AVANCE: 6 / 6 — 100 %.**

# Reporte — La persona opera su propia billetera con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h6`
- Peldaño de evidencia alcanzado: `TESTED` (servicio entero por HTTP, PostgreSQL real y rol de producción; sin probar en TEST)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las tres operaciones fallan con el código de dev | `integrationTest --tests '*ConRolRealTest'` | 13 pruebas, 8 rojas |
| H1.S1.M2 | La persona libera su retención; nadie libera la ajena ni la de un retiro en curso | `--tests '*CU16CierreConRolReal*'` | verde |
| H1.S1.M3 | Pide el cierre de su billetera, y cada freno rechaza con su mensaje | el mismo comando | verde |
| H1.S1.M4 | Emite su extracto, también con saldo retenido | `--tests '*CU15ExtractoConRolReal*'` | 2 pruebas, 0 rojas |
| H1.S1.M6 | La persona solo suelta lo que apartó para invertir; con cualquier otro motivo, AP-CU13-05 | `--tests '*CU16CierreConRolReal*'` | verde; con el filtro anterior, 9 rojas |
| H1.S1.M5 | Sin regresiones | integración completa y `check` | 941 pruebas, 0 rojas, 0 salteadas; check verde |

**Causa.** El cierre diario, las retenciones, los bloqueos y las solicitudes de cierre solo los ve el sistema o el personal. El
código los consultaba con la sesión de la persona: veía las tablas vacías.

**Arreglo.** Primero se comprueba el titular. Después, consultas y escritura van como sistema en la misma transacción. En el
cierre el titular no se comprobaba en el código: lo hacía solo la política de fila. Ahora es explícito.

**Corrección de la revisión (R4).** La primera versión de este cambio pasaba el cierre a sistema sin decir QUÉ retenciones puede
soltar la persona: la política de fila lo impedía de casualidad. Ahora hay una lista de lo permitido, en el `WHERE` de la
escritura: solo `INVERSION_VOLUNTARIA`, y solo liberar. Es lo que usa el pacto con `inversiones`. Un motivo nuevo nace cerrado, y la
respuesta no dice por qué está retenido. Las pruebas viejas que cerraban una disputa con la sesión del titular ahora lo hacen
como sistema, que es quien la cierra; la que lo daba por permitido pasó a exigir el rechazo.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
código de dev:           [13 pruebas, 8 rojas]  AP-CU15-01 «No hay cierre diario» · AP-CU13-03 «Esa retencion no existe» · AP-INT-01
con el arreglo:          [941 pruebas, 0 rojas, 0 salteadas]
filtro anterior del cierre:  [22 pruebas, 9 rojas]
sabotaje, un freno que no ve su fila:  [9 pruebas, 4 rojas]
sabotaje, sin exigir titular:          [9 pruebas, 1 roja]
```

**Dinero (regla 91.6).**
1. Asientos: ninguna de las tres escribe en el mayor. Liberar una retención devuelve apartado a disponible, sin movimiento.
2. Repetición: el segundo pedido de cierre devuelve la misma solicitud y un solo evento. Liberar dos veces da AP-CU13-03 y el
   saldo no cambia.
3. Cuadre desde el libro (movimientos menos retenciones vigentes): 700,00 disponible y 300,00 retenido; después de liberar,
   1000,00 y 0,00. El extracto con 250,00 retenidos da 750,00, igual que el cierre del día.
4. Reversa: no aplica, no hay asiento que reversar.
5. Redondeo: no hay divisiones.

**Seguridad (regla 90.6).** Amenaza: operar o leer la billetera de otra persona ahora que la política no lo frena. Control:
titular antes de `comoSistema` en `CU13RetenerSaldo.cerrar`, `CU15EmitirExtracto.emitir` y `CU16CerrarBilletera.solicitar`. El
extracto que pide el personal sigue dejando su rastro de lectura.

- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se probó en TEST ni con la app.
- El resto de las pruebas de este servicio sigue corriendo con el dueño de la base.

## Desvíos del plan
- La microtarea M6 salió de la revisión de R4.
- El PLAN se escribió después del código, con la condición 115 como guía.

## Riesgos residuales
- La base no impone por sí misma quién suelta una retención, como sí lo hace con los retiros (R-BIL-38): lo impone la escritura.
- La solicitud de cierre queda registrada, pero ningún código de producción llama a `CU16CerrarBilletera.ejecutar`: la cuenta no
  llega a cerrarse sola. Ya era así.
- El extracto de un período pasado resta lo retenido HOY. Si la persona tiene saldo apartado, puede responder que no cuadra.
  Ya era así, y antes no se veía.

## Decisiones y ambigüedades
- En el cierre se exige titular estricto: alguien del personal no lo pide por otra persona. La ruta consulta las deudas de quien
  llama, así que con otra persona consultaría las deudas equivocadas.
