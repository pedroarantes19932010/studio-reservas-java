package studio;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class ApiTest {
    public static void main(String[] args) throws Exception {
        var reservas = new Reservas(List.of(
                new Reservas.Aula("grupo", "Treino \"A\"", Instant.EPOCH, 1),
                new Reservas.Aula("simultanea", "Mobilidade", Instant.EPOCH, 3)));
        var servidor = Api.iniciar(0, reservas);
        try (var cliente = HttpClient.newHttpClient()) {
            String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
            String rota = "/aulas/grupo/reservas/";
            verificar(enviar(cliente, base, "GET", "/aulas"), 200, "Treino \\\"A\\\"");
            verificar(enviar(cliente, base, "PUT", rota + "ana"), 200, "CONFIRMADA");
            verificar(enviar(cliente, base, "PUT", rota + "bia"), 200, "ESPERA");
            verificar(enviar(cliente, base, "PUT", rota + "carol"), 200, "ESPERA");
            verificar(enviar(cliente, base, "PUT", rota + "bia"), 200, "ESPERA");
            verificar(enviar(cliente, base, "GET", "/aulas"), 200, "\"espera\":2");
            verificarJsonComLocalidadeArabica(cliente, base);
            verificar(enviar(cliente, base, "DELETE", rota + "ana"), 204, "");
            verificar(enviar(cliente, base, "DELETE", rota + "ana"), 204, "");
            verificar(enviar(cliente, base, "GET", rota + "bia"), 200, "CONFIRMADA");
            verificar(enviar(cliente, base, "GET", rota + "carol"), 200, "ESPERA");
            verificar(enviar(cliente, base, "DELETE", rota + "carol"), 204, "");
            verificar(enviar(cliente, base, "GET", rota + "carol"), 404, "Reserva");
            verificar(enviar(cliente, base, "PUT", rota + "dani"), 200, "ESPERA");
            verificar(enviar(cliente, base, "PUT", rota + "carol"), 200, "ESPERA");
            verificar(enviar(cliente, base, "PUT", rota + "dani"), 200, "ESPERA");
            verificar(enviar(cliente, base, "DELETE", rota + "bia"), 204, "");
            verificar(enviar(cliente, base, "GET", rota + "dani"), 200, "CONFIRMADA");
            verificar(enviar(cliente, base, "GET", rota + "carol"), 200, "ESPERA");
            verificar(enviar(cliente, base, "PUT", rota + "%20"), 400, "ID de aluno");
            verificar(enviar(cliente, base, "PUT", "/aulas/ausente/reservas/ana"), 404, "Aula");
            var metodoInvalido = enviar(cliente, base, "POST", rota + "ana");
            verificar(metodoInvalido, 405, "Método");
            if (!metodoInvalido.headers().firstValue("Allow").orElse("").contains("PUT")) {
                throw new AssertionError("Cabeçalho Allow ausente");
            }

            var chamadas = new ArrayList<CompletableFuture<HttpResponse<String>>>();
            for (int indice = 0; indice < 20; indice++) {
                chamadas.add(cliente.sendAsync(
                        pedido(base, "PUT", "/aulas/simultanea/reservas/p" + indice),
                        HttpResponse.BodyHandlers.ofString()));
            }
            long confirmadas = 0;
            for (var chamada : chamadas) {
                var resposta = chamada.join();
                verificar(resposta, 200, "situacao");
                if (resposta.body().contains("CONFIRMADA")) confirmadas++;
            }
            if (confirmadas != 3) throw new AssertionError("Esperadas 3 vagas, obtidas " + confirmadas);
            verificar(enviar(cliente, base, "GET", "/aulas"), 200, "\"confirmadas\":3,\"espera\":17");
            System.out.println("OK: fluxo HTTP, fila FIFO, cancelamento idempotente, números JSON, validações e 20 reservas concorrentes.");
        } finally {
            servidor.stop(0);
        }
    }

    private static void verificarJsonComLocalidadeArabica(HttpClient cliente, String base) throws Exception {
        Locale formatoOriginal = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("ar-EG"));
            verificar(enviar(cliente, base, "GET", "/aulas"), 200, "\"vagas\":0,\"confirmadas\":1,\"espera\":2");
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, formatoOriginal);
        }
    }

    private static HttpRequest pedido(String base, String metodo, String rota) {
        return HttpRequest.newBuilder(URI.create(base + rota))
                .method(metodo, HttpRequest.BodyPublishers.noBody()).build();
    }

    private static HttpResponse<String> enviar(HttpClient cliente, String base, String metodo, String rota)
            throws Exception {
        return cliente.send(pedido(base, metodo, rota), HttpResponse.BodyHandlers.ofString());
    }

    private static void verificar(HttpResponse<String> resposta, int status, String trecho) {
        if (resposta.statusCode() != status || !resposta.body().contains(trecho)) {
            throw new AssertionError("Resposta inesperada: " + resposta.statusCode() + " " + resposta.body());
        }
    }
}
