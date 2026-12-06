package pe.edu.utp.cafegest.service;

import pe.edu.utp.cafegest.config.Database;
import java.sql.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Consultas de gestión; los costos históricos desconocidos se conservan como NULL. */
public final class GestionService {
    public record Reporte(String[] columnas,List<String[]> filas) {}
    public static Reporte consultar(String tipo, LocalDate desde, LocalDate hasta) throws SQLException {
        if(desde==null || hasta==null || desde.isAfter(hasta)) throw new IllegalArgumentException("Fechas inválidas");
        String rango="v.fecha >= ? AND v.fecha < ?";
        String sql=switch(tipo){
            case "Ventas por día" -> "SELECT v.fecha::date AS dia,count(*) AS ventas,sum(v.total) AS ingresos,round(avg(v.total),2) AS ticket FROM ventas v WHERE "+rango+" GROUP BY 1 ORDER BY 1";
            case "Métodos de pago" -> "SELECT v.metodo,count(*) AS ventas,sum(v.total) AS ingresos FROM ventas v WHERE "+rango+" GROUP BY 1 ORDER BY 3 DESC";
            case "Ventas por hora" -> "SELECT extract(hour from v.fecha)::int AS hora,count(*) AS ventas,sum(v.total) AS ingresos FROM ventas v WHERE "+rango+" GROUP BY 1 ORDER BY 1";
            case "Ventas por cajero" -> "SELECT v.usuario,count(*) AS ventas,sum(v.total) AS ingresos FROM ventas v WHERE "+rango+" GROUP BY 1 ORDER BY 3 DESC";
            case "Productos vendidos" -> "SELECT p.nombre,sum(d.cantidad) AS unidades,sum(d.cantidad*d.precio) AS bruto,CASE WHEN count(*)=count(d.costo) THEN sum(d.cantidad*(d.precio-d.costo)) END AS margen_antes_descuentos FROM venta_detalle d JOIN ventas v ON v.id=d.venta_id JOIN productos p ON p.id=d.producto_id WHERE "+rango+" GROUP BY p.id,p.nombre ORDER BY 2 DESC";
            case "Inventario valorizado" -> "SELECT nombre,categoria,stock,minimo,costo,stock*costo AS valor,CASE WHEN stock=0 THEN 'AGOTADO' WHEN stock<=minimo THEN 'BAJO' ELSE 'OK' END AS estado FROM productos WHERE activo ORDER BY stock,nombre";
            case "Kardex" -> "SELECT v.fecha,p.nombre,v.tipo,v.cantidad,v.observacion FROM movimientos v JOIN productos p ON p.id=v.producto_id WHERE "+rango+" ORDER BY v.fecha DESC";
            case "Gastos" -> "SELECT v.fecha,v.concepto,v.monto,v.usuario FROM gastos v WHERE "+rango+" ORDER BY v.fecha DESC";
            case "Resultado operativo" -> "WITH periodo AS (SELECT CAST(? AS timestamp) a,CAST(? AS timestamp) b), ventas_p AS (SELECT v.id,v.total FROM ventas v,periodo WHERE v.fecha>=a AND v.fecha<b), costos AS (SELECT CASE WHEN count(*)=count(d.costo) THEN coalesce(sum(d.cantidad*d.costo),0) END costo FROM venta_detalle d JOIN ventas_p v ON v.id=d.venta_id), ingresos AS (SELECT coalesce(sum(total),0) ingreso FROM ventas_p), egresos AS (SELECT coalesce(sum(monto),0) gasto FROM gastos,periodo WHERE fecha>=a AND fecha<b) SELECT ingreso,costo,gasto,ingreso-costo-gasto AS resultado FROM ingresos,costos,egresos";
            default -> throw new IllegalArgumentException("Reporte desconocido");
        };
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql)){
            if(!tipo.equals("Inventario valorizado")){p.setTimestamp(1,Timestamp.valueOf(desde.atStartOfDay()));p.setTimestamp(2,Timestamp.valueOf(hasta.plusDays(1).atStartOfDay()));}
            try(ResultSet r=p.executeQuery()){int n=r.getMetaData().getColumnCount();String[] cols=new String[n];for(int i=0;i<n;i++)cols[i]=r.getMetaData().getColumnLabel(i+1);List<String[]> rows=new ArrayList<>();while(r.next()){String[] row=new String[n];for(int i=0;i<n;i++)row[i]=Objects.toString(r.getString(i+1),"Sin dato");rows.add(row);}return new Reporte(cols,rows);}
        }
    }
    public static void costo(int id,BigDecimal costo) throws SQLException {
        if(costo.signum()<0 || costo.scale()>2)throw new IllegalArgumentException("Costo inválido");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("UPDATE productos SET costo=? WHERE id=?")){p.setBigDecimal(1,costo);p.setInt(2,id);if(p.executeUpdate()!=1)throw new SQLException("Producto inexistente");}
    }
    public static void gasto(String usuario,String concepto,BigDecimal monto) throws SQLException {
        if(concepto.isBlank()||monto.signum()<=0||monto.scale()>2)throw new IllegalArgumentException("Gasto inválido");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("INSERT INTO gastos(usuario,concepto,monto) VALUES(?,?,?)")){p.setString(1,usuario);p.setString(2,concepto);p.setBigDecimal(3,monto);p.executeUpdate();}
    }
    public static boolean cajaAbierta(String usuario) throws SQLException {
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("SELECT 1 FROM cajas WHERE usuario=? AND cierre IS NULL")){p.setString(1,usuario);try(ResultSet r=p.executeQuery()){return r.next();}}
    }
    public record ItemRecibo(String nombre,int cantidad,BigDecimal precio,BigDecimal importe) {}
    public record Recibo(int id,String fecha,String usuario,String metodo,BigDecimal subtotal,BigDecimal descuento,BigDecimal total,BigDecimal recibido,List<ItemRecibo> items) {}
    public static Recibo detalleRecibo(int id) throws SQLException {
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("SELECT fecha,usuario,metodo,descuento,total,recibido FROM ventas WHERE id=?")){
            p.setInt(1,id);try(ResultSet r=p.executeQuery()){
                if(!r.next())throw new SQLException("Venta inexistente");
                List<ItemRecibo> items=new ArrayList<>();
                try(PreparedStatement d=c.prepareStatement("SELECT coalesce(d.nombre,p.nombre),d.cantidad,d.precio,d.cantidad*d.precio FROM venta_detalle d JOIN productos p ON p.id=d.producto_id WHERE venta_id=? ORDER BY d.id")){d.setInt(1,id);try(ResultSet x=d.executeQuery()){while(x.next())items.add(new ItemRecibo(x.getString(1),x.getInt(2),x.getBigDecimal(3),x.getBigDecimal(4)));}}
                BigDecimal subtotal=items.stream().map(ItemRecibo::importe).reduce(BigDecimal.ZERO,BigDecimal::add);
                return new Recibo(id,r.getTimestamp(1).toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),r.getString(2),r.getString(3),subtotal,r.getBigDecimal(4),r.getBigDecimal(5),r.getBigDecimal(6),List.copyOf(items));
            }
        }
    }
    public static void abrirCaja(String usuario,BigDecimal inicial) throws SQLException {
        if(inicial.signum()<0||inicial.scale()>2)throw new IllegalArgumentException("Monto inválido");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("INSERT INTO cajas(usuario,inicial) VALUES(?,?)")){p.setString(1,usuario);p.setBigDecimal(2,inicial);p.executeUpdate();}
    }
    public static String caja(String usuario,BigDecimal contado) throws SQLException {
        if(contado!=null&&(contado.signum()<0||contado.scale()>2))throw new IllegalArgumentException("Monto inválido");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{
            int id;BigDecimal esperado;
            try(PreparedStatement p=c.prepareStatement("SELECT id,inicial FROM cajas WHERE usuario=? AND cierre IS NULL FOR UPDATE")){p.setString(1,usuario);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("No hay caja abierta");id=r.getInt(1);esperado=r.getBigDecimal(2);}}
            try(PreparedStatement p=c.prepareStatement("SELECT coalesce(sum(total),0) FROM ventas WHERE caja_id=? AND metodo='EFECTIVO'")){p.setInt(1,id);try(ResultSet r=p.executeQuery()){r.next();esperado=esperado.add(r.getBigDecimal(1));}}
            String texto="Caja #"+id+" | Efectivo esperado S/ "+esperado;
            if(contado!=null){try(PreparedStatement p=c.prepareStatement("UPDATE cajas SET cierre=CURRENT_TIMESTAMP,contado=?,esperado=? WHERE id=?")){p.setBigDecimal(1,contado);p.setBigDecimal(2,esperado);p.setInt(3,id);p.executeUpdate();}texto+=" | Diferencia S/ "+contado.subtract(esperado);}
            c.commit();return texto;
        }catch(SQLException|RuntimeException e){c.rollback();throw e;}}
    }
    public static List<String> recibo(int id) throws SQLException {
        List<String> lines=new ArrayList<>();lines.add("CAFÉGEST | RECIBO INTERNO");lines.add("No es comprobante tributario");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("SELECT fecha,usuario,total,metodo,descuento FROM ventas WHERE id=?")){p.setInt(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Venta inexistente");lines.add("Venta #"+id+" | "+r.getString(1));lines.add("Cajero: "+r.getString(2));lines.add("Pago: "+r.getString(4));lines.add("Descuento: S/ "+r.getString(5));lines.add("TOTAL: S/ "+r.getString(3));}try(PreparedStatement d=c.prepareStatement("SELECT coalesce(d.nombre,p.nombre),d.cantidad,d.precio,d.cantidad*d.precio FROM venta_detalle d JOIN productos p ON p.id=d.producto_id WHERE venta_id=? ORDER BY d.id")){d.setInt(1,id);try(ResultSet r=d.executeQuery()){while(r.next())lines.add(r.getString(1)+" | "+r.getInt(2)+" x S/ "+r.getString(3)+" = S/ "+r.getString(4));}}}return lines;
    }
}
