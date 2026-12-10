package client;

import com.google.gson.Gson;
import jakarta.websocket.ClientEndpoint;
import jakarta.websocket.ContainerProvider;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.OnMessage;
import jakarta.websocket.Session;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;
import java.util.function.Consumer;

@ClientEndpoint
public class WebSocketCommunicator {
    private final Gson gson = new Gson();
    private final Consumer<ServerMessage> messageHandler;
    private final Session session;

    public WebSocketCommunicator(URI uri, Consumer<ServerMessage> messageHandler)
            throws DeploymentException, IOException {
        this.messageHandler = messageHandler;
        this.session = ContainerProvider.getWebSocketContainer()
                .connectToServer(this, uri);
    }

    @OnMessage
    public void onMessage(String json) {
        ServerMessage message = gson.fromJson(json, ServerMessage.class);
        messageHandler.accept(message);
    }

    public void send(UserGameCommand command) throws IOException {
        session.getBasicRemote().sendText(gson.toJson(command));
    }

    public void close() throws IOException {
        session.close();
    }
}