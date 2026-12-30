package fi.jspit.pdfpreflight.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fi.jspit.pdfpreflight.Main;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

class MainViewTest {
    private static final Path EXAMPLES = Path.of(System.getProperty("examples"));
    @TempDir Path folder;
    private MainView view;
    private Stage stage;

    @BeforeAll
    static void toolkit() throws Exception {
        Main.quietLibraries();
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(ready::countDown);
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static <T> T fx(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    @BeforeEach
    void window() throws Exception {
        fx(() -> {
            view = new MainView();
            Scene scene = new Scene(view, 1080, 720);
            scene.getStylesheets().add(MainView.class.getResource("app.css").toExternalForm());
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(() -> {
            view.close();
            stage.close();
            return null;
        });
    }

    private void open(Path... paths) throws Exception {
        fx(() -> {
            view.open(List.of(paths));
            return null;
        });
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (fx(view::busy)) {
            assertTrue(System.nanoTime() < end, "the documents take too long");
            Thread.sleep(20);
        }
    }

    private boolean shown(String text) throws Exception {
        return fx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            return java.util.stream.Stream.of(".label", ".titled-pane").flatMap(c -> view.lookupAll(c).stream()).anyMatch(n -> n instanceof Labeled l && l.getText() != null && l.getText().contains(text));
        });
    }

    @Test
    void aFolderIsOpenedAndTheResultsAreShown() throws Exception {
        assertTrue(shown("Open files or a folder"));
        open(EXAMPLES);
        assertEquals(3, view.items.size());
        assertTrue(shown("What a person must check"));
        assertTrue(shown("does not show that a document is accessible"));
        fx(() -> {
            view.list.getSelectionModel().select(1);
            return null;
        });
        assertTrue(shown("Places: 2") && shown("chart2.png"));
        // The same files again do not make new lines.
        open(EXAMPLES.resolve("untagged.pdf"));
        assertEquals(3, view.items.size());
        assertTrue(view.message.getText().startsWith("3 documents: "));
    }

    @Test
    void troubleIsTold() throws Exception {
        open(Files.writeString(folder.resolve("note.pdf"), "not a pdf"));
        assertTrue(shown("Not inspected") && shown("The file is not a PDF document."));
        open(Files.createDirectory(folder.resolve("empty")));
        assertEquals("No PDF files were found.", view.message.getText());
        // Markup in a name is only text.
        Path odd = Files.copy(EXAMPLES.resolve("untagged.pdf"), folder.resolve("a&b;'.pdf"));
        open(odd);
        assertEquals("a&b;'.pdf", view.items.getLast().report().file());
    }

    @Test
    void reportsAreSaved() throws Exception {
        open(EXAMPLES.resolve("faulty-tags.pdf"));
        fx(() -> {
            view.save(folder.resolve("r.html"), false);
            view.save(folder.resolve("r.json"), false);
            view.save(folder.resolve("wrong.pdf"), false);
            return null;
        });
        assertTrue(Files.readString(folder.resolve("r.html")).startsWith("<!doctype html>"));
        String json = Files.readString(folder.resolve("r.json"));
        assertTrue(json.startsWith("{"));
        assertFalse(json.contains(EXAMPLES.toString()), "the folder of the user is not in the report");
        assertFalse(Files.exists(folder.resolve("wrong.pdf")));
    }

    /** ./gradlew :desktop:test -Pscreenshots --tests "*MainViewTest*" */
    @Test
    @EnabledIfSystemProperty(named = "screenshots", matches = ".+")
    void screenshots() throws Exception {
        open(EXAMPLES);
        fx(() -> {
            view.list.getSelectionModel().select(1);
            return null;
        });
        picture("window.png");
        fx(() -> {
            view.dark(true);
            view.list.getSelectionModel().select(0);
            return null;
        });
        picture("window-dark.png");
    }

    private void picture(String name) throws Exception {
        Thread.sleep(300);
        BufferedImage image = fx(() -> {
            WritableImage shot = stage.getScene().snapshot(null);
            int w = (int) shot.getWidth();
            int h = (int) shot.getHeight();
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setRGB(x, y, shot.getPixelReader().getArgb(x, y));
            return out;
        });
        Path out = Files.createDirectories(Path.of(System.getProperty("screenshots"))).resolve(name);
        ImageIO.write(image, "png", out.toFile());
    }
}
