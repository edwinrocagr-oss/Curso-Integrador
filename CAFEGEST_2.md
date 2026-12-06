# CaféGest 2.0 — ampliación inicial

## Instalación y comprobación
1. Respaldar PostgreSQL antes de iniciar. Preferir una copia de la base para pruebas.
2. Configurar `src/main/resources/application.properties` con URL, usuario y contraseña propios. No se distribuye la contraseña local original.
3. Desde la carpeta que contiene pom.xml: `mvn clean test`, `mvn package`, `mvn javafx:run`.
4. Database.init agrega columnas y tablas sin borrar las existentes. No se han ejecutado las migraciones contra una base real en este entorno.
5. Abrir Caja con fondo inicial, registrar una venta con método de pago y descuento, consultar recibo, reimprimir desde historial, cerrar caja con efectivo contado. Para PDF seleccionar Microsoft Print to PDF en el diálogo de impresión; no hay generador PDF independiente.
6. Como ADMIN, abrir Análisis y finanzas, asignar costos de productos, registrar gastos y consultar los nueve reportes por fecha. Exportar Excel. Los costos históricos desconocidos aparecen como Sin dato, no se inventan. El costo de cada venta nueva queda registrado. Los gastos son operativos, no retiros de caja.

## Validación pendiente en Windows
- Ejecutar las seis pruebas originales y cuatro nuevas de descuentos; verificar Surefire.
- Probar stock insuficiente, caja cerrada, precio cambiado, descuento superior al total, apertura duplicada, venta efectivo/Yape y cierre de caja. Verificar rollback y saldo.
- Probar recibos de varias líneas y Microsoft Print to PDF; recibo interno no tributario.
- Comparar reportes con consultas SQL y verificar Excel. Probar acceso CAJERO al panel administrativo.
- Verificar Logback, VisualVM, pgAdmin y scripts de respaldo existentes; probar restauración en base separada.

## Alcance y limitaciones
Sin dependencias nuevas. No se incluyen recetas, imágenes, mesas nuevas ni integraciones externas de pago. Yape/Plin/tarjeta son registro manual del método, no confirmación bancaria. Pendientes: pagos mixtos, anulaciones/devoluciones, compras/proveedores, clientes, auditoría integral, vencimientos/lotes, ABC, predicción, punto de equilibrio, PDF directo, cuatro dashboards separados, permisos granulares y nuevo instalador. El kardex usa movimientos existentes y no es valorizado históricamente; las ediciones directas de stock del módulo original aún requieren revisión. No se ha validado compilación completa ni ejecución gráfica: Maven y dependencias no disponibles en el entorno. Se comprobó sintaxis de servicios y configuración con javac 17 y sustituto temporal de Guava, no incluido en el ZIP.
