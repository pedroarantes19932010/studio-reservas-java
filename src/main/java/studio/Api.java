package studio;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class Api {
    private static final Pattern RESERVA = Pattern.compile("/aulas/([a-z0-9-]{1,40})/reservas/([^/]+)");

    private Api() {}

    public static void main(String[] args) throws IOException {
        int porta = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
        var reservas = new Reservas(List.of(
                new Reservas.Aula("funcional", "Treino funcional", Instant.parse("2030-06-03T21:00:00Z"), 2),
                new Reservas.Aula("mobilidade", "Mobilidade", Instant.parse("2030-06-04T11:00:00Z"), 4)));
        HttpServer servidor = iniciar(porta, reservas);
        System.out.println("API disponível em http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    static HttpServer iniciar(int porta, Reservas reservas) throws IOException {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", porta), 0);
        var executor = Executors.newVirtualThreadPerTaskExecutor();
        // O servidor pode ser encerrado também pelos testes, sem manter threads de plataforma.
        servidor.setExecutor(executor);
        servidor.createContext("/", troca -> atender(troca, reservas));
        servidor.start();
        return servidor;
    }

    private static void atender(HttpExchange troca, Reservas reservas) throws IOException {
        try (troca) {
            try {
                String caminho = troca.getRequestURI().getRawPath();
                String metodo = troca.getRequestMethod();
                if (caminho.equals("/aulas")) {
                    if (!metodo.equals("GET")) {
                        metodoInvalido(troca, "GET");
                        return;
                    }
                    String aulas = reservas.listar().stream().map(Api::jsonAula)
                            .collect(Collectors.joining(",", "[", "]"));
                    responder(troca, 200, aulas);
                    return;
                }

                var rota = RESERVA.matcher(caminho);
                if (!rota.matches()) {
                    responder(troca, 404, erro("Rota não encontrada"));
                    return;
                }

                String aula = rota.group(1);
                String aluno = rota.group(2);
                switch (metodo) {
                    case "PUT" -> responder(troca, 200, jsonSituacao(reservas.reservar(aula, aluno)));
                    case "GET" -> responder(troca, 200, jsonSituacao(reservas.consultar(aula, aluno)));
                    case "DELETE" -> {
                        reservas.cancelar(aula, aluno);
                        troca.sendResponseHeaders(204, -1);
                    }
                    default -> metodoInvalido(troca, "GET, PUT, DELETE");
                }
            } catch (IllegalArgumentException e) {
                responder(troca, 400, erro(e.getMessage()));
            } catch (NoSuchElementException e) {
                responder(troca, 404, erro(e.getMessage()));
            }
        }
    }

    private static void metodoInvalido(HttpExchange troca, String permitidos) throws IOException {
        troca.getResponseHeaders().set("Allow", permitidos);
        responder(troca, 405, erro("Método não permitido"));
    }

    private static String jsonAula(Reservas.Quadro quadro) {
        var aula = quadro.aula();
        return String.format(Locale.ROOT, """
                {"id":%s,"nome":%s,"inicio":%s,"vagas":%d,"confirmadas":%d,"espera":%d}""", json(aula.id()), json(aula.nome()), json(aula.inicio().toString()),
                        quadro.vagas(), quadro.confirmadas(), quadro.espera());
    }

    private static String jsonSituacao(Reservas.Situacao situacao) {
        return "{\"situacao\":" + json(situacao.name()) + "}";
    }

    private static String erro(String mensagem) {
        return "{\"erro\":" + json(mensagem) + "}";
    }

    private static String json(String texto) {
        var saida = new StringBuilder("\"");
        for (char letra : texto.toCharArray()) {
            switch (letra) {
                case '"', '\\' -> saida.append('\\').append(letra);
                default -> {
                    if (letra < 32) saida.append("\\u%04x".formatted((int) letra));
                    else saida.append(letra);
                }
            }
        }
        return saida.append('"').toString();
    }

    private static void responder(HttpExchange troca, int status, String valor) throws IOException {
        byte[] bytes = valor.getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        troca.sendResponseHeaders(status, bytes.length);
        troca.getResponseBody().write(bytes);
    }
}
