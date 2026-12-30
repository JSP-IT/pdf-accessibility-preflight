package fi.jspit.pdfpreflight.desktop;

import fi.jspit.pdfpreflight.Main;
import fi.jspit.pdfpreflight.Reports;
import java.util.List;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/** The window. Files given on the command line are opened at once. */
public final class PreflightApp extends Application {
    private MainView view;

    @Override
    public void start(Stage stage) {
        Main.quietLibraries();
        view = new MainView();
        Scene scene = new Scene(view, 1080, 720);
        scene.getStylesheets().add(MainView.class.getResource("app.css").toExternalForm());
        view.dark(Platform.getPreferences().getColorScheme() == ColorScheme.DARK);
        Platform.getPreferences().colorSchemeProperty().addListener((o, was, now) -> view.dark(now == ColorScheme.DARK));
        stage.setTitle(Reports.NAME);
        stage.getIcons().add(new Image(MainView.class.getResourceAsStream("icon.png")));
        stage.setMinWidth(640);
        stage.setMinHeight(420);
        stage.setScene(scene);
        stage.show();
        List<Path> given = getParameters().getUnnamed().stream().map(Path::of).toList();
        if (!given.isEmpty()) view.open(given);
    }

    @Override
    public void stop() {
        view.close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
