package pe.edu.utp.cafegest;

import javafx.application.Application;
import javafx.print.PrinterJob;
import javafx.scene.chart.*;
import pe.edu.utp.cafegest.service.GestionService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import pe.edu.utp.cafegest.config.Database;
import pe.edu.utp.cafegest.dao.IProductoDao;
import pe.edu.utp.cafegest.dao.IVentaDao;
import pe.edu.utp.cafegest.dao.ProductoDaoImpl;
import pe.edu.utp.cafegest.dao.IUsuarioDao;
import pe.edu.utp.cafegest.dao.UsuarioDaoImpl;
import pe.edu.utp.cafegest.dao.IComandaDao;
import pe.edu.utp.cafegest.dao.ComandaDaoImpl;
import pe.edu.utp.cafegest.model.Producto;
import pe.edu.utp.cafegest.model.Usuario;
import pe.edu.utp.cafegest.model.Comanda;
import pe.edu.utp.cafegest.model.EstadoComanda;
import pe.edu.utp.cafegest.service.AuthService;
import pe.edu.utp.cafegest.service.VentaService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.math.BigDecimal;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

/**
 * Vi TA Interfaz JavaFX de CaféGest: navegación sencilla, catálogo, inventario,
 * ventas, usuarios y comandas.
 */
public class MainApp extends Application {

    private static final Logger logger = LoggerFactory.getLogger(MainApp.class);

    // Servicios de la capa de negocio
    private final VentaService ventas = new VentaService();
    private final AuthService auth = new AuthService();

    private final IProductoDao productoService = new IProductoDao() {
        @Override
        public List<Producto> listar() throws SQLException {
            try (Connection c = Database.open()) {
                return new ProductoDaoImpl(c).listar();
            }
        }

        @Override
        public void guardar(Integer id, String n, String cat, BigDecimal p, int s, int m) throws SQLException {
            try (Connection c = Database.open()) {
                new ProductoDaoImpl(c).guardar(id, n, cat, p, s, m);
            }
        }

        @Override
        public void desactivar(int id) throws SQLException {
            try (Connection c = Database.open()) {
                new ProductoDaoImpl(c).desactivar(id);
            }
        }

        @Override
        public void ajustar(int id, int d, String obs) throws SQLException {
            try (Connection c = Database.open()) {
                new ProductoDaoImpl(c).ajustar(id, d, obs);
            }
        }
    };

    private final IUsuarioDao usuarioService = new IUsuarioDao() {
        @Override
        public List<Usuario> listar() throws SQLException {
            try (Connection c = Database.open()) {
                return new UsuarioDaoImpl(c).listar();
            }
        }

        @Override
        public void registrar(String u, String p, String r) throws SQLException {
            try (Connection c = Database.open()) {
                new UsuarioDaoImpl(c).registrar(u, p, r);
            }
        }

        @Override
        public void cambiarEstado(int id, boolean estado) throws SQLException {
            try (Connection c = Database.open()) {
                new UsuarioDaoImpl(c).cambiarEstado(id, estado);
            }
        }
    };

    // Servicio proxy temporal para ComandaDao
    private final IComandaDao comandaService = new IComandaDao() {
        @Override
        public List<Comanda> listarActivas() throws SQLException {
            try (Connection c = Database.open()) {
                return new ComandaDaoImpl(c).listarActivas();
            }
        }

        @Override
        public void cambiarEstado(int id, EstadoComanda actual, EstadoComanda siguiente) throws SQLException {
            try (Connection c = Database.open()) {
                new ComandaDaoImpl(c).cambiarEstado(id, actual, siguiente);
            }
        }
    };

    private Stage stage;
    private String usuario;
    private String rol;
    private StackPane content;
    private final List<Button> navigationButtons = new ArrayList<>();

