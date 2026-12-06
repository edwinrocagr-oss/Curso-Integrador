package pe.edu.utp.cafegest.service;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VentaImportesTest {
 @Test void descuentoValido(){assertEquals(new BigDecimal("8.50"),VentaService.calcularTotal(new BigDecimal("10.00"),new BigDecimal("1.50")));}
 @Test void descuentoMayorAlTotal(){assertThrows(IllegalArgumentException.class,()->VentaService.calcularTotal(BigDecimal.ONE,BigDecimal.TEN));}
 @Test void descuentoNegativo(){assertThrows(IllegalArgumentException.class,()->VentaService.calcularTotal(BigDecimal.ONE,BigDecimal.ONE.negate()));}
 @Test void descuentoFraccionInvalida(){assertThrows(IllegalArgumentException.class,()->VentaService.calcularTotal(BigDecimal.ONE,new BigDecimal("0.001")));}
 @Test void descuentoVacioEsCero(){assertEquals(BigDecimal.ZERO,VentaService.leerImporte("",true));}
 @Test void importeConComa(){assertEquals(new BigDecimal("12.50"),VentaService.leerImporte("12,50",false));}
 @Test void importeObligatorio(){assertThrows(IllegalArgumentException.class,()->VentaService.leerImporte("",false));}
 @Test void importeNoAdmiteMasDeDosDecimales(){assertThrows(IllegalArgumentException.class,()->VentaService.leerImporte("1.005",false));}
 @Test void importeNoAdmiteNegativos(){assertThrows(IllegalArgumentException.class,()->VentaService.leerImporte("-1",false));}
}
