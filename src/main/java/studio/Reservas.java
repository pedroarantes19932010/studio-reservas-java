package studio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

public final class Reservas {
    public enum Situacao { CONFIRMADA, ESPERA }

    public record Aula(String id, String nome, Instant inicio, int capacidade) {
        public Aula {
            if (id == null || !id.matches("[a-z0-9-]{1,40}") || nome == null ||
                    nome.isBlank() || inicio == null || capacidade < 1) {
                throw new IllegalArgumentException("Aula inválida");
            }
        }
    }

    public record Quadro(Aula aula, int confirmadas, int espera) {
        public int vagas() {
            return aula.capacidade() - confirmadas;
        }
    }

    private static final class Turma {
        final Aula aula;
        final Map<String, Situacao> alunos = new LinkedHashMap<>();

        Turma(Aula aula) {
            this.aula = aula;
        }

        Quadro quadro() {
            int ocupadas = (int) alunos.values().stream()
                    .filter(situacao -> situacao == Situacao.CONFIRMADA).count();
            return new Quadro(aula, ocupadas, alunos.size() - ocupadas);
        }
    }

    private final Map<String, Turma> turmas = new LinkedHashMap<>();

    public Reservas(List<Aula> aulas) {
        for (Aula aula : aulas) {
            if (turmas.putIfAbsent(aula.id(), new Turma(aula)) != null) {
                throw new IllegalArgumentException("ID de aula duplicado");
            }
        }
    }

    public List<Quadro> listar() {
        var lista = new ArrayList<Quadro>();
        for (Turma turma : turmas.values()) {
            synchronized (turma) {
                lista.add(turma.quadro());
            }
        }
        return List.copyOf(lista);
    }

    public Situacao reservar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            return turma.alunos.computeIfAbsent(aluno, id ->
                    turma.quadro().vagas() > 0 ? Situacao.CONFIRMADA : Situacao.ESPERA);
        }
    }

    public Situacao consultar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            Situacao situacao = turma.alunos.get(aluno);
            if (situacao == null) throw new NoSuchElementException("Reserva não encontrada");
            return situacao;
        }
    }

    public void cancelar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            if (turma.alunos.remove(aluno) == Situacao.CONFIRMADA) {
                for (var entrada : turma.alunos.entrySet()) {
                    if (entrada.getValue() == Situacao.ESPERA) {
                        entrada.setValue(Situacao.CONFIRMADA);
                        break;
                    }
                }
            }
        }
    }

    private Turma localizar(String id) {
        Turma turma = turmas.get(id);
        if (turma == null) throw new NoSuchElementException("Aula não encontrada");
        return turma;
    }

    private static void validarAluno(String aluno) {
        if (aluno == null || !aluno.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Use um ID de aluno com até 40 letras, números, hífens ou sublinhados");
        }
    }
}