    private static final String BG = "#F6F5F0";
    private static final String GREEN = "#174D3A";
    private static final String GREEN_LIGHT = "#E5F0E9";
    private static final String TEXT = "#24332D";
    private static final String MUTED = "#718078";
    private static final String BORDER = "#E2E7E2";
    private static final String CSS = "-fx-font-family: 'Segoe UI'; -fx-font-size: 13px;";

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        try {
            Database.init();
            if (auth.sinUsuarios())
                setup();
            else
                login();
        } catch (Exception e) {
            error(e);
        }
        stage.setTitle("CaféGest | Gestión de cafetería");
        stage.setMinWidth(1050);
        stage.setMinHeight(680);
        stage.setWidth(1240);
        stage.setHeight(800);
        stage.show();
    }

    private Label title(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size:25px;-fx-font-weight:700;-fx-text-fill:" + TEXT + ";");
        return l;
    }

    private Label subtitle(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill:" + MUTED + ";-fx-font-size:13px;");
        return l;
    }

    private VBox page(String heading, String sub) {
        VBox v = new VBox(18);
        v.setPadding(new Insets(28));
        v.setStyle(CSS + "-fx-background-color:" + BG + ";");
        v.getStyleClass().add("content-page");
        v.getChildren().addAll(title(heading), subtitle(sub));
        return v;
    }

    private VBox card() {
        VBox b = new VBox(10);
        b.setPadding(new Insets(18));
        b.getStyleClass().add("surface-card");
        return b;
    }

    private void show(Parent parent) {
        Scene scene = new Scene(parent);
        var css = getClass().getResource("/cafegest-theme.css");
        if (css != null)
            scene.getStylesheets().add(css.toExternalForm());
        stage.setScene(scene);
    }

    private Button primary(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("primary-action");
        return b;
    }

    private Button secondary(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("secondary-action");
        return b;
    }

    private void setup() {
        VBox v = new VBox(15);
        v.setPadding(new Insets(38));
        v.setAlignment(Pos.CENTER_LEFT);
        v.setMaxWidth(460);
        v.setStyle(CSS + "-fx-background-color:white;-fx-background-radius:18;");
        Label logo = new Label("☕ CaféGest");
        logo.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + GREEN + ";");
        Label desc = subtitle("Configuración inicial · crea la cuenta administradora");
        PasswordField p = new PasswordField();
        p.setPromptText("Contraseña (mínimo 10 caracteres)");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Repite la contraseña");
        Button b = primary("Crear administrador");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> run(() -> {
            if (!p.getText().equals(confirm.getText()))
                throw new IllegalArgumentException("Las contraseñas no coinciden");
            auth.crearAdminInicial(p.getText());
            login();
        }));
        v.getChildren().addAll(logo, desc, p, confirm, b);
        show(new StackPane(v));
    }

    private void login() {
        VBox v = new VBox(15);
        v.setPadding(new Insets(34));
        v.setAlignment(Pos.CENTER_LEFT);
        v.setMaxWidth(420);
        v.setStyle(CSS
                + "-fx-background-color:white;-fx-background-radius:18;-fx-effect:dropshadow(gaussian, #00000018, 20, 0, 0, 4);");
        Label logo = new Label("☕ CaféGest");
        logo.setStyle("-fx-font-size:30px;-fx-font-weight:800;-fx-text-fill:" + GREEN + ";");
        Label s = subtitle("Tu cafetería, organizada en un solo lugar.");
        TextField u = new TextField();
        u.setPromptText("Usuario");
        PasswordField p = new PasswordField();
        p.setPromptText("Contraseña");
        Button b = primary("Ingresar");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> run(() -> {
            String r = auth.login(u.getText().trim(), p.getText());
            if (r == null)
                throw new IllegalArgumentException("Usuario o contraseña incorrectos");
            usuario = u.getText().trim();
            rol = r;
            if ("CAJERO".equals(rol) && !GestionService.cajaAbierta(usuario)) {
                if (!solicitarApertura()) { usuario = null; rol = null; return; }
            }
            home();
        }));
        v.getChildren().addAll(logo, s, new Separator(), new Label("Iniciar sesión"), u, p, b);
        StackPane root = new StackPane(v);
        root.setPadding(new Insets(30));
        root.setStyle("-fx-background-color:" + BG + ";");
        show(root);
    }

    private boolean solicitarApertura() throws Exception {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage); d.setTitle("Apertura de caja");
        ButtonType abrir = new ButtonType("Abrir caja e ingresar", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(abrir, ButtonType.CANCEL);
        d.getDialogPane().getStylesheets().add(getClass().getResource("/cafegest-theme.css").toExternalForm());
        TextField fondo = campoImporte("0.00");
        Label aviso = subtitle("Ingresa el efectivo inicial de tu turno. Puedes abrir con S/ 0.00.");
        aviso.setWrapText(true);
        VBox form = new VBox(12, title("Inicia tu turno"), subtitle("Cajero: " + usuario), aviso, new Label("Fondo inicial (S/)"), fondo);
        form.setPadding(new Insets(16)); form.setPrefWidth(400);
        d.getDialogPane().setContent(form);
        Button b = (Button)d.getDialogPane().lookupButton(abrir); b.getStyleClass().add("primary-action");
        b.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try { GestionService.abrirCaja(usuario, importe(fondo.getText(), false)); }
            catch(Exception ex) { aviso.setText(ex.getMessage()); e.consume(); }
        });
        return d.showAndWait().orElse(ButtonType.CANCEL) == abrir;
    }

    private TextField campoImporte(String placeholder) {
        TextField f = new TextField(); f.setPromptText(placeholder);
        f.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("[0-9]{0,10}([.,][0-9]{0,2})?") ? c : null));
        return f;
    }

    private BigDecimal importe(String valor, boolean opcional) {
        return VentaService.leerImporte(valor, opcional);
    }

    private String soles(BigDecimal valor) {
        return "S/ " + valor.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private void home() {
        BorderPane root = new BorderPane();
        root.setStyle(CSS + "-fx-background-color:" + BG + ";");
        VBox nav = new VBox(8);
        nav.setPadding(new Insets(24, 14, 20, 14));
        nav.setPrefWidth(225);
        nav.setStyle("-fx-background-color:" + GREEN + ";");
        Label logo = new Label("☕ CaféGest");
        logo.setStyle("-fx-text-fill:white;-fx-font-size:23px;-fx-font-weight:800;");
        Label tagline = new Label("GESTIÓN DE CAFETERÍA");
        tagline.setStyle("-fx-text-fill:#B8D0C1;-fx-font-size:10px;-fx-font-weight:bold;");
        nav.getStyleClass().add("sidebar");
        nav.getChildren().addAll(logo, tagline, new Separator());
        navigationButtons.clear();
        content = new StackPane();
        content.setPadding(new Insets(0));
        root.setLeft(nav);
        root.setCenter(content);

        // Se agregó la opción de Comandas al menú
        String[][] items = { { "⌂", "Resumen" }, { "☕", "Productos" }, { "▤", "Inventario" }, { "＋", "Nueva venta" },
                { "◷", "Historial y reportes" }, { "👥", "Usuarios" }, { "🛎️", "Comandas" }, { "▥", "Análisis y finanzas" }, { "S/", "Caja" } };
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            Button b = new Button(items[i][0] + "    " + items[i][1]);
            b.setAlignment(Pos.CENTER_LEFT);
            b.setMaxWidth(Double.MAX_VALUE);
            b.setPrefHeight(44);
            b.getStyleClass().add("sidebar-button");
            b.setOnAction(e -> navigate(index));
            navigationButtons.add(b);
            nav.getChildren().add(b);
        }

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label user = new Label("●  " + usuario + "\n    " + rol);
        user.setStyle("-fx-text-fill:white;-fx-padding:12 5 12 5;");
        Button logout = new Button("↪   Cerrar sesión");
        logout.setMaxWidth(Double.MAX_VALUE);
        logout.getStyleClass().add("sidebar-button");
        logout.setOnAction(e -> run(() -> {
            if (GestionService.cajaAbierta(usuario) && new Alert(Alert.AlertType.CONFIRMATION,"Tu caja seguirá abierta. Puedes cerrar el turno desde Caja. ¿Cerrar sesión?",ButtonType.OK,ButtonType.CANCEL).showAndWait().orElse(ButtonType.CANCEL)!=ButtonType.OK) return;
            usuario=null; rol=null; login();
        }));
        nav.getChildren().addAll(spacer, user, logout);
        navigate(0);
        show(root);
    }

    private void navigate(int index) {
        for (int i = 0; i < navigationButtons.size(); i++) {
            Button button = navigationButtons.get(i);
            button.getStyleClass().remove("sidebar-button-active");
            if (i == index)
                button.getStyleClass().add("sidebar-button-active");
        }
        try {
            Node n = switch (index) {
                case 0 -> dashboard();
                case 1 -> productos();
                case 2 -> inventario();
                case 3 -> venta();
                case 4 -> reportes();
                case 5 -> usuarios();
                case 6 -> comandas();
                case 7 -> gestion();
                default -> caja(); // Nueva ruta de comandas (índice 6)
            };
            ScrollPane scroll = new ScrollPane(n);
            scroll.setFitToWidth(true);
            content.getChildren().setAll(scroll);
        } catch (Exception e) {
            error(e);
        }
    }

    private Node dashboard() throws Exception {
        VBox v = page("Resumen de la cafetería", "Hola, " + usuario + ". Aquí tienes el estado de tu negocio.");
        List<Producto> ps = productoService.listar();
        long bajos = ps.stream().filter(p -> p.stock() <= p.minimo()).count();

        IVentaDao.ResumenVentas resumenHoy = ventas.obtenerResumenHoy();
        int ventasHoy = resumenHoy.cantidad();
        BigDecimal ingresosHoy = resumenHoy.total();
        int ventasTotal = ventas.obtenerTotalVentasHistoricas();

        HBox metrics = new HBox(14);
        metrics.getChildren().addAll(metric("Ventas de hoy", "" + ventasHoy, "▣", "#E5F0E9"),
                metric("Ingresos de hoy", "S/ " + ingresosHoy.toPlainString(), "S/", "#F9EEDC"),
                metric("Productos activos", "" + ps.size(), "☕", "#E7ECF8"),
                metric("Stock por revisar", "" + bajos, "!", bajos > 0 ? "#F9E5E1" : "#E5F0E9"));
        for (Node n : metrics.getChildren())
            HBox.setHgrow(n, Priority.ALWAYS);
        VBox low = card();
        low.getChildren().addAll(new Label("Inventario que necesita atención"),
                subtitle("Productos que llegaron al mínimo o están por debajo."));
        List<Producto> lowItems = ps.stream().filter(p -> p.stock() <= p.minimo()).limit(5).toList();
        if (lowItems.isEmpty())
            low.getChildren().add(new Label("✓ Todo bien: no hay productos con stock bajo."));
        else
            for (Producto p : lowItems)
                low.getChildren().add(stockLine(p));
        HBox actions = new HBox(10);
        Button sale = primary("＋  Registrar nueva venta");
        sale.setOnAction(e -> navigate(3));
        Button inv = secondary("▤  Revisar inventario");
        inv.setOnAction(e -> navigate(2));
        actions.getChildren().addAll(sale, inv);
        v.getChildren().addAll(metrics, low, actions, subtitle("Ventas registradas históricamente: " + ventasTotal));
        return v;
    }

    private VBox metric(String name, String value, String icon, String tint) {
        VBox b = card();
        b.setMinWidth(145);
        Label i = new Label(icon);
        i.setStyle("-fx-background-color:" + tint + ";-fx-text-fill:" + GREEN
                + ";-fx-padding:8;-fx-background-radius:9;-fx-font-size:16px;");
        Label val = new Label(value);
        val.setStyle("-fx-font-size:23px;-fx-font-weight:800;-fx-text-fill:" + TEXT + ";");
        b.getChildren().addAll(i, subtitle(name), val);
        return b;
    }

    private Node stockLine(Producto p) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Label n = new Label(p.nombre() + "  ·  " + p.categoria());
        Label qty = new Label(p.stock() + " unidades");
        qty.setStyle("-fx-font-weight:bold;-fx-text-fill:" + (p.stock() == 0 ? "#B42318" : "#9A5B08") + ";");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(n, spacer, qty);
        return row;
    }

    private Node productos() throws Exception {
        VBox v = page("Productos", "Administra el menú, precios y stock inicial de cada producto.");
        TableView<Producto> t = productTable();
        TextField search = new TextField();
        search.setPromptText("Buscar por nombre o categoría...");
        List<Producto> all = new ArrayList<>(productoService.listar());
        t.getItems().setAll(all);
        search.textProperty().addListener((o, a, b) -> t.getItems().setAll(all.stream()
                .filter(p -> (p.nombre() + " " + p.categoria()).toLowerCase().contains(b.toLowerCase())).toList()));
        TextField nombre = new TextField();
        nombre.setPromptText("Nombre del producto");
        ComboBox<String> cat = new ComboBox<>(FXCollections.observableArrayList("Café caliente", "Café frío",
                "Bebidas especiales", "Té e infusiones", "Panadería", "Postres", "Sándwiches", "Otros"));
        cat.setPromptText("Categoría");
        cat.setPrefWidth(180);
        TextField precio = new TextField();
        precio.setPromptText("Precio S/");
        TextField stock = new TextField();
        stock.setPromptText("Stock inicial");
        TextField minimo = new TextField("5");
        minimo.setPromptText("Mínimo");
        HBox fields = new HBox(8, nombre, cat, precio, stock, minimo);
        for (Node n : fields.getChildren())
            if (n instanceof TextField)
                HBox.setHgrow(n, Priority.ALWAYS);
        Button save = primary("Guardar producto");
        Button update = secondary("Actualizar seleccionado");
        Button deactivate = secondary("Desactivar");
        Button clear = secondary("Limpiar");
        Runnable refresh = () -> {
            try {
                all.clear();
                all.addAll(productoService.listar());
                t.getItems().setAll(all);
                search.clear();
            } catch (Exception ex) {
                error(ex);
            }
        };
        save.setOnAction(e -> run(() -> {
            validateProduct(nombre, cat, precio, stock, minimo);
            productoService.guardar(null, nombre.getText().trim(), cat.getValue(), new BigDecimal(precio.getText()),
                    Integer.parseInt(stock.getText()), Integer.parseInt(minimo.getText()));
            refresh.run();
            clearFields(nombre, cat, precio, stock, minimo);
        }));
        update.setOnAction(e -> run(() -> {
            Producto p = selected(t);
            validateProduct(nombre, cat, precio, stock, minimo);
            productoService.guardar(p.id(), nombre.getText().trim(), cat.getValue(), new BigDecimal(precio.getText()),
                    Integer.parseInt(stock.getText()), Integer.parseInt(minimo.getText()));
            refresh.run();
        }));
        deactivate.setOnAction(e -> run(() -> {
            Producto p = selected(t);
            Alert a = new Alert(Alert.AlertType.CONFIRMATION, "¿Desactivar " + p.nombre() + "?", ButtonType.CANCEL,
                    ButtonType.OK);
            a.setHeaderText("Confirmar acción");
            if (a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
                productoService.desactivar(p.id());
                refresh.run();
            }
        }));
        clear.setOnAction(e -> clearFields(nombre, cat, precio, stock, minimo));
        t.getSelectionModel().selectedItemProperty().addListener((o, a, p) -> {
            if (p != null) {
                nombre.setText(p.nombre());
                cat.setValue(p.categoria());
                precio.setText(p.precio().toPlainString());
                stock.setText("" + p.stock());
                minimo.setText("" + p.minimo());
            }
        });
        if (!"ADMIN".equals(rol)) {
            save.setDisable(true);
            update.setDisable(true);
            deactivate.setDisable(true);
        }
        VBox editor = card();
        editor.getChildren().addAll(new Label("Datos del producto"), fields,
                new HBox(8, save, update, deactivate, clear));
        v.getChildren().addAll(new HBox(search), t, editor);
        return v;
    }

    private void clearFields(TextField n, ComboBox<String> c, TextField p, TextField s, TextField m) {
        n.clear();
        c.setValue(null);
        p.clear();
        s.clear();
        m.setText("5");
    }

    private void validateProduct(TextField n, ComboBox<String> c, TextField p, TextField s, TextField m) {
        if (n.getText().isBlank() || c.getValue() == null)
            throw new IllegalArgumentException("Completa el nombre y la categoría.");
        BigDecimal price = new BigDecimal(p.getText().trim());
        int stockVal = Integer.parseInt(s.getText().trim()), min = Integer.parseInt(m.getText().trim());
        if (price.signum() < 0 || stockVal < 0 || min < 0)
            throw new IllegalArgumentException("El precio y las cantidades no pueden ser negativos.");
    }

    private TableView<Producto> productTable() throws Exception {
        TableView<Producto> t = new TableView<>();
        String[] cols = { "ID", "Producto", "Categoría", "Precio", "Existencias", "Mínimo" };
        List<Function<Producto, String>> fs = List.of(p -> "" + p.id(), Producto::nombre, Producto::categoria,
                p -> "S/ " + p.precio().toPlainString(), p -> "" + p.stock(), p -> "" + p.minimo());
        for (int i = 0; i < cols.length; i++) {
            final int j = i;
            TableColumn<Producto, String> c = new TableColumn<>(cols[i]);
            c.setCellValueFactory(d -> new SimpleStringProperty(fs.get(j).apply(d.getValue())));
            c.setPrefWidth(new double[] { 55, 210, 155, 100, 100, 85 }[i]);
            if (i == 4)
                c.setCellFactory(col -> new TableCell<>() {
                    @Override
                    protected void updateItem(String value, boolean empty) {
                        super.updateItem(value, empty);
                        setText(empty ? null : value);
                        if (empty || getTableRow() == null || getTableRow().getItem() == null)
                            setStyle("");
                        else {
                            Producto p = (Producto) getTableRow().getItem();
                            setStyle(p.stock() <= p.minimo() ? "-fx-text-fill:#B42318;-fx-font-weight:bold;"
                                    : "-fx-text-fill:" + GREEN + ";");
                        }
                    }
                });
            t.getColumns().add(c);
        }
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(300);
        t.getStyleClass().add("cafegest-table");
        return t;
    }

    private Producto selected(TableView<Producto> t) {
        Producto p = t.getSelectionModel().getSelectedItem();
        if (p == null)
            throw new IllegalArgumentException("Selecciona primero un producto de la tabla.");
        return p;
    }

    private Node inventario() throws Exception {
        VBox v = page("Inventario", "Controla existencias, identifica alertas y registra reposiciones.");
        List<Producto> ps = productoService.listar();
        long low = ps.stream().filter(p -> p.stock() <= p.minimo()).count();
        long zero = ps.stream().filter(p -> p.stock() == 0).count();
        HBox stats = new HBox(12, metric("Productos en alerta", "" + low, "!", "#F9EEDC"),
                metric("Agotados", "" + zero, "×", "#F9E5E1"),
                metric("Productos controlados", "" + ps.size(), "▤", GREEN_LIGHT));
        for (Node n : stats.getChildren())
            HBox.setHgrow(n, Priority.ALWAYS);
        TableView<Producto> t = productTable();
        t.getItems().setAll(ps);
        TextField amount = new TextField();
        amount.setPromptText("Unidades a ingresar o retirar");
        TextField reason = new TextField();
        reason.setPromptText("Motivo (compra, merma, ajuste...)");
        HBox.setHgrow(reason, Priority.ALWAYS);
        Label hint = subtitle(
                "Para reponer, escribe una cantidad positiva. Para retirar unidades, escribe una cantidad negativa.");
        Button add = primary("Registrar movimiento");
        add.setOnAction(e -> run(() -> {
            Producto p = selected(t);
            if (reason.getText().isBlank())
                throw new IllegalArgumentException("Indica el motivo del movimiento.");
            int delta = Integer.parseInt(amount.getText().trim());
            if (delta == 0)
                throw new IllegalArgumentException("La cantidad no puede ser cero.");
            productoService.ajustar(p.id(), delta, reason.getText().trim());
            t.getItems().setAll(productoService.listar());
            amount.clear();
            reason.clear();
            new Alert(Alert.AlertType.INFORMATION, "Inventario actualizado correctamente.").showAndWait();
        }));
        if (!"ADMIN".equals(rol))
            add.setDisable(true);
        VBox movement = card();
        movement.getChildren().addAll(new Label("Registrar entrada o salida"), hint, new HBox(10, amount, reason, add));
        v.getChildren().addAll(stats, cardWithTable("Existencias actuales", t), movement);
        return v;
    }

    private VBox cardWithTable(String heading, Node child) {
        VBox b = card();
        b.getChildren().addAll(new Label(heading), child);
        return b;
    }

    private record CartItem(Producto producto, int cantidad) {
        BigDecimal subtotal() {
            return producto.precio().multiply(BigDecimal.valueOf(cantidad));
        }
    }

    private Node venta() throws Exception {
        VBox v = page("Punto de venta", "Selecciona productos y completa el cobro en tres pasos.");
        if (!GestionService.cajaAbierta(usuario)) {
            VBox aviso = card(); Button apertura = primary("Abrir caja");
            apertura.setOnAction(e -> run(() -> { if(solicitarApertura()) navigate(3); }));
            aviso.getChildren().addAll(title("Caja cerrada"), subtitle("Debes abrir tu caja antes de registrar ventas."), apertura);
            v.getChildren().add(aviso); return v;
        }
        Label turno = new Label("●  Caja abierta  ·  " + usuario); turno.getStyleClass().add("status-open");
        v.getChildren().add(turno);
        List<Producto> available = productoService.listar();
        TextField mesaCliente = new TextField("Para llevar");
        mesaCliente.setPromptText("Referencia (opcional)");
        mesaCliente.setMaxWidth(360);
        TextField search = new TextField();
        search.setPromptText("Buscar café, postre, bebida...");
        ComboBox<String> category = new ComboBox<>();
        category.getItems().add("Todas las categorías");
        available.stream().map(Producto::categoria).distinct().sorted().forEach(category.getItems()::add);
        category.setValue("Todas las categorías");
        ListView<Producto> catalog = new ListView<>();
        catalog.setPrefHeight(250);
        catalog.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Producto p, boolean empty) {
                super.updateItem(p, empty);
                if (empty || p == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label n = new Label(p.nombre());
                    n.setStyle("-fx-font-weight:bold;-fx-text-fill:" + TEXT + ";");
                    Label d = new Label(
                            p.categoria() + "  ·  S/ " + p.precio().toPlainString() + "  ·  Stock: " + p.stock());
                    d.setStyle("-fx-text-fill:" + MUTED + ";-fx-font-size:11px;");
                    VBox box = new VBox(4, n, d);
                    box.setPadding(new Insets(5));
                    setGraphic(box);
                    setText(null);
                }
            }
        });
        Runnable filter = () -> catalog.getItems().setAll(available.stream().filter(p -> p.stock() > 0)
                .filter(p -> category.getValue() == null || category.getValue().equals("Todas las categorías")
                        || p.categoria().equals(category.getValue()))
                .filter(p -> (p.nombre() + " " + p.categoria()).toLowerCase().contains(search.getText().toLowerCase()))
                .toList());
        search.textProperty().addListener((o, a, b) -> filter.run());
        category.valueProperty().addListener((o, a, b) -> filter.run());
        filter.run();
        Spinner<Integer> qty = new Spinner<>(1, 100, 1);
        qty.setEditable(false);
        Button add = primary("Agregar al carrito  →");
        TableView<CartItem> cart = new TableView<>();
        cart.setPlaceholder(new Label("Tu carrito está vacío. Selecciona un producto para comenzar."));
        cart.setPrefHeight(250);
        TableColumn<CartItem, String> pn = new TableColumn<>("Producto");
        pn.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().producto().nombre()));
        TableColumn<CartItem, String> pq = new TableColumn<>("Cant.");
        pq.setCellValueFactory(d -> new SimpleStringProperty("" + d.getValue().cantidad()));
        TableColumn<CartItem, String> pu = new TableColumn<>("Precio");
        pu.setCellValueFactory(d -> new SimpleStringProperty("S/ " + d.getValue().producto().precio().toPlainString()));
        TableColumn<CartItem, String> pt = new TableColumn<>("Subtotal");
        pt.setCellValueFactory(d -> new SimpleStringProperty("S/ " + d.getValue().subtotal().toPlainString()));
        cart.getColumns().addAll(pn, pq, pu, pt);
        cart.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        cart.getStyleClass().add("cafegest-table");
        Label total = new Label("Total: S/ 0.00");
        total.setStyle("-fx-font-size:24px;-fx-font-weight:800;-fx-text-fill:" + GREEN + ";");
        add.setOnAction(e -> {
            Producto p = catalog.getSelectionModel().getSelectedItem();
            if (p == null) {
                new Alert(Alert.AlertType.WARNING, "Selecciona un producto del catálogo.").showAndWait();
                return;
            }
            int q = qty.getValue();
            int existing = cart.getItems().stream().filter(it -> it.producto().id() == p.id())
                    .mapToInt(CartItem::cantidad).sum();
            if (existing + q > p.stock()) {
                new Alert(Alert.AlertType.WARNING, "Stock disponible: " + p.stock() + " unidades.").showAndWait();
                return;
            }
            Optional<CartItem> old = cart.getItems().stream().filter(it -> it.producto().id() == p.id()).findFirst();
            if (old.isPresent()) {
                int idx = cart.getItems().indexOf(old.get());
                cart.getItems().set(idx, new CartItem(p, old.get().cantidad() + q));
            } else
                cart.getItems().add(new CartItem(p, q));

        });
        Button remove = secondary("Quitar seleccionado");
        remove.setOnAction(e -> {
            CartItem item = cart.getSelectionModel().getSelectedItem();
            if (item != null)
                cart.getItems().remove(item);

        });
        Button clear = secondary("Vaciar carrito");
        clear.setOnAction(e -> {
            cart.getItems().clear();

        });
        ToggleGroup pagos = new ToggleGroup();
        FlowPane metodos = new FlowPane(8, 8);
        String[] nombres = {"Efectivo", "Tarjeta", "Yape", "Plin"};
        String[] claves = {"EFECTIVO", "TARJETA", "YAPE", "PLIN"};
        for (int i=0;i<claves.length;i++) {
            ToggleButton pago = new ToggleButton(nombres[i]); pago.setUserData(claves[i]);
            pago.setToggleGroup(pagos); pago.getStyleClass().addAll("payment-option", "payment-"+claves[i].toLowerCase(Locale.ROOT));
            pago.setPrefWidth(94); pago.setPrefHeight(45); metodos.getChildren().add(pago);
        }
        pagos.selectToggle(pagos.getToggles().get(0));
        pagos.selectedToggleProperty().addListener((o,old,n) -> { if(n==null && old!=null) pagos.selectToggle(old); });
        CheckBox aplicar = new CheckBox("Aplicar descuento (opcional)");
        TextField descuento = campoImporte("0.00"); descuento.setDisable(true);
        TextField recibido = campoImporte("Efectivo recibido");
        Button exacto = secondary("Importe exacto");
        Label subtotal = new Label("Subtotal: S/ 0.00"), rebajaLabel = new Label("Descuento: S/ 0.00"), vueltoLabel = new Label("Vuelto: S/ 0.00");
        Label aviso = subtitle(""); aviso.setWrapText(true);
        Button confirm = primary("Cobrar · S/ 0.00"); confirm.setMaxWidth(Double.MAX_VALUE);
        VBox efectivoBox = new VBox(8, new Label("Efectivo recibido (S/)"), new HBox(8, recibido, exacto), vueltoLabel);
        Runnable recalcular = () -> {
            BigDecimal bruto = cart.getItems().stream().map(CartItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            subtotal.setText("Subtotal: " + soles(bruto));
            boolean efectivo = "EFECTIVO".equals(pagos.getSelectedToggle().getUserData());
            efectivoBox.setVisible(efectivo); efectivoBox.setManaged(efectivo);
            confirm.setDisable(true); aviso.setText("");
            try {
                BigDecimal rebaja = aplicar.isSelected()?importe(descuento.getText(),true):BigDecimal.ZERO;
                BigDecimal neto = VentaService.calcularTotal(bruto,rebaja);
                rebajaLabel.setText("Descuento: " + soles(rebaja)); total.setText("Total: " + soles(neto)); confirm.setText("Cobrar · " + soles(neto));
                if(efectivo) {
                    BigDecimal cash=importe(recibido.getText(),true);
                    BigDecimal diferencia=cash.subtract(neto);
                    vueltoLabel.setText(diferencia.signum()<0?"Falta: "+soles(diferencia.negate()):"Vuelto: "+soles(diferencia));
                    if(diferencia.signum()<0 || recibido.getText().isBlank()) return;
                }
                confirm.setDisable(cart.getItems().isEmpty());
            } catch(IllegalArgumentException ex) { total.setText("Total: —"); confirm.setText("Cobrar"); aviso.setText(ex.getMessage()); }
        };
        aplicar.selectedProperty().addListener((o,a,b)->{descuento.setDisable(!b);if(!b)descuento.clear();recalcular.run();});
        descuento.textProperty().addListener((o,a,b)->recalcular.run()); recibido.textProperty().addListener((o,a,b)->recalcular.run());
        pagos.selectedToggleProperty().addListener((o,a,b)->{if(b!=null)recalcular.run();});
        cart.getItems().addListener((javafx.collections.ListChangeListener<CartItem>) c -> recalcular.run());
        exacto.setOnAction(e -> run(() -> recibido.setText(VentaService.calcularTotal(cart.getItems().stream().map(CartItem::subtotal).reduce(BigDecimal.ZERO,BigDecimal::add),aplicar.isSelected()?importe(descuento.getText(),true):BigDecimal.ZERO).toPlainString())));
        confirm.setOnAction(e -> run(() -> {
            if(cart.getItems().isEmpty()) throw new IllegalArgumentException("Agrega productos antes de cobrar");
            String metodo = pagos.getSelectedToggle().getUserData().toString();
            BigDecimal rebaja = aplicar.isSelected()?importe(descuento.getText(),true):BigDecimal.ZERO;
            BigDecimal neto = VentaService.calcularTotal(cart.getItems().stream().map(CartItem::subtotal).reduce(BigDecimal.ZERO,BigDecimal::add),rebaja);
            BigDecimal cash = metodo.equals("EFECTIVO")?importe(recibido.getText(),false):null;
            if(!metodo.equals("EFECTIVO") && new Alert(Alert.AlertType.CONFIRMATION,"¿Confirmas que recibiste "+soles(neto)+" por "+metodo+"?",ButtonType.OK,ButtonType.CANCEL).showAndWait().orElse(ButtonType.CANCEL)!=ButtonType.OK)return;
            int id=ventas.vender(usuario,cart.getItems().stream().map(it->new VentaService.Linea(it.producto().id(),it.cantidad())).toList(),mesaCliente.getText(),metodo,rebaja,neto,cash);
            cart.getItems().clear(); aplicar.setSelected(false); recibido.clear(); pagos.selectToggle(pagos.getToggles().get(0));
            try { available.clear(); available.addAll(productoService.listar()); filter.run(); } catch(Exception ex) { logger.warn("Venta registrada; no se pudo refrescar catálogo",ex); confirm.setDisable(true); add.setDisable(true); }
            logger.info("Venta registrada: id={}, usuario={}, método={}, total={}",id,usuario,metodo,neto);
            mostrarRecibo(id);
        }));
        VBox left = card();
        left.getChildren().addAll(new Label("01  ·  Catálogo de productos"), search, category, catalog, new HBox(8,new Label("Cantidad"),qty,add));
        VBox right = card();
        right.getChildren().addAll(new Label("02  ·  Resumen de venta"),cart,new HBox(8,remove,clear),subtotal,new HBox(8,aplicar,descuento),rebajaLabel,total,new Separator(),new Label("03  ·  Método de pago"),metodos,efectivoBox,aviso,confirm);
        recalcular.run();
        HBox layout = new HBox(14, left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.setPrefWidth(350); left.setMinWidth(280);
        right.setPrefWidth(480); right.setMinWidth(390);
        v.getChildren().addAll(new HBox(10, new Label("Referencia del pedido:"), mesaCliente), layout);
        return v;
    }

    private Node reportes() throws Exception {
        VBox v = page("Historial y reportes", "Consulta las ventas registradas y exporta el resumen a Excel.");
        DatePicker from = new DatePicker(LocalDate.now().withDayOfMonth(1));
        DatePicker to = new DatePicker(LocalDate.now());
        TextField userFilter = new TextField();
        if ("CAJERO".equals(rol)) { userFilter.setText(usuario); userFilter.setDisable(true); }
        userFilter.setPromptText("Filtrar por usuario (opcional)");
        Button search = primary("Aplicar filtros");
        Button reset = secondary("Este mes");
        TableView<String[]> t = new TableView<>();
        String[] cols = { "N.º venta", "Fecha y hora", "Usuario", "Total" };
        for (int i = 0; i < cols.length; i++) {
            final int idx = i;
            TableColumn<String[], String> c = new TableColumn<>(cols[i]);
            c.setCellValueFactory(x -> new SimpleStringProperty(x.getValue()[idx]));
            c.setPrefWidth(new double[] { 95, 220, 150, 120 }[i]);
            t.getColumns().add(c);
        }
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(330);
        Label count = new Label();
        Label sum = new Label();
        sum.setStyle("-fx-font-size:21px;-fx-font-weight:800;-fx-text-fill:" + GREEN + ";");

        Runnable load = () -> run(() -> {
            t.getItems().clear();
            List<String[]> listaVentas = ventas.buscarVentas(from.getValue(), to.getValue(), userFilter.getText());
            BigDecimal total = BigDecimal.ZERO;
            for (String[] venta : listaVentas) {
                t.getItems().add(new String[] { venta[0], venta[1], venta[2], "S/ " + venta[3] });
                total = total.add(new BigDecimal(venta[3]));
            }
            count.setText("Ventas encontradas: " + t.getItems().size());
            sum.setText("Total vendido: S/ " + total.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
        });

        search.setOnAction(e -> {
            if (from.getValue() == null || to.getValue() == null || from.getValue().isAfter(to.getValue())) {
                new Alert(Alert.AlertType.WARNING, "Selecciona un rango de fechas válido.").showAndWait();
                return;
            }
            load.run();
        });
        reset.setOnAction(e -> {
            from.setValue(LocalDate.now().withDayOfMonth(1));
            to.setValue(LocalDate.now());
            if ("ADMIN".equals(rol)) userFilter.clear();
            load.run();
        });
        Button export = secondary("Exportar a Excel (.xlsx)");
        export.setOnAction(e -> run(() -> {
            if (t.getItems().isEmpty())
                throw new IllegalArgumentException("No hay ventas para exportar con los filtros actuales.");
            FileChooser f = new FileChooser();
            f.setInitialFileName("reporte_cafegest.xlsx");
            f.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
            File file = f.showSaveDialog(stage);
            if (file == null)
                return;
            exportarVentasExcel(t.getItems(), cols, from.getValue(), to.getValue(), userFilter.getText().trim(), file);
            new Alert(Alert.AlertType.INFORMATION, "Reporte exportado correctamente.").showAndWait();
        }));
        VBox filters = card();
        filters.getChildren().addAll(new Label("Filtros de consulta"),
                new HBox(10, new VBox(5, subtitle("Desde"), from), new VBox(5, subtitle("Hasta"), to),
                        new VBox(5, subtitle("Usuario"), userFilter), search, reset));
        VBox summary = card();
        summary.getChildren().addAll(count, sum);
        VBox history = card();
        Button recibo = secondary("Ver / imprimir recibo");
        recibo.setOnAction(e -> run(() -> {String[] row=t.getSelectionModel().getSelectedItem();if(row==null)throw new IllegalArgumentException("Selecciona una venta");mostrarRecibo(Integer.parseInt(row[0]));}));
        history.getChildren().addAll(new Label("Detalle de ventas"), t, new HBox(export,recibo));
        v.getChildren().addAll(filters, summary, history);
        load.run();
        return v;
    }

    private HBox filaRecibo(String a, String b, boolean fuerte) {
        Label l=new Label(a), r=new Label(b); l.setWrapText(true); l.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(l,Priority.ALWAYS); r.setMinWidth(Region.USE_PREF_SIZE);
        if(fuerte){l.setStyle("-fx-font-weight:bold;");r.setStyle("-fx-font-weight:bold;");}
        return new HBox(10,l,r);
    }

    private VBox disenarRecibo(GestionService.Recibo r, double ancho) {
        VBox papel=new VBox(9); papel.setPadding(new Insets(20)); papel.setPrefWidth(ancho); papel.setMaxWidth(ancho);
        papel.setStyle("-fx-background-color:white;-fx-font-family:Arial;-fx-font-size:12px;");
        Label marca=new Label("CAFÉGEST"); marca.setStyle("-fx-font-size:25px;-fx-font-weight:bold;-fx-text-fill:#174d3a;");
        Label nro=new Label(String.format("RECIBO INTERNO  ·  CG-%08d",r.id())); nro.setStyle("-fx-font-weight:bold;");
        VBox encabezado=new VBox(5,marca,nro,new Label("Gracias por tu compra")); encabezado.setAlignment(Pos.CENTER);
        papel.getChildren().addAll(encabezado,new Separator(),filaRecibo("Fecha",r.fecha(),false),filaRecibo("Atendido por",r.usuario(),false),filaRecibo("Pago",r.metodo(),false),new Separator(),filaRecibo("PRODUCTO / CANTIDAD","IMPORTE",true));
        for(var item:r.items()) {
            Label nombre=new Label(item.nombre()); nombre.setWrapText(true); nombre.setStyle("-fx-font-weight:bold;");
            papel.getChildren().addAll(nombre,filaRecibo(item.cantidad()+" × "+soles(item.precio()),soles(item.importe()),false));
        }
        papel.getChildren().addAll(new Separator(),filaRecibo("Subtotal",soles(r.subtotal()),false));
        if(r.descuento().signum()>0)papel.getChildren().add(filaRecibo("Descuento", "− "+soles(r.descuento()),false));
        HBox total=filaRecibo("TOTAL PAGADO",soles(r.total()),true); total.setStyle("-fx-background-color:#eef4ef;-fx-padding:12;-fx-font-size:15px;"); papel.getChildren().add(total);
        if(r.recibido()!=null)papel.getChildren().addAll(filaRecibo("Efectivo recibido",soles(r.recibido()),false),filaRecibo("Vuelto",soles(r.recibido().subtract(r.total())),false));
        Label pie=new Label("Documento interno · No es comprobante tributario"); pie.setWrapText(true); pie.setStyle("-fx-font-size:10px;-fx-text-fill:#66736c;");
        papel.getChildren().addAll(new Separator(),pie); return papel;
    }

    private void mostrarRecibo(int id) throws Exception {
        var r=GestionService.detalleRecibo(id);
        Dialog<ButtonType> dialog=new Dialog<>(); dialog.initOwner(stage);dialog.setTitle("Venta registrada · CG-"+String.format("%08d",id));
        ButtonType imprimir=new ButtonType("Imprimir / guardar PDF",ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().addAll(imprimir,ButtonType.CLOSE);
        ScrollPane scroll=new ScrollPane(disenarRecibo(r,390));scroll.setFitToWidth(true);scroll.setPrefViewportHeight(520);scroll.setPrefViewportWidth(410);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().lookupButton(imprimir).addEventFilter(javafx.event.ActionEvent.ACTION,e->{e.consume();run(()->{
            PrinterJob job=PrinterJob.createPrinterJob();if(job==null)throw new IllegalStateException("No hay impresora disponible");
            if(!job.showPrintDialog(stage)){job.cancelJob();return;}
            var layout=job.getJobSettings().getPageLayout();double ancho=Math.min(390,layout.getPrintableWidth());
            VBox print=disenarRecibo(r,ancho);new Scene(print);print.applyCss();print.resize(ancho,print.prefHeight(ancho));print.layout();
            if(print.getHeight()>layout.getPrintableHeight()){job.cancelJob();throw new IllegalArgumentException("El recibo excede la página. Selecciona papel más largo o A4.");}
            if(job.printPage(print))job.endJob();else job.cancelJob();
        });});
        dialog.showAndWait();
    }

    private Node caja() throws Exception {
        VBox v=page("Control de caja","Administra el efectivo de tu turno.");
        boolean abierta=GestionService.cajaAbierta(usuario);
        VBox estado=card();Label indicador=new Label(abierta?"●  CAJA ABIERTA":"●  CAJA CERRADA");indicador.getStyleClass().add(abierta?"status-open":"status-closed");
        estado.getChildren().addAll(indicador,title(usuario));
        if(abierta){
            estado.getChildren().add(subtitle(GestionService.caja(usuario,null)));
            VBox cierre=card();TextField contado=campoImporte("0.00");Button cerrar=primary("Cerrar turno");
            cerrar.setOnAction(e->run(()->{BigDecimal monto=importe(contado.getText(),false);if(new Alert(Alert.AlertType.CONFIRMATION,"¿Cerrar caja con "+soles(monto)+" de efectivo contado?",ButtonType.OK,ButtonType.CANCEL).showAndWait().orElse(ButtonType.CANCEL)==ButtonType.OK){String resultado=GestionService.caja(usuario,monto);new Alert(Alert.AlertType.INFORMATION,resultado).showAndWait();if("CAJERO".equals(rol))login();else navigate(8);}}));
            cierre.getChildren().addAll(title("Cierre de turno"),subtitle("Cuenta físicamente el efectivo antes de cerrar."),new Label("Efectivo contado (S/)"),contado,cerrar);v.getChildren().addAll(estado,cierre);
        }else{Button abrir=primary("Abrir turno");abrir.setOnAction(e->run(()->{if(solicitarApertura())navigate(8);}));estado.getChildren().add(abrir);v.getChildren().add(estado);}
        return v;
    }

    private Node gestion() throws Exception {
        VBox v=page("Análisis y finanzas","Indicadores calculados desde PostgreSQL; costos desconocidos no se estiman.");
        if(!"ADMIN".equals(rol)){v.getChildren().add(new Label("Acceso reservado al administrador"));return v;}
        ComboBox<String> tipo=new ComboBox<>(FXCollections.observableArrayList("Ventas por día","Métodos de pago","Ventas por hora","Ventas por cajero","Productos vendidos","Inventario valorizado","Kardex","Gastos","Resultado operativo"));
        tipo.setValue("Ventas por día");
        DatePicker desde=new DatePicker(LocalDate.now().withDayOfMonth(1)),hasta=new DatePicker(LocalDate.now());
        TableView<String[]> tabla=new TableView<>();tabla.setPrefHeight(300);tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        CategoryAxis x=new CategoryAxis();NumberAxis y=new NumberAxis();BarChart<String,Number> chart=new BarChart<>(x,y);chart.setAnimated(false);chart.setLegendVisible(false);chart.setPrefHeight(240);
        GestionService.Reporte[] actual=new GestionService.Reporte[1];
        Runnable cargar=()->run(()->{
            var r=GestionService.consultar(tipo.getValue(),desde.getValue(),hasta.getValue());actual[0]=r;
            tabla.getColumns().clear();for(int i=0;i<r.columnas().length;i++){final int j=i;TableColumn<String[],String> col=new TableColumn<>(r.columnas()[i]);col.setCellValueFactory(a->new SimpleStringProperty(a.getValue()[j]));tabla.getColumns().add(col);}tabla.getItems().setAll(r.filas());
            chart.getData().clear();XYChart.Series<String,Number> serie=new XYChart.Series<>();
            if(Set.of("Ventas por día","Métodos de pago","Ventas por hora","Ventas por cajero","Productos vendidos").contains(tipo.getValue())){for(String[] row:r.filas())serie.getData().add(new XYChart.Data<>(row[0],new BigDecimal(row[2])));chart.getData().add(serie);chart.setTitle("Importe S/ (productos: antes de descuentos)");chart.setVisible(true);chart.setManaged(true);}else{chart.setVisible(false);chart.setManaged(false);}
        });
        Button consultar=primary("Consultar");consultar.setOnAction(e->cargar.run());
        Button excel=secondary("Exportar Excel");excel.setOnAction(e->run(()->{
            if(actual[0]==null)return;FileChooser fc=new FileChooser();fc.setInitialFileName("analisis.xlsx");fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel","*.xlsx"));File file=fc.showSaveDialog(stage);if(file==null)return;
            try(XSSFWorkbook wb=new XSSFWorkbook();FileOutputStream out=new FileOutputStream(file)){var sheet=wb.createSheet("Reporte");var header=sheet.createRow(0);for(int i=0;i<actual[0].columnas().length;i++)header.createCell(i).setCellValue(actual[0].columnas()[i]);int n=1;for(String[] row:actual[0].filas()){var rr=sheet.createRow(n++);for(int i=0;i<row.length;i++)rr.createCell(i).setCellValue(row[i]);}for(int i=0;i<actual[0].columnas().length;i++)sheet.autoSizeColumn(i);wb.write(out);}
        }));
        ComboBox<Producto> producto=new ComboBox<>(FXCollections.observableArrayList(productoService.listar()));producto.setConverter(new javafx.util.StringConverter<Producto>(){public String toString(Producto p){return p==null?"":p.nombre();}public Producto fromString(String s){return null;}});producto.setPromptText("Producto");
        TextField costo=new TextField();costo.setPromptText("Costo unitario S/");Button guardarCosto=secondary("Guardar costo");guardarCosto.setOnAction(e->run(()->{if(producto.getValue()==null)throw new IllegalArgumentException("Selecciona producto");GestionService.costo(producto.getValue().id(),new BigDecimal(costo.getText()));cargar.run();}));
        TextField concepto=new TextField();concepto.setPromptText("Concepto del gasto");TextField monto=new TextField();monto.setPromptText("Monto S/");Button gasto=secondary("Registrar gasto");gasto.setOnAction(e->run(()->{GestionService.gasto(usuario,concepto.getText(),new BigDecimal(monto.getText()));concepto.clear();monto.clear();cargar.run();}));
        VBox filtros=card(); filtros.getChildren().addAll(title("Explorar indicadores"),new FlowPane(8,8,new VBox(5,subtitle("Reporte"),tipo),new VBox(5,subtitle("Desde"),desde),new VBox(5,subtitle("Hasta"),hasta)),new HBox(8,consultar,excel));
        VBox datos=card(); datos.getChildren().addAll(chart,tabla);
        VBox costos=card(); costos.getChildren().addAll(title("Costo de productos"),subtitle("Se aplica a las ventas futuras"),new FlowPane(8,8,producto,costo,guardarCosto));
        VBox gastos=card(); gastos.getChildren().addAll(title("Gastos operativos"),new FlowPane(8,8,concepto,monto,gasto));
        v.getChildren().addAll(filtros,datos,costos,gastos);cargar.run();return v;
    }

    private Node usuarios() throws Exception {
        if (!"ADMIN".equals(rol)) {
            return page("Usuarios", "Acceso denegado. Solo los administradores pueden gestionar otras cuentas.");
        }

        VBox v = page("Usuarios", "Gestiona los accesos al sistema para meseros y otros administradores.");

        TableView<Usuario> t = new TableView<>();
        String[] cols = { "ID", "Usuario", "Rol", "Estado" };
        List<Function<Usuario, String>> fs = List.of(u -> "" + u.id(), Usuario::username, Usuario::rol,
                u -> u.activo() ? "Activo" : "Inactivo");

        for (int i = 0; i < cols.length; i++) {
            final int j = i;
            TableColumn<Usuario, String> c = new TableColumn<>(cols[i]);
            c.setCellValueFactory(d -> new SimpleStringProperty(fs.get(j).apply(d.getValue())));
            c.setPrefWidth(new double[] { 60, 250, 150, 100 }[i]);

            // Colorear el estado
            if (i == 3) {
                c.setCellFactory(col -> new TableCell<>() {
                    @Override
                    protected void updateItem(String value, boolean empty) {
                        super.updateItem(value, empty);
                        setText(empty ? null : value);
                        if (empty || getTableRow() == null || getTableRow().getItem() == null)
                            setStyle("");
                        else
                            setStyle("Inactivo".equals(value) ? "-fx-text-fill:#B42318;-fx-font-weight:bold;"
                                    : "-fx-text-fill:" + GREEN + ";-fx-font-weight:bold;");
                    }
                });
            }
            t.getColumns().add(c);
        }
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(280);

        List<Usuario> all = new ArrayList<>(usuarioService.listar());
        t.getItems().setAll(all);

        TextField nombre = new TextField();
        nombre.setPromptText("Nombre de usuario");
        PasswordField pass = new PasswordField();
        pass.setPromptText("Contraseña (mínimo 6 caracteres)");
        ComboBox<String> roles = new ComboBox<>(FXCollections.observableArrayList("ADMIN", "CAJERO"));
        roles.setPromptText("Rol");
        HBox fields = new HBox(10, nombre, pass, roles);
        for (Node n : fields.getChildren())
            HBox.setHgrow(n, Priority.ALWAYS);

        Button save = primary("Registrar usuario");
        Button toggleState = secondary("Activar / Desactivar cuenta");

        Runnable refresh = () -> {
            try {
                all.clear();
                all.addAll(usuarioService.listar());
                t.getItems().setAll(all);
            } catch (Exception ex) {
                error(ex);
            }
        };

        save.setOnAction(e -> run(() -> {
            if (nombre.getText().isBlank() || pass.getText().isBlank() || roles.getValue() == null)
                throw new IllegalArgumentException("Completa todos los campos para registrar.");
            if (pass.getText().length() < 6)
                throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
            usuarioService.registrar(nombre.getText().trim(), pass.getText(), roles.getValue());
            refresh.run();
            nombre.clear();
            pass.clear();
            roles.setValue(null);
            new Alert(Alert.AlertType.INFORMATION, "Usuario registrado exitosamente.").showAndWait();
        }));

        toggleState.setOnAction(e -> run(() -> {
            Usuario u = t.getSelectionModel().getSelectedItem();
            if (u == null)
                throw new IllegalArgumentException("Selecciona un usuario de la tabla.");
            if (u.username().equals(usuario))
                throw new IllegalArgumentException("Seguridad: No puedes cambiar el estado de tu propia cuenta.");

            String accion = u.activo() ? "desactivar" : "activar";
            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                    "¿Seguro que deseas " + accion + " la cuenta de " + u.username() + "?", ButtonType.CANCEL,
                    ButtonType.OK);
            a.setHeaderText("Confirmar acción");
            if (a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
                usuarioService.cambiarEstado(u.id(), !u.activo());
                refresh.run();
            }
        }));

        VBox editor = card();
        editor.getChildren().addAll(new Label("Registrar nuevo usuario"), fields, new HBox(10, save, toggleState));

        v.getChildren().addAll(t, editor);
        return v;
    }

    private Node comandas() throws Exception {
        VBox v = page("Comandas", "Sigue cada pedido desde que entra a cocina hasta que se entrega.");
        TableView<Comanda> t = new TableView<>();
        t.setPlaceholder(new Label("No hay comandas activas. Las ventas confirmadas aparecerán aquí."));
        String[] cols = { "Comanda", "Venta", "Mesa / Cliente", "Productos", "Estado", "Hora" };
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss");
        List<Function<Comanda, String>> fs = List.of(
                c -> "#" + c.id(),
                c -> c.ventaId() == null ? "—" : "#" + c.ventaId(),
                Comanda::mesa,
                Comanda::pedido,
                c -> c.estado().etiqueta(),
                c -> c.fecha() == null ? "—" : sdf.format(c.fecha()));
        for (int i = 0; i < cols.length; i++) {
            final int j = i;
            TableColumn<Comanda, String> c = new TableColumn<>(cols[i]);
            c.setCellValueFactory(d -> new SimpleStringProperty(fs.get(j).apply(d.getValue())));
            c.setPrefWidth(new double[] { 80, 75, 160, 300, 135, 85 }[i]);
            if (i == 4) {
                c.setCellFactory(col -> new TableCell<>() {
                    @Override
                    protected void updateItem(String value, boolean empty) {
                        super.updateItem(value, empty);
                        setText(empty ? null : value);
                        if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                            setStyle("");
                        } else {
                            EstadoComanda estado = getTableRow().getItem().estado();
                            String color = switch (estado) {
                                case PENDIENTE -> "#9A5B08";
                                case PREPARANDO -> "#2457A6";
                                case LISTO -> GREEN;
                                case ENTREGADO -> MUTED;
                            };
                            setStyle("-fx-text-fill:" + color + ";-fx-font-weight:bold;");
                        }
                    }
                });
            }
            t.getColumns().add(c);
        }
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPrefHeight(380);
        Runnable refresh = () -> {
            try {
                t.getItems().setAll(comandaService.listarActivas());
            } catch (Exception ex) {
                error(ex);
            }
        };
        Button prepare = secondary("Iniciar preparación");
        Button ready = secondary("Marcar como listo");
        Button deliver = secondary("Marcar como entregado");
        Button reload = secondary("Actualizar");
        prepare.setDisable(true);
        ready.setDisable(true);
        deliver.setDisable(true);
        t.getSelectionModel().selectedItemProperty().addListener((o, previous, selected) -> {
            prepare.setDisable(selected == null || selected.estado() != EstadoComanda.PENDIENTE);
            ready.setDisable(selected == null || selected.estado() != EstadoComanda.PREPARANDO);
            deliver.setDisable(selected == null || selected.estado() != EstadoComanda.LISTO);
        });
        prepare.setOnAction(e -> cambiarEstadoComanda(t, EstadoComanda.PENDIENTE, EstadoComanda.PREPARANDO, refresh));
        ready.setOnAction(e -> cambiarEstadoComanda(t, EstadoComanda.PREPARANDO, EstadoComanda.LISTO, refresh));
        deliver.setOnAction(e -> cambiarEstadoComanda(t, EstadoComanda.LISTO, EstadoComanda.ENTREGADO, refresh));
        reload.setOnAction(e -> refresh.run());
        Label hint = subtitle(
                "Las comandas se crean al confirmar una venta y quedan vinculadas a ella. Avanza cada pedido por sus estados.");
        v.getChildren().addAll(hint, t, new HBox(10, prepare, ready, deliver, reload));
        refresh.run();
        return v;
    }

    private void cambiarEstadoComanda(TableView<Comanda> table, EstadoComanda actual,
            EstadoComanda siguiente, Runnable refresh) {
        run(() -> {
            Comanda selected = table.getSelectionModel().getSelectedItem();
            if (selected == null)
                throw new IllegalArgumentException("Selecciona una comanda.");
            if (selected.estado() != actual)
                throw new IllegalArgumentException("Actualiza la lista: el estado de esta comanda ya cambió.");
            comandaService.cambiarEstado(selected.id(), actual, siguiente);
            refresh.run();
        });
    }

    private void exportarVentasExcel(List<String[]> ventasExportadas, String[] columnas, LocalDate desde,
            LocalDate hasta, String usuarioFiltrado, File archivo) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(archivo)) {
            Sheet hoja = wb.createSheet("Ventas");
            Font tituloFont = wb.createFont();
            tituloFont.setBold(true);
            tituloFont.setFontHeightInPoints((short) 16);
            tituloFont.setColor(IndexedColors.WHITE.getIndex());
            CellStyle tituloStyle = wb.createCellStyle();
            tituloStyle.setFont(tituloFont);
            tituloStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            tituloStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row titulo = hoja.createRow(0);
            titulo.setHeightInPoints(28);
            org.apache.poi.ss.usermodel.Cell tituloCelda = titulo.createCell(0);
            tituloCelda.setCellValue("CaféGest | Reporte de ventas");
            tituloCelda.setCellStyle(tituloStyle);
            hoja.addMergedRegion(new CellRangeAddress(0, 0, 0, columnas.length - 1));
            Row filtros = hoja.createRow(1);
            String detalleFiltros = "Periodo: " + desde + " al " + hasta
                    + (usuarioFiltrado.isBlank() ? "" : " | Usuario: " + usuarioFiltrado);
            filtros.createCell(0).setCellValue(detalleFiltros);
            hoja.addMergedRegion(new CellRangeAddress(1, 1, 0, columnas.length - 1));
            Font encabezadoFont = wb.createFont();
            encabezadoFont.setBold(true);
            encabezadoFont.setColor(IndexedColors.DARK_GREEN.getIndex());
            CellStyle encabezadoStyle = wb.createCellStyle();
            encabezadoStyle.setFont(encabezadoFont);
            encabezadoStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            encabezadoStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row encabezado = hoja.createRow(2);
            for (int i = 0; i < columnas.length; i++) {
                org.apache.poi.ss.usermodel.Cell celda = encabezado.createCell(i);
                celda.setCellValue(columnas[i]);
                celda.setCellStyle(encabezadoStyle);
            }
            CellStyle fechaStyle = wb.createCellStyle();
            fechaStyle.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
            CellStyle montoStyle = wb.createCellStyle();
            montoStyle.setDataFormat(wb.createDataFormat().getFormat("\"S/ \"#,##0.00"));
            int fila = 3;
            for (String[] venta : ventasExportadas) {
                Row registro = hoja.createRow(fila++);
                registro.createCell(0).setCellValue(Long.parseLong(venta[0]));
                org.apache.poi.ss.usermodel.Cell fecha = registro.createCell(1);
                fecha.setCellValue(Timestamp.valueOf(venta[1]));
                fecha.setCellStyle(fechaStyle);
                registro.createCell(2).setCellValue(venta[2]);
                org.apache.poi.ss.usermodel.Cell monto = registro.createCell(3);
                monto.setCellValue(new BigDecimal(venta[3].replace("S/ ", "")).doubleValue());
                monto.setCellStyle(montoStyle);
            }
            int ultimaFilaDatos = fila - 1;
            hoja.setAutoFilter(new CellRangeAddress(2, ultimaFilaDatos, 0, columnas.length - 1));
            hoja.createFreezePane(0, 3);
            Font totalFont = wb.createFont();
            totalFont.setBold(true);
            CellStyle totalStyle = wb.createCellStyle();
            totalStyle.setFont(totalFont);
            Row total = hoja.createRow(fila);
            org.apache.poi.ss.usermodel.Cell etiquetaTotal = total.createCell(0);
            etiquetaTotal.setCellValue("Total de ventas");
            etiquetaTotal.setCellStyle(totalStyle);
            hoja.addMergedRegion(new CellRangeAddress(fila, fila, 0, 2));
            org.apache.poi.ss.usermodel.Cell suma = total.createCell(3);
            suma.setCellFormula("SUM(D4:D" + (ultimaFilaDatos + 1) + ")");
            suma.setCellStyle(montoStyle);
            for (int i = 0; i < columnas.length; i++) {
                hoja.autoSizeColumn(i);
                hoja.setColumnWidth(i, Math.min(hoja.getColumnWidth(i) + 512, 40 * 256));
            }
            wb.write(out);
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action a) {
        try {
            a.run();
        } catch (Exception e) {
            error(e);
        }
    }

    private void error(Exception e) {
        logger.error("Se produjo una excepción en el sistema: ", e);
        new Alert(Alert.AlertType.ERROR, e.getMessage() == null ? e.toString() : e.getMessage()).showAndWait();
    }

    public static void main(String[] args) {
        launch(args);
    }
}