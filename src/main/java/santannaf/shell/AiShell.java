package santannaf.shell;

import org.jline.reader.LineReaderBuilder;
import org.jline.terminal.Terminal;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.shell.standard.ShellCommandGroup;
import org.springframework.shell.standard.ShellComponent;
import org.springframework.shell.standard.ShellMethod;
import org.springframework.shell.standard.ShellOption;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@ShellComponent
@ShellCommandGroup(value = "ai")
public class AiShell {
    private final ChatClient.Builder chatClientBuilder;
    private final Terminal terminal;

    private String systemPrompt =
            "Você é um assistente útil, responda em português do Brasil, de forma concisa.";

    private final List<String> history = new ArrayList<>();

    public AiShell(ChatClient.Builder chatClientBuilder, Terminal terminal) {
        this.chatClientBuilder = chatClientBuilder;
        this.terminal = terminal;
    }

    private ChatClient buildClient() {
        return chatClientBuilder
                .defaultSystem(systemPrompt)
                .build();
    }

    @SuppressWarnings("unused")
    @ShellMethod(key = "ask", value = "Enviar uma mensagem para a IA e receber a resposta (bloqueante).")
    public String ask(
            @ShellOption(help = "Texto a enviar", value = "t") String text
    ) {
        var client = buildClient();
        var response = client
                .prompt()
                .messages(new UserMessage(text))
                .call()
                .content();

        addToHistory("Você: " + text);
        addToHistory("IA: " + response);
        return pretty("IA", response);
    }

    /*@ShellMethod(key = "askStream", value = "Enviar uma mensagem com streaming de tokens (imprime enquanto chega).")
    public String askStream(
            @ShellOption(help = "Texto a enviar", value = "t") String text
    ) {
        var client = buildClient();
        Flux<String> stream = client
                .prompt()
                .user(text)
                .stream()
                .content();

        var sb = new StringBuilder();
        stream.doOnNext(token -> {
            System.out.print(token);
            sb.append(token);
        }).blockLast();

        var full = sb.toString();
        System.out.println();
        addToHistory("Você: " + text);
        addToHistory("IA: " + full);
        return pretty("IA (stream)", "Resposta concluída.");
    }*/

    @SuppressWarnings("unused")
    @ShellMethod(key = "askStream",
            value = "Chat contínuo com streaming. (:q sai, :sys <txt> troca system prompt, :model <nome> troca modelo)")
    public void askStream(
            @ShellOption(help = "Mensagem inicial (opcional)", value = "t", defaultValue = "") String text
    ) {
        // Histórico de mensagens no formato Spring AI
        List<Message> history = new ArrayList<>();
        var reader = LineReaderBuilder.builder().terminal(terminal).build();

        // Se veio mensagem inicial, já envia
        if (text != null && !text.isBlank()) {
            sendStreaming(buildClient(), history, text);
        }

        // Loop contínuo
        while (true) {
            String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm:ss.SSS"));
            String in = reader.readLine(now + " > Você > ");
            if (in == null) continue;
            String t = in.trim();

            // Comandos internos
            if (t.equals(":q") || t.equals(":quit") || t.equals(":exit")) {
                terminal.writer().println(pretty("Sistema", "Saindo do chat..."));
                terminal.flush();
                break;
            }
            if (t.startsWith(":sys ")) {
                this.systemPrompt = t.substring(5).trim();
                terminal.writer().println(pretty("Sistema", "System prompt atualizado."));
                terminal.flush();
                continue;
            }
            if (t.startsWith(":model ")) {
                String model = t.substring(7).trim();
                terminal.writer().println(pretty("Sistema", "Modelo definido para: " + model));
                terminal.flush();
                continue;
            }

            // Envia a mensagem do usuário e stream a resposta
            sendStreaming(buildClient(), history, t);
        }
    }

    private void sendStreaming(ChatClient client, List<Message> history, String userText) {
        // registra entrada
        addToHistory("Você: " + userText);
        history.add(new UserMessage(userText));

        // imprime prefixo da resposta
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm:ss.SSS"));
        terminal.writer().print(now + " > Agent > ");
        terminal.flush();

        // faz a chamada em streaming (com histórico) e imprime tokens ao vivo
        StringBuilder sb = new StringBuilder();
        Flux<String> stream = client
                .prompt()
                .messages(history)
                .stream()
                .content();

        stream.doOnNext(tok -> {
            sb.append(tok);
            terminal.writer().print(tok);
            terminal.flush();
        }).blockLast();

        terminal.writer().println();
        terminal.flush();

        // adiciona resposta ao histórico
        String full = sb.toString();
        history.add(new AssistantMessage(full));
        addToHistory("IA: " + full);
    }

    private void addToHistory(String line) {
        history.add("[%s] %s".formatted(LocalDateTime.now(), line));
        if (history.size() > 200) history.removeFirst();
    }

    private String pretty(String who, String text) {
        var header = new AttributedStringBuilder()
                .style(AttributedStyle.BOLD.foreground(AttributedStyle.CYAN))
                .append(who)
                .style(AttributedStyle.DEFAULT)
                .append(" ▶ ")
                .toAnsi();
        return header + text;
    }
}
