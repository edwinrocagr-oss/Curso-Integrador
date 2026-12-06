# CaféGest 2.1 — experiencia de caja y venta

Sin nuevas dependencias Maven. Conservar configuración PostgreSQL en application.properties o archivo local opcional. Hacer respaldo antes de iniciar; Database.init añade ventas.recibido sin borrar datos. Las ventas históricas sin recibido no muestran vuelto inventado.

## Flujo
- CAJERO sin turno abierto: tras credenciales válidas debe registrar fondo inicial (puede ser cero) o cancelar y volver al login. Si tiene turno abierto, continúa el mismo turno. ADMIN abre caja al acceder al punto de venta si desea vender.
- Caja: estado visible, apertura y cierre separados. Cerrar turno como CAJERO devuelve al login. Cerrar sesión sin cerrar caja conserva el turno tras confirmación.
- Venta: selección visual Efectivo/Tarjeta/Yape/Plin, descuento desactivado por defecto, subtotal/total/vuelto en tiempo real, botón importe exacto. Pagos no efectivos requieren confirmación manual. El servicio valida efectivo y caja activa dentro de la transacción.
- Recibo: correlativo interno, fecha, cajero, líneas, subtotal, descuento si aplica, total, efectivo y vuelto si constan. Vista previa desplazable e impresión con JavaFX PrinterJob; PDF mediante impresora virtual instalada. No es comprobante SUNAT. Recibos largos requieren papel adecuado; no hay paginación automática.
- Análisis: filtros y formularios organizados en tarjetas. Historial de cajero limitado a su usuario en la vista.

## Validación local
1. `mvn clean test` y `mvn javafx:run`.
2. Entrar como CAJERO sin caja, cancelar apertura: no debe entrar. Abrir con 0 o 100. Cerrar sesión e ingresar: debe recuperar caja existente.
3. Agregar producto, cobrar sin descuento; comprobar total. Probar descuento opcional, importe inválido y vuelto con efectivo; cobrar con Yape sin campo efectivo.
4. Reimprimir desde historial, verificar mismos importes. Probar impresión virtual PDF y recibo con varios productos.
5. Cerrar caja, verificar diferencia y retorno a login; comprobar que no se venda con caja cerrada.
6. Revisar reportes, logs, pruebas y respaldos previos.

En el entorno de edición se compilaron Database y los servicios de ventas/gestión con Java 17 objetivo y un sustituto de Guava exclusivamente para la comprobación; se ejecutaron 10 comprobaciones directas de cálculos/lectura. Maven, JavaFX y PostgreSQL no estuvieron disponibles para validar la aplicación completa. No se incluye el sustituto en el proyecto.
