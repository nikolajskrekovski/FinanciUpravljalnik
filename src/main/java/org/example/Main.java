package org.example;

import org.example.db.Database;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class Main extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader fxml = new FXMLLoader(getClass().getResource("/layout.fxml"));
        Scene scene = new Scene(fxml.load());

        stage.setScene(scene);
        stage.setTitle("Finance Manager");
        stage.show();
    }

    public static void main(String[] args) {
        Database.initialize();
        launch();
    }
}
