package pe.edu.utp.cafegest.service;

import pe.edu.utp.cafegest.config.Database;
import pe.edu.utp.cafegest.dao.IVentaDao;
import pe.edu.utp.cafegest.dao.VentaDaoImpl;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Registra venta y descuento de productos terminados en una sola transacción. */
public class VentaService {
    
    public record Linea(int productoId, int cantidad) {}
    
    public static void validarCantidad(int cantidad) {
        if(cantidad <= 0) throw new IllegalArgumentException("Cantidad debe ser positiva");
    }

    public static BigDecimal leerImporte(String texto, boolean opcional) {
        if(texto==null || texto.isBlank()) { if(opcional)return BigDecimal.ZERO; throw new IllegalArgumentException("Ingresa un importe"); }
        String limpio=texto.trim().replace(',','.');
        if(!limpio.matches("[0-9]{1,10}(\\.[0-9]{0,2})?"))throw new IllegalArgumentException("Importe inválido: usa hasta dos decimales");
        return new BigDecimal(limpio);
    }

    public static BigDecimal calcularTotal(BigDecimal subtotal, BigDecimal descuento) {
        if(subtotal==null || descuento==null || descuento.signum()<0 || descuento.scale()>2 || descuento.compareTo(subtotal)>0) throw new IllegalArgumentException("Descuento inválido");
        return subtotal.subtract(descuento);
    }

    // --- MÉTODOS AGREGADOS PARA CONECTAR LA VISTA CON EL DAO ---

    public IVentaDao.ResumenVentas obtenerResumenHoy() throws SQLException {
        try (Connection c = Database.open()) {
            IVentaDao dao = new VentaDaoImpl(c);
            return dao.obtenerResumenHoy();
        }
    }

    public int obtenerTotalVentasHistoricas() throws SQLException {
        try (Connection c = Database.open()) {
            IVentaDao dao = new VentaDaoImpl(c);
            return dao.obtenerTotalVentasHistoricas();
        }
    }

    public List<String[]> buscarVentas(LocalDate desde, LocalDate hasta, String usuario) throws SQLException {
        try (Connection c = Database.open()) {
            IVentaDao dao = new VentaDaoImpl(c);
            return dao.buscarVentas(desde, hasta, usuario);
        }
    }

    // --- LÓGICA ORIGINAL DE VENTAS ---

    public int vender(String usuario, List<Linea> lineas) throws SQLException {
        return vender(usuario, lineas, "Para llevar");
    }

    public int vender(String usuario, List<Linea> lineas, String mesa) throws SQLException {
        return vender(usuario,lineas,mesa,"NO_REGISTRADO",BigDecimal.ZERO,null);
    }

    public int vender(String usuario,List<Linea> lineas,String mesa,String metodo,BigDecimal descuento,BigDecimal esperado) throws SQLException {
        return vender(usuario,lineas,mesa,metodo,descuento,esperado,null);
    }

