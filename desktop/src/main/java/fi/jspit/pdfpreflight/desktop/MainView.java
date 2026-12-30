package fi.jspit.pdfpreflight.desktop;

import fi.jspit.pdfpreflight.Checks;
import fi.jspit.pdfpreflight.DocumentReport;
import fi.jspit.pdfpreflight.Evidence;
import fi.jspit.pdfpreflight.Finding;
import fi.jspit.pdfpreflight.Inspector;
import fi.jspit.pdfpreflight.Limits;
import fi.jspit.pdfpreflight.Reports;
import fi.jspit.pdfpreflight.Status;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToolBar;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;

/** The list of documents, the results of the chosen one, and saving a report. */
final class MainView extends BorderPane {
    private static final int MAX_FILES = 10_000;

    /** A document with the place it came from. The place stays in the window and is not in the reports. */
    record Item(Path path, DocumentReport report) {}

    final ObservableList<Item> items = FXCollections.observableArrayList();
    final ListView<Item> list = new ListView<>(items);
    final Label message = new Label();
    private final VBox details = new VBox();
    private final ProgressBar progress = new ProgressBar();
    private final Button stop = new Button("S_top");
    private final Button save = new Button("_Save report…");
    private final Button clear = new Button("_Clear list");
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "documents");
        t.setDaemon(true);
        return t;
    });
    private Future<?> running;

    MainView() {
        getStyleClass().add("main");
        Button files = new Button("_Open PDF files…");
        files.setDefaultButton(true);
        files.setOnAction(e -> chooseFiles());
        Button folder = new Button("Open _folder…");
        folder.setOnAction(e -> chooseFolder());
        save.setOnAction(e -> chooseReport());
        clear.setOnAction(e -> items.clear());
        stop.setOnAction(e -> stop());
        save.disableProperty().bind(Bindings.isEmpty(items).or(progress.visibleProperty()));
        clear.disableProperty().bind(Bindings.isEmpty(items).or(progress.visibleProperty()));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Button about = new Button("_About");
        about.setOnAction(e -> about());
        setTop(new ToolBar(files, folder, new Separator(Orientation.VERTICAL), save, clear, gap, about));

        list.setAccessibleText("Documents");
        list.setPlaceholder(new Label("No documents"));
        list.setCellFactory(l -> new DocumentCell());
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> show(now));
        details.getStyleClass().add("details");
        ScrollPane scroll = new ScrollPane(details);
        scroll.setFitToWidth(true);
        SplitPane split = new SplitPane(list, scroll);
        split.setDividerPositions(0.3);
        SplitPane.setResizableWithParent(list, false);
        setCenter(split);

        progress.setVisible(false);
        progress.setAccessibleText("Progress");
        stop.visibleProperty().bind(progress.visibleProperty());
        progress.managedProperty().bind(progress.visibleProperty());
        stop.managedProperty().bind(progress.visibleProperty());
        HBox bottom = new HBox(progress, stop, message);
        bottom.getStyleClass().add("bottom");
        setBottom(bottom);
        message.setText("Documents are only read, and only on this computer.");

        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        setOnDragDropped(e -> {
            open(e.getDragboard().getFiles().stream().map(File::toPath).toList());
            e.setDropCompleted(true);
            e.consume();
        });
        show(null);
    }

    void dark(boolean on) {
        getStyleClass().remove("dark");
        if (on) getStyleClass().add("dark");
    }

    void close() {
        worker.shutdownNow();
    }

    private void stop() {
        if (running != null) running.cancel(true);
    }

    boolean busy() {
        return progress.isVisible();
    }

    /** Inspects files, and the PDF files right inside folders, one after another without stopping the window. */
    void open(List<Path> chosen) {
        if (busy() || chosen.isEmpty()) return;
        progress.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
        progress.setVisible(true);
        message.setText("Looking at the documents…");
        running = worker.submit(() -> {
            int done = 0;
            String end = null;
            try {
                List<Path> files = files(chosen);
                if (files.isEmpty()) end = "No PDF files were found.";
                Inspector inspector = new Inspector(Limits.DEFAULT);
                for (Path p : files) {
                    DocumentReport r = inspector.inspect(p, p.getFileName().toString());
                    int count = ++done;
                    Platform.runLater(() -> {
                        add(new Item(p, r));
                        progress.setProgress((double) count / files.size());
                        message.setText(count + " of " + files.size());
                    });
                }
            } catch (InterruptedException e) {
                end = "Stopped.";
            } catch (IOException | UncheckedIOException e) {
                end = "The folder could not be read.";
            }
            String text = end;
            Platform.runLater(() -> {
                progress.setVisible(false);
                message.setText(text != null ? text : Reports.summary(reports()));
            });
        });
    }

    private void add(Item item) {
        // The same file again takes the place of its earlier result.
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).path.equals(item.path)) {
                items.set(i, item);
                return;
            }
        }
        items.add(item);
        if (list.getSelectionModel().isEmpty()) list.getSelectionModel().selectFirst();
    }

    private static List<Path> files(List<Path> chosen) throws IOException {
        List<Path> out = new ArrayList<>();
        for (Path p : chosen) {
            Path full = p.toAbsolutePath().normalize();
            if (!Files.isDirectory(full)) {
                out.add(full);
                continue;
            }
            try (Stream<Path> inside = Files.list(full)) {
                inside.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf") && Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)).sorted().limit(MAX_FILES).forEach(out::add);
            }
        }
        return out;
    }

    List<DocumentReport> reports() {
        return items.stream().map(Item::report).toList();
    }

    private void chooseFiles() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open PDF files");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF documents", "*.pdf", "*.PDF"));
        List<File> files = chooser.showOpenMultipleDialog(getScene().getWindow());
        if (files != null) open(files.stream().map(File::toPath).toList());
    }

    private void chooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Open a folder");
        File folder = chooser.showDialog(getScene().getWindow());
        if (folder != null) open(List.of(folder.toPath()));
    }

    private void chooseReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save report");
        chooser.setInitialFileName("pdf-preflight-report.html");
        FileChooser.ExtensionFilter html = new FileChooser.ExtensionFilter("HTML for people", "*.html");
        FileChooser.ExtensionFilter json = new FileChooser.ExtensionFilter("JSON for programs", "*.json");
        chooser.getExtensionFilters().addAll(html, json);
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file != null) save(file.toPath(), chooser.getSelectedExtensionFilter() == json);
    }

    /** The ending of the name decides the format, and the chosen filter only when there is none. */
    void save(Path file, boolean jsonChosen) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) {
            message.setText("A report cannot be written to a .pdf file.");
            return;
        }
        boolean json = name.endsWith(".json") || jsonChosen && !name.endsWith(".html") && !name.endsWith(".htm");
        try {
            Files.writeString(file, json ? Reports.json(reports(), Instant.now()) : Reports.html(reports(), Instant.now()));
            message.setText("The report was saved: " + file.getFileName());
        } catch (IOException e) {
            message.setText("The report could not be saved.");
        }
    }

    private void about() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "", ButtonType.CLOSE);
        alert.initOwner(getScene().getWindow());
        alert.setTitle("About");
        alert.setHeaderText(Reports.NAME + " " + Reports.VERSION);
        Label text = new Label("By JSP-IT Solutions. Apache License 2.0.\nThe licences of the libraries are in the folder of the application.\n\n" + Checks.NOTICE);
        text.setWrapText(true);
        text.setMaxWidth(460);
        alert.getDialogPane().setContent(text);
        alert.show();
    }

    // The results of one document

    private static Label text(String text, String... classes) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().addAll(classes);
        return l;
    }

    private void show(Item item) {
        details.getChildren().clear();
        if (item == null) {
            details.getChildren().addAll(text("Look at the structure of PDF documents", "document-title"),
                text("Open files or a folder, or drop them here. The tool tells whether a document has a title, a language, tags, headings in order and alternate texts."),
                text(Checks.NOTICE, "notice"));
            return;
        }
        DocumentReport r = item.report;
        details.getChildren().add(text(r.file(), "document-title"));
        if (!r.inspected()) {
            details.getChildren().add(row("Not inspected", "missing", new VBox(text(r.problem().message()))));
            return;
        }
        String facts = Reports.facts(r);
        if (!facts.isEmpty()) details.getChildren().add(text(facts));
        details.getChildren().add(text(Checks.NOTICE, "notice"));
        r.findings().forEach(f -> details.getChildren().add(finding(f)));
        VBox review = new VBox();
        review.getStyleClass().add("review");
        Checks.HUMAN_REVIEW.forEach(q -> review.getChildren().add(text("•  " + q)));
        details.getChildren().addAll(text("What a person must check", "subtitle"), review);
    }

    private static Node finding(Finding f) {
        VBox body = new VBox(text(f.title(), "check"), text(f.message()));
        if (!f.evidence().isEmpty()) {
            VBox places = new VBox();
            for (Evidence e : f.evidence()) places.getChildren().add(text("•  " + Reports.place(e)));
            if (f.evidenceTotal() > f.evidence().size()) places.getChildren().add(text("and " + (f.evidenceTotal() - f.evidence().size()) + " more"));
            TitledPane pane = new TitledPane("Places: " + f.evidenceTotal(), places);
            pane.setExpanded(f.evidence().size() <= 3);
            pane.setAnimated(false);
            body.getChildren().add(pane);
        }
        return row(f.status().label(), style(f.status()), body);
    }

    private static Node row(String status, String style, VBox body) {
        String sign = switch (style) {
            case "missing" -> "✕ ";
            case "warning" -> "! ";
            case "found" -> "✓ ";
            default -> "– ";
        };
        Label label = new Label(sign + status);
        label.setAccessibleText(status);
        label.getStyleClass().addAll("status", style);
        label.setMinWidth(120);
        HBox.setHgrow(body, Priority.ALWAYS);
        HBox row = new HBox(label, body);
        row.getStyleClass().add("finding");
        return row;
    }

    private static String style(Status s) {
        return switch (s) {
            case FOUND -> "found";
            case MISSING -> "missing";
            case WARNING -> "warning";
            case NOT_CHECKED -> "not-checked";
        };
    }

    private static final class DocumentCell extends ListCell<Item> {
        @Override
        protected void updateItem(Item item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            DocumentReport r = item.report;
            long warnings = r.count(Status.WARNING);
            String result = r.inspected() ? r.count(Status.MISSING) + " missing, " + warnings + (warnings == 1 ? " warning" : " warnings") : "Not inspected";
            Label name = new Label(r.file());
            name.getStyleClass().add("check");
            setGraphic(new VBox(name, new Label(result)));
            setAccessibleText(r.file() + ". " + result);
        }
    }
}
