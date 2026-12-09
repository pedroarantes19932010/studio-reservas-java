# Studio Reservas | Java 21

API HTTP para gerenciar vagas em aulas de um estúdio de personal training. Quando a turma lota, as novas reservas entram na lista de espera. Ao cancelar uma reserva confirmada, a primeira pessoa da fila recebe a vaga na mesma operação.

## Execute em dois minutos

Requer o **JDK 21**. No terminal, na raiz do projeto:

```bash
javac --add-modules jdk.httpserver -d out src/main/java/studio/Reservas.java src/main/java/studio/Api.java
java --add-modules jdk.httpserver -cp out studio.Api
```

O servidor escuta em `127.0.0.1:8080`. Abra outro terminal para simular uma aula de duas vagas. No PowerShell, use `curl.exe`.

```bash
curl http://127.0.0.1:8080/aulas
curl -X PUT http://127.0.0.1:8080/aulas/funcional/reservas/aluno1
curl -X PUT http://127.0.0.1:8080/aulas/funcional/reservas/aluno2
curl -X PUT http://127.0.0.1:8080/aulas/funcional/reservas/aluno3
# {"situacao":"ESPERA"}
curl -X DELETE http://127.0.0.1:8080/aulas/funcional/reservas/aluno1
curl http://127.0.0.1:8080/aulas/funcional/reservas/aluno3
# {"situacao":"CONFIRMADA"}
```

| Método e rota | Resultado |
| --- | --- |
| `GET /aulas` | Aulas, horário UTC, vagas, confirmadas e tamanho da fila |
| `PUT /aulas/{aula}/reservas/{aluno}` | Confirma ou inclui na fila. Repetir a operação mantém uma única reserva. |
| `GET /aulas/{aula}/reservas/{aluno}` | Consulta a situação atual da reserva |
| `DELETE /aulas/{aula}/reservas/{aluno}` | Cancela e responde 204, inclusive em repetição para a mesma turma |

## Decisões de implementação

- [Reservas.java](src/main/java/studio/Reservas.java) contém as regras de negócio. Os confirmados ficam em um conjunto e a espera em um `LinkedHashSet`. Isso mantém a ordem da fila, evita duplicatas e dispensa percorrer as reservas para contar vagas ou promover alguém.
- A API recebe requisições em threads virtuais. Cada turma usa seu próprio monitor para agrupar a verificação da capacidade, a reserva e a promoção da fila. Turmas diferentes podem receber reservas em paralelo.
- [Api.java](src/main/java/studio/Api.java) adapta o domínio para HTTP e responde em JSON. IDs inválidos, recursos ausentes e métodos incompatíveis têm respostas 400, 404 e 405.
- A demonstração tem aulas fictícias, roda localmente e guarda os dados em memória. Reiniciar o processo limpa as reservas. Autenticação e banco de dados ficam fora do escopo da demonstração.

## Testes

O teste executa requisições HTTP reais contra um servidor em porta temporária e verifica fila, promoção, reentrada no fim da fila, repetição de pedidos, números JSON em uma configuração regional árabe, erros e concorrência. O caso concorrente dispara 20 reservas para uma turma com três vagas e exige três confirmações e 17 alunos em espera.

```bash
javac --add-modules jdk.httpserver -cp out -d out src/test/java/studio/ApiTest.java
java --add-modules jdk.httpserver -cp out studio.ApiTest
```

## English summary

Java 21 HTTP API for fitness class bookings. It demonstrates domain modeling, idempotent reservation endpoints, FIFO waitlist promotion, per-class concurrency control, and end-to-end HTTP tests. No third-party runtime dependencies are required.
