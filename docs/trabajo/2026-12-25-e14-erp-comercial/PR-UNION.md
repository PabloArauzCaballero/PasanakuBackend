<!-- Texto del PR de claude/e14-union-erp-20261225 contra dev. Título: feat(erp): compras, pagos, cobros y cierre con su asiento en el libro [skip ci] -->
El ERP comercial, en una sola unión: cada compra, pago, cobro y anulación se asienta en el libro sola, y ningún paso de dinero lo completa una persona sin otra.

Reemplaza a #1074, #1013, #1029 y #1018.

**Qué cambia**
- **Compras:** una persona carga la factura, otra la aprueba y otra la paga. El pago lleva su comprobante, sin repetir y nunca en efectivo. Por ahora, sólo bolivianos.
- **Cobros:** quien abre una cuenta por cobrar no registra su cobro. Cada factura de publicidad abre la suya, una sola vez.
- **Anulaciones:** una factura, un pago, una cuenta o un cobro se anula con motivo y entre dos personas. Nada se borra y el libro hace el contra-asiento.
- **Cierre de mes:** en tres pasos. El mes deja de recibir asientos, se leen sus totales y se sellan.
- **Presupuesto y estados financieros:** los estados dicen si son provisorios o definitivos; los generados se listan y se descargan.
- **Pagos y cobros por ambiente:** el servidor dice si están habilitados. El CI falla si no coincide con la lista de Kong.

**Contratos:** erp 1.2.0, nucleo-financiero 3.27.0, publicidad 4.2.0.

**Probado sobre 7f590752d:** `erp`, `nucleo-financiero` y `publicidad` con base real y el rol de cada servicio, 0 fallas; esquema aplicado dos veces; humo de la base 186 OK, 0 fallas; controles de Python del CI; lint y pruebas de pantalla.

**Revisión:** R7 (dinero, contratos y base) y R6 (permisos y pantalla) sobre 7f590752d. R5 aprobó su parte sobre e754bb290.

**Sin probar:** la app móvil, los E2E del CI y los servicios reales juntos después de unir.

**Límites:** el comprobante de un pago anulado todavía no se puede volver a usar. La segunda aprobación de compras grandes va en un PR posterior.

Detalle en la rama `claude/e14-erp-comercial-20261225`, `docs/trabajo/2026-12-25-e14-erp-comercial/REPORTE.md`.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_017i5ct9J7kjzgVV3skmQkUV
