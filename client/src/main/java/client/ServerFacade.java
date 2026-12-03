package client;

import com.google.gson.Gson;
import model.AuthData;
import model.UserData;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class ServerFacade {
    private final String serverUrl;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final Gson gson = new Gson();

    public ServerFacade(int port) {
        serverUrl = "http://localhost:" + port;
    }

    public AuthData register(String username, String password, String email)
            throws IOException, InterruptedException {
        var user = new UserData(username, password, email);
        var request = HttpRequest.newBuilder(URI.create(serverUrl + "/user"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(user)))
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 403) {
            throw new IOException("That username is already taken.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Registration failed. Check your information and try again.");
        }

        return gson.fromJson(response.body(), AuthData.class);
    }
}