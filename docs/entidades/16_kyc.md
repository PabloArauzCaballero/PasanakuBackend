# Módulo 16 — KYC y expediente de identidad

Entidades propias del servicio `kyc`. `documento_identidad` y `verificacion_kyc` se describen en
[01_identidad_usuarios.md](./01_identidad_usuarios.md) (vienen del módulo 01, H4.S3.M3).

---

### `FotoExpediente` / `foto_expediente`

**Qué es.** Cada foto que una persona sube a su expediente de identidad (anverso, reverso, selfie o
perfiles de la prueba de vida): la clave del objeto guardado, su hash y la verificación sobre la que se
capturó. Es una fila que se agrega y no se toca.

**Para qué sirve (negocio).** La evidencia sobre la que un revisor aprobó o rechazó no puede cambiar
después de la decisión. Aceptar una foto solo mientras la verificación está abierta, y guardar cada una
como fila nueva, deja la historia completa: una recaptura abre una verificación nueva y la anterior
conserva sus fotos intactas.

**Por qué debe existir.** Sin filas de evidencia propias, reemplazar una foto pisaba la anterior sin
rastro: no se podía demostrar sobre qué se aprobó una cuenta ni responder una disputa legal. Es
*append-only* (trigger y permisos revocados al rol del servicio), no una convención del código.