    public int vender(String usuario,List<Linea> lineas,String mesa,String metodo,BigDecimal descuento,BigDecimal esperado,BigDecimal recibido) throws SQLException {
        if (!Set.of("EFECTIVO","TARJETA","YAPE","PLIN","NO_REGISTRADO").contains(metodo)) throw new IllegalArgumentException("Método inválido");
        if(lineas==null||lineas.isEmpty())throw new IllegalArgumentException("Venta vacía");
        String mesaCliente = mesa == null || mesa.isBlank() ? "Para llevar" : mesa.trim();
        if (mesaCliente.length() > 120) throw new IllegalArgumentException("La mesa o cliente no puede superar 120 caracteres.");
        Map<Integer,Integer> agrupado=new TreeMap<>();
        for(Linea l:lineas){validarCantidad(l.cantidad());agrupado.merge(l.productoId(),l.cantidad(),Math::addExact);}
        try(Connection c=Database.open()){c.setAutoCommit(false);try {
            BigDecimal total=BigDecimal.ZERO;
            Map<Integer,BigDecimal> precios=new LinkedHashMap<>();
            Map<Integer,BigDecimal> costos=new LinkedHashMap<>();
            Map<Integer,String> nombres=new LinkedHashMap<>();
            for(var entry:agrupado.entrySet()){
                try(PreparedStatement p=c.prepareStatement("SELECT nombre,precio,stock,costo FROM productos WHERE id=? AND activo=TRUE FOR UPDATE")){
                    p.setInt(1,entry.getKey());try(ResultSet r=p.executeQuery()){
                        if(!r.next())throw new SQLException("Producto no disponible: "+entry.getKey());
                        if(r.getInt("stock")<entry.getValue())throw new SQLException("Stock insuficiente para producto "+entry.getKey());
                        BigDecimal precio=r.getBigDecimal("precio");precios.put(entry.getKey(),precio);costos.put(entry.getKey(),r.getBigDecimal("costo"));nombres.put(entry.getKey(),r.getString("nombre"));total=total.add(precio.multiply(BigDecimal.valueOf(entry.getValue())));
                    }}
            }
            total=calcularTotal(total,descuento);
            if("EFECTIVO".equals(metodo) && (recibido==null || recibido.scale()>2 || recibido.compareTo(total)<0 || recibido.precision()-recibido.scale()>10))throw new IllegalArgumentException("Efectivo insuficiente o inválido");
            if(!"EFECTIVO".equals(metodo) && recibido!=null)throw new IllegalArgumentException("El efectivo recibido solo aplica a pagos en efectivo");
            if(esperado!=null && total.compareTo(esperado)!=0) throw new SQLException("El precio cambió; actualiza el carrito");
            StringJoiner detallePedido = new StringJoiner("\n");
            for (var entry : agrupado.entrySet()) {
                detallePedido.add(entry.getValue() + " x " + nombres.get(entry.getKey()));
            }
            Integer cajaId=null;
            {
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM cajas WHERE usuario=? AND cierre IS NULL FOR UPDATE")){p.setString(1,usuario);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Abre tu caja antes de vender");cajaId=r.getInt(1);}}
            }
            int ventaId;
            try(PreparedStatement p=c.prepareStatement("INSERT INTO ventas(usuario,total,metodo,descuento,caja_id,recibido) VALUES(?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){
                p.setString(1,usuario);p.setBigDecimal(2,total);p.setString(3,metodo);p.setBigDecimal(4,descuento);p.setObject(5,cajaId,Types.INTEGER);p.setBigDecimal(6,recibido);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){if(!r.next())throw new SQLException("Sin ID de venta");ventaId=r.getInt(1);}
            }
            for(var entry:agrupado.entrySet()){
                int id=entry.getKey(),cantidad=entry.getValue();
                try(PreparedStatement p=c.prepareStatement("UPDATE productos SET stock=stock-? WHERE id=? AND stock>=?")){p.setInt(1,cantidad);p.setInt(2,id);p.setInt(3,cantidad);if(p.executeUpdate()!=1)throw new SQLException("Stock insuficiente");}
                try(PreparedStatement p=c.prepareStatement("INSERT INTO venta_detalle(venta_id,producto_id,cantidad,precio,costo,nombre) VALUES(?,?,?,?,?,?)")){p.setInt(1,ventaId);p.setInt(2,id);p.setInt(3,cantidad);p.setBigDecimal(4,precios.get(id));p.setBigDecimal(5,costos.get(id));p.setString(6,nombres.get(id));p.executeUpdate();}
                try(PreparedStatement p=c.prepareStatement("INSERT INTO movimientos(producto_id,tipo,cantidad,observacion) VALUES(?,?,?,?)")){p.setInt(1,id);p.setString(2,"VENTA");p.setInt(3,-cantidad);p.setString(4,"Venta #"+ventaId);p.executeUpdate();}
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO comandas(venta_id,mesa,pedido) VALUES(?,?,?)")){
                p.setInt(1,ventaId);p.setString(2,mesaCliente);p.setString(3,detallePedido.toString());p.executeUpdate();
            }
            c.commit();return ventaId;
        }catch(Exception e){c.rollback();throw e instanceof SQLException?(SQLException)e:new SQLException(e);}}
    }
}